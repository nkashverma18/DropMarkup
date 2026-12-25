package com.dropmarkup.app.editor

import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import com.dropmarkup.app.R
import com.dropmarkup.app.data.ElementModel
import com.dropmarkup.app.data.ElementType
import com.dropmarkup.app.data.ProjectDocument
import com.dropmarkup.app.data.ProjectRepository
import com.dropmarkup.app.export.SiteGenerator
import com.dropmarkup.app.ui.UiKit
import com.dropmarkup.app.ui.PreviewActivity
import com.dropmarkup.app.ui.LoadingActionView
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

class EditorActivity : ComponentActivity() {
    private lateinit var repository: ProjectRepository
    private lateinit var project: ProjectDocument
    private lateinit var canvas: CanvasView
    private lateinit var topBar: LinearLayout
    private lateinit var deviceBar: LinearLayout
    private lateinit var tools: LinearLayout
    private lateinit var properties: LinearLayout
    private var buildButton: LoadingActionView? = null
    private var desktop = false
    private val history = mutableListOf<String>()
    private var historyIndex = -1
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val list get() = if (desktop) project.desktopElements else project.mobileElements

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { saveProject(); finish() }
        })
        repository = ProjectRepository(this)
        project = repository.get(intent.getStringExtra("project_id").orEmpty()) ?: ProjectDocument()
        setContentView(R.layout.activity_editor)
        topBar = findViewById(R.id.editorTopBar); deviceBar = findViewById(R.id.deviceBar)
        tools = findViewById(R.id.toolBar); properties = findViewById(R.id.propertyPanel)
        canvas = CanvasView(this)
        canvas.motionEnabled = getSharedPreferences("dropmarkup_settings", MODE_PRIVATE).getBoolean("motion", true)
        canvasHolder().addView(canvas, android.widget.FrameLayout.LayoutParams(-1, -1))
        canvas.onSelectionChanged = { renderProperties(it) }
        canvas.onElementsChanged = { pushHistory() }
        pushHistory()
        renderTopBar(); renderDeviceBar(); renderTools(); refreshCanvas()
    }

    private fun canvasHolder(): android.widget.FrameLayout = findViewById(R.id.canvasHolder)
    private fun makeButton(label: String, primary: Boolean = false, action: () -> Unit): TextView = UiKit.button(this, label, primary = primary, action = action)

    private fun renderTopBar() {
        topBar.removeAllViews()
        topBar.addView(makeButton("‹") { saveProject(); finish() })
        val title = UiKit.text(this, project.name, 14f, 0xFF17191B.toInt(), true).apply { gravity = Gravity.CENTER_VERTICAL; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        topBar.addView(title, LinearLayout.LayoutParams(0, -1, 1f))
        topBar.addView(makeButton("Undo") { undo() })
        topBar.addView(makeButton("Redo") { redo() })
        topBar.addView(makeButton("Preview") { openPreview() })
        buildButton = LoadingActionView(this, "Build Site") { buildWebsite() }
        topBar.addView(buildButton, LinearLayout.LayoutParams(-2, UiKit.dp(this, 42)))
    }

    private fun renderDeviceBar() {
        deviceBar.removeAllViews()
        deviceBar.addView(makeButton(if (!desktop) "● Mobile" else "Mobile") { desktop = false; refreshCanvas(); renderDeviceBar(); renderProperties(canvas.selectedIndex) }, LinearLayout.LayoutParams(0, -2, 1f))
        deviceBar.addView(makeButton(if (desktop) "● Desktop" else "Desktop") { desktop = true; refreshCanvas(); renderDeviceBar(); renderProperties(canvas.selectedIndex) }, LinearLayout.LayoutParams(0, -2, 1f))
    }

    private fun renderTools() {
        tools.removeAllViews()
        val items = listOf(
            "Text" to { addElement(ElementType.TEXT) },
            "Image" to { pickImage() },
            "Shape" to { addElement(ElementType.SHAPE) },
            "Button" to { addElement(ElementType.BUTTON) },
            "Carousel" to { addElement(ElementType.CAROUSEL) },
            "Background" to { editBackground() },
            "Font" to { pickFont() },
            "Layers" to { showLayers() }
        )
        items.forEach { (label, action) -> tools.addView(makeButton(label, action = action), LinearLayout.LayoutParams(-2, -2).apply { marginEnd = UiKit.dp(this@EditorActivity, 7) }) }
    }

    private fun addElement(type: ElementType) {
        val e = when (type) {
            ElementType.TEXT -> ElementModel(type = type, text = "Your headline", x = .12f, y = .12f, width = .76f, height = .16f, fontSize = 30f)
            ElementType.IMAGE -> ElementModel(type = type, text = "Image", x = .12f, y = .32f, width = .76f, height = .32f)
            ElementType.SHAPE -> ElementModel(type = type, text = "", x = .12f, y = .35f, width = .76f, height = .18f, fill = "#E9E6DF")
            ElementType.BUTTON -> ElementModel(type = type, text = "Get started", x = .22f, y = .72f, width = .56f, height = .11f, color = "#FFFFFF", fill = "#C45A36", actionType = "url")
            ElementType.CAROUSEL -> ElementModel(type = type, text = "Featured collection", x = .08f, y = .42f, width = .84f, height = .22f, fill = "#E9E6DF")
        }
        list.add(e); pushHistory(); canvas.selectedIndex = list.lastIndex; refreshCanvas(); renderProperties(canvas.selectedIndex)
        if (type == ElementType.CAROUSEL) chooseCarouselStyle(e)
    }

    private fun pickImage() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "image/*" }
        startActivityForResult(i, 301)
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if ((requestCode == 301 || requestCode == 302 || requestCode == 303) && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val assetDir = File(filesDir, "dropmarkup/assets").apply { mkdirs() }
            val mime = contentResolver.getType(uri).orEmpty()
            val ext = when {
                mime.contains("png", true) -> "png"
                mime.contains("webp", true) -> "webp"
                mime.contains("gif", true) -> "gif"
                mime.contains("jpeg", true) || mime.contains("jpg", true) -> "jpg"
                mime.contains("opentype", true) || mime.contains("otf", true) -> "otf"
                mime.contains("ttf", true) || requestCode == 303 -> "ttf"
                else -> "jpg"
            }
            val name = "asset_${System.currentTimeMillis()}.$ext"
            val dest = File(assetDir, name)
            runCatching { contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().use { output -> input.copyTo(output) } } }
                .onSuccess {
                    if (requestCode == 303 && canvas.selectedIndex in list.indices) {
                        list[canvas.selectedIndex].fontAssetPath = dest.absolutePath; pushHistory(); refreshCanvas(); renderProperties(canvas.selectedIndex)
                    } else if (requestCode == 302 && canvas.selectedIndex in list.indices) {
                        list[canvas.selectedIndex].carouselItems.add(dest.absolutePath); pushHistory(); refreshCanvas(); renderProperties(canvas.selectedIndex)
                    } else {
                        addElement(ElementType.IMAGE); list.last().assetPath = dest.absolutePath; list.last().text = "Uploaded image"; pushHistory(); refreshCanvas()
                    }
                }
                .onFailure { Toast.makeText(this, "Couldn't import that image", Toast.LENGTH_SHORT).show() }
        }
    }

    private fun refreshCanvas() {
        canvas.elements = list
        canvas.desktopMode = desktop
        canvas.pageBackground = project.background
        canvas.backgroundMode = project.backgroundMode
        canvas.gradientColors = project.gradientColors
        canvas.lightColor = project.lightColor
        canvas.lightX = project.lightX; canvas.lightY = project.lightY; canvas.lightSize = project.lightSize; canvas.lightIntensity = project.lightIntensity; canvas.gradientAngle = project.gradientAngle
        canvas.invalidate()
    }

    private fun renderProperties(index: Int) {
        properties.removeAllViews()
        if (index !in list.indices) {
            properties.addView(UiKit.text(this, "Select an element to edit its properties", 12f, 0xFF777B80.toInt()))
            return
        }
        val e = list[index]
        properties.addView(UiKit.text(this, "Selected ${e.type.name.lowercase().replaceFirstChar { it.uppercase() }}", 13f, 0xFF17191B.toInt(), true))
        val row = UiKit.row(this)
        row.addView(makeButton("Edit text") { editText(e) })
        row.addView(makeButton("Color") { editColor(e) })
        row.addView(makeButton("Animation") { editAnimation(e) })
        if (e.type == ElementType.TEXT) {
            row.addView(makeButton("Font") { pickFont() })
            row.addView(makeButton("Text gradient") { editTextGradient(e) })
        }
        row.addView(makeButton("Timing") { editAnimationTiming(e) })
        row.addView(makeButton("Opacity") { editOpacity(e) })
        if (e.type == ElementType.BUTTON) row.addView(makeButton("Action") { editAction(e) })
        if (e.type == ElementType.CAROUSEL) row.addView(makeButton("Slides") { pickCarouselSlide() })
        row.addView(makeButton("Delete") { list.removeAt(index); canvas.selectedIndex = -1; pushHistory(); refreshCanvas(); renderProperties(-1) })
        properties.addView(row)
        val second = UiKit.row(this)
        second.addView(makeButton("Smaller") { e.fontSize = (e.fontSize - 2).coerceAtLeast(10f); changed() })
        second.addView(makeButton("Larger") { e.fontSize = (e.fontSize + 2).coerceAtMost(96f); changed() })
        second.addView(makeButton("Rotate −15°") { e.rotation = (e.rotation - 15f) % 360f; changed() })
        second.addView(makeButton("Rotate +15°") { e.rotation = (e.rotation + 15f) % 360f; changed() })
        second.addView(makeButton(if (e.locked) "Unlock" else "Lock") { e.locked = !e.locked; changed() })
        second.addView(makeButton("Duplicate") { val copy = e.copy(id = java.util.UUID.randomUUID().toString(), carouselItems = e.carouselItems.toMutableList(), textGradientColors = e.textGradientColors.toMutableList(), x = (e.x + .04f).coerceAtMost(.8f), y = (e.y + .04f).coerceAtMost(.8f)); list.add(index + 1, copy); canvas.selectedIndex = index + 1; changed() })
        second.addView(makeButton(if (if (desktop) e.visibleDesktop else e.visibleMobile) "Hide on this device" else "Show on this device") {
            if (desktop) e.visibleDesktop = !e.visibleDesktop else e.visibleMobile = !e.visibleMobile
            changed()
        })
        properties.addView(second)
    }

    private fun pickFont() {
        if (canvas.selectedIndex !in list.indices || list[canvas.selectedIndex].type != ElementType.TEXT) {
            Toast.makeText(this, "Select a text element first", Toast.LENGTH_SHORT).show(); return
        }
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "font/*"; putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream")) }
        startActivityForResult(i, 303)
    }

    private fun editTextGradient(e: ElementModel) {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 8, 20, 0) }
        val input = EditText(this).apply { setText(e.textGradientColors.joinToString(", ")); hint = "#C45A36, #E9B99C" }
        val target = EditText(this).apply { setText(e.gradientTargetText); hint = "Optional: exact text segment to style" }
        panel.addView(input); panel.addView(target)
        AlertDialog.Builder(this).setTitle("Text gradient").setMessage("Enter 2–4 HEX colors. Optionally enter an exact text segment to style only that part.").setView(panel)
            .setNegativeButton("Cancel", null).setNeutralButton("Clear") { _, _ -> e.textGradientColors.clear(); e.gradientTargetText = ""; e.animatedGradient = false; changed() }
            .setPositiveButton("Apply") { _, _ ->
                val colors = input.text.toString().split(",").map { it.trim() }.filter { it.matches(Regex("#[A-Fa-f0-9]{6}")) }.take(4)
                if (colors.size >= 2) {
                    e.textGradientColors = colors.toMutableList()
                    e.gradientTargetText = target.text.toString()
                    AlertDialog.Builder(this).setTitle("Animate gradient?").setMessage("Use a subtle animated color shift on this text.")
                        .setNegativeButton("Static") { _, _ -> e.animatedGradient = false; changed() }
                        .setPositiveButton("Animate") { _, _ -> e.animatedGradient = true; changed() }.show()
                } else Toast.makeText(this, "Add at least two valid HEX colors", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun editOpacity(e: ElementModel) {
        val input = EditText(this).apply { setText((e.opacity * 100).toInt().toString()); inputType = android.text.InputType.TYPE_CLASS_NUMBER; hint = "100" }
        AlertDialog.Builder(this).setTitle("Opacity").setMessage("Enter a value from 0 to 100 percent.").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Apply") { _, _ ->
                val value = input.text.toString().toIntOrNull()
                if (value != null) { e.opacity = value.coerceIn(0, 100) / 100f; changed() }
                else Toast.makeText(this, "Enter a number from 0 to 100", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun editAnimationTiming(e: ElementModel) {
        val input = EditText(this).apply { setText(e.durationMs.toString()); inputType = android.text.InputType.TYPE_CLASS_NUMBER; hint = "700" }
        AlertDialog.Builder(this).setTitle("Animation duration (ms)").setMessage("Choose 100–10000 milliseconds.").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Apply") { _, _ ->
                val value = input.text.toString().toIntOrNull()?.coerceIn(100, 10000)
                if (value != null) { e.durationMs = value; changed() } else Toast.makeText(this, "Enter a valid duration", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun editText(e: ElementModel) {
        val input = EditText(this).apply { setText(e.text); minLines = 1; maxLines = 4 }
        AlertDialog.Builder(this).setTitle("Element text").setView(input).setNegativeButton("Cancel", null)
            .setPositiveButton("Apply") { _, _ -> e.text = input.text.toString(); changed() }.show()
    }

    private fun editColor(e: ElementModel) {
        val input = EditText(this).apply { setText(if (e.type == ElementType.SHAPE || e.type == ElementType.BUTTON) e.fill else e.color); hint = "#C45A36" }
        AlertDialog.Builder(this).setTitle("HEX color").setMessage("Enter a color such as #C45A36").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Apply") { _, _ ->
                val value = input.text.toString().trim()
                if (value.matches(Regex("#[A-Fa-f0-9]{6}"))) {
                    if (e.type == ElementType.SHAPE || e.type == ElementType.BUTTON) e.fill = value else e.color = value
                    changed()
                } else Toast.makeText(this, "Enter a valid HEX color", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun editAnimation(e: ElementModel) {
        val names = arrayOf("fadeIn", "fadeInUp", "fadeInDown", "fadeInLeft", "fadeInRight", "blurIn", "typewriter", "textReveal", "clipReveal", "scaleUp", "bounceIn", "wave", "shimmer", "gradientShift", "zoomIn", "zoomOut", "kenBurns", "panLeft", "panRight", "float", "levitate", "tilt3D", "parallax", "revealMask", "wipeRight", "flipIn", "grayscaleToColor", "hoverZoom", "hoverLift", "hoverScale", "pressDown", "pulse", "heartbeat", "ripple", "shineSweep", "borderGlow", "slideFill", "bounceHover", "jiggle", "wobble", "morphRadius")
        AlertDialog.Builder(this).setTitle("Choose animation").setItems(names) { _, which -> e.animation = names[which]; changed() }.show()
    }

    private fun editAction(e: ElementModel) {
        val types = arrayOf("Open URL", "Open another section", "Scroll to element", "Open popup", "Close popup", "Go back", "Open email", "Download file")
        val keys = arrayOf("url", "page", "scroll", "popup", "closePopup", "back", "email", "download")
        AlertDialog.Builder(this).setTitle("Button action").setItems(types) { _, which ->
            val key = keys[which]
            if (key == "page" || key == "scroll") {
                val candidates = list.filter { it.id != e.id }
                if (candidates.isEmpty()) { Toast.makeText(this, "Add another element first", Toast.LENGTH_SHORT).show(); return@setItems }
                val labels = candidates.map { "${it.type.name.lowercase().replaceFirstChar { c -> c.uppercase() }} · ${it.text.ifBlank { it.id.take(6) }}" }.toTypedArray()
                AlertDialog.Builder(this).setTitle(types[which]).setItems(labels) { _, targetIndex ->
                    val target = candidates[targetIndex]
                    e.actionType = key; e.actionValue = "el_${target.id.replace("-", "")}"; changed()
                }.show()
            } else {
                val value = EditText(this).apply { hint = when (key) { "url" -> "https://example.com"; "email" -> "hello@example.com"; "download" -> "URL to downloadable file"; "popup" -> "Popup message"; else -> "Optional value" } }
                AlertDialog.Builder(this).setTitle(types[which]).setView(value).setNegativeButton("Cancel", null)
                    .setPositiveButton("Save action") { _, _ -> e.actionType = key; e.actionValue = value.text.toString(); changed() }.show()
            }
        }.show()
    }

    private fun editBackground() {
        val options = arrayOf("Solid white", "Solid black", "Gradient (up to 4 colors)", "Source lighting · white base", "Source lighting · black base", "Animated RGB gradient")
        AlertDialog.Builder(this).setTitle("Website background").setItems(options) { _, which ->
            when (which) {
                0 -> { project.backgroundMode = "solid"; project.background = "#FFFFFF" }
                1 -> { project.backgroundMode = "solid"; project.background = "#000000" }
                2 -> { project.backgroundMode = "gradient"; editGradientColors(); return@setItems }
                3 -> { project.backgroundMode = "lighting"; project.background = "#FFFFFF"; editLightColor(); return@setItems }
                4 -> { project.backgroundMode = "lighting"; project.background = "#000000"; editLightColor(); return@setItems }
                5 -> { project.backgroundMode = "rgb"; project.background = "#F7F7F4"; editRgbColors(); return@setItems }
            }
            changed()
        }.show()
    }

    private fun chooseCarouselStyle(e: ElementModel) {
        val styles = arrayOf("3D Coverflow", "Parallax Image", "Scale-Center Focus", "Draggable Momentum", "Card Stack Swipe", "Ken Burns", "Curtain Reveal", "Infinite Marquee", "Cube 3D Rotate", "Flip / Shuffle Cards", "Creative Depth", "Vertical Snap-Scroll")
        val keys = arrayOf("coverflow", "parallax", "scale-center", "momentum", "card-stack", "ken-burns", "curtain", "marquee", "cube", "flip", "depth", "vertical-snap")
        AlertDialog.Builder(this).setTitle("Carousel style").setItems(styles) { _, which -> e.carouselStyle = keys[which]; changed() }.show()
    }

    private fun pickCarouselSlide() {
        if (canvas.selectedIndex !in list.indices || list[canvas.selectedIndex].type != ElementType.CAROUSEL) return
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "image/*" }
        startActivityForResult(i, 302)
    }

    private fun editGradientColors() {
        val input = EditText(this).apply { setText(project.gradientColors.joinToString(", ")); hint = "#F7F7F4, #E9E6DF" }
        AlertDialog.Builder(this).setTitle("Gradient colors").setMessage("Enter up to 4 HEX colors, separated by commas.").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Apply") { _, _ ->
                val colors = input.text.toString().split(",").map { it.trim() }.filter { it.matches(Regex("#[A-Fa-f0-9]{6}")) }.take(4)
                if (colors.size >= 2) {
                    project.gradientColors = colors.toMutableList(); project.backgroundMode = "gradient"
                    val angle = EditText(this).apply { setText(project.gradientAngle.toString()); inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED; hint = "135" }
                    AlertDialog.Builder(this).setTitle("Gradient direction").setMessage("Angle in degrees (0–360)").setView(angle)
                        .setNegativeButton("Keep current", null).setPositiveButton("Apply") { _, _ -> project.gradientAngle = (angle.text.toString().toIntOrNull() ?: 135).mod(360); changed() }.show()
                    changed()
                } else Toast.makeText(this, "Add at least two valid HEX colors", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun editRgbColors() {
        val input = EditText(this).apply { setText(project.gradientColors.joinToString(", ")); hint = "#D9A58F, #D9D0B4, #A9C0B4, #C8B2A4" }
        AlertDialog.Builder(this).setTitle("Animated RGB gradient").setMessage("Choose 2–4 colors for the animated gradient.").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Apply") { _, _ ->
                val colors = input.text.toString().split(",").map { it.trim() }.filter { it.matches(Regex("#[A-Fa-f0-9]{6}")) }.take(4)
                if (colors.size >= 2) { project.gradientColors = colors.toMutableList(); project.backgroundMode = "rgb"; changed() }
                else Toast.makeText(this, "Add at least two valid HEX colors", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun editLightColor() {
        val input = EditText(this).apply {
            setText("${project.lightColor}, ${project.lightX}, ${project.lightY}, ${project.lightSize}, ${project.lightIntensity}")
            hint = "#E6B89C, 0.68, 0.22, 0.70, 0.33"
        }
        AlertDialog.Builder(this).setTitle("Source lighting")
            .setMessage("Color, X position, Y position, size, intensity. Position values use 0–1. Base stays white or black.")
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Apply") { _, _ ->
                val parts = input.text.toString().split(",").map { it.trim() }
                val color = parts.getOrNull(0).orEmpty()
                if (color.matches(Regex("#[A-Fa-f0-9]{6}"))) {
                    project.lightColor = color
                    project.lightX = (parts.getOrNull(1)?.toFloatOrNull() ?: .68f).coerceIn(0f, 1f)
                    project.lightY = (parts.getOrNull(2)?.toFloatOrNull() ?: .22f).coerceIn(0f, 1f)
                    project.lightSize = (parts.getOrNull(3)?.toFloatOrNull() ?: .70f).coerceIn(.1f, 1.5f)
                    project.lightIntensity = (parts.getOrNull(4)?.toFloatOrNull() ?: .33f).coerceIn(0f, 1f)
                    changed()
                } else Toast.makeText(this, "Enter a valid HEX color first", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun showLayers() {
        val labels = list.mapIndexed { i, e -> "${i + 1}. ${e.type.name.lowercase()} · ${e.text.ifBlank { e.id.take(6) }}" }.toTypedArray()
        if (labels.isEmpty()) { Toast.makeText(this, "No layers yet", Toast.LENGTH_SHORT).show(); return }
        AlertDialog.Builder(this).setTitle("Layers · ${if (desktop) "Desktop" else "Mobile"}").setItems(labels) { _, which -> canvas.selectedIndex = which; canvas.invalidate(); renderProperties(which) }
            .setNeutralButton("Move selected to front") { _, _ -> if (canvas.selectedIndex in list.indices) { val e = list.removeAt(canvas.selectedIndex); list.add(e); canvas.selectedIndex = list.lastIndex; changed() } }.show()
    }

    private fun changed() { pushHistory(); saveProject(); refreshCanvas(); renderProperties(canvas.selectedIndex) }
    private fun saveProject() { repository.save(project) }
    private fun pushHistory() {
        val snapshot = project.toJson().toString()
        if (historyIndex < history.lastIndex) while (history.lastIndex > historyIndex) history.removeAt(history.lastIndex)
        history.add(snapshot); if (history.size > 40) history.removeAt(0)
        historyIndex = history.lastIndex; saveProject()
    }
    private fun undo() {
        if (historyIndex <= 0) return
        historyIndex--; restoreHistory()
    }
    private fun redo() {
        if (historyIndex >= history.lastIndex) return
        historyIndex++; restoreHistory()
    }
    private fun restoreHistory() {
        project = ProjectDocument.fromJson(JSONObject(history[historyIndex])); renderTopBar(); refreshCanvas(); renderProperties(canvas.selectedIndex); saveProject()
    }

    private fun buildWebsite() {
        saveProject()
        if (buildButton?.loading == true) return
        buildButton?.loading = true
        worker.execute {
            val result = runCatching { SiteGenerator.build(project, repository.exportDirectory()) }
            main.post {
                buildButton?.loading = false
                result.onSuccess { built ->
                    project.artifacts.add(built.zipFile.absolutePath); saveProject()
                    AlertDialog.Builder(this).setTitle("Website exported").setMessage("Your website ZIP is ready.\n\n${built.zipFile.name}")
                        .setNegativeButton("Close", null).setPositiveButton("Preview") { _, _ ->
                            startActivity(Intent(this, PreviewActivity::class.java).putExtra("site_path", built.siteFolder.absolutePath))
                        }.show()
                }.onFailure { Toast.makeText(this, "Build failed: ${it.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun openPreview() {
        saveProject()
        worker.execute {
            val result = runCatching { SiteGenerator.build(project, File(cacheDir, "previews").apply { mkdirs() }) }
            main.post { result.onSuccess { startActivity(Intent(this, PreviewActivity::class.java).putExtra("site_path", it.siteFolder.absolutePath)) }.onFailure { Toast.makeText(this, it.message, Toast.LENGTH_LONG).show() } }
        }
    }

    override fun onPause() { saveProject(); super.onPause() }
    override fun onDestroy() { worker.shutdown(); super.onDestroy() }
}
