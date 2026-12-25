package com.dropmarkup.app

import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import com.dropmarkup.app.data.ProjectDocument
import com.dropmarkup.app.data.ProjectRepository
import com.dropmarkup.app.editor.EditorActivity
import com.dropmarkup.app.ui.SourceLightView
import com.dropmarkup.app.ui.SquashSwitch
import com.dropmarkup.app.ui.UiKit
import com.dropmarkup.app.ui.SlidingPillNavigation
import com.dropmarkup.app.ui.MotionEffects
import com.dropmarkup.app.ui.JellyActionView
import com.dropmarkup.app.ui.ExpandingSearchView
import com.dropmarkup.app.ui.PreviewActivity

class MainActivity : ComponentActivity() {
    private lateinit var repository: ProjectRepository
    private lateinit var content: FrameLayout
    private lateinit var bottomNav: LinearLayout
    private var currentTab = "Home"
    private var query = ""
    private val ink get() = 0xFF17191B.toInt()
    private val muted get() = 0xFF777B80.toInt()
    private val accent get() = 0xFFC45A36.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (currentTab != "Home") renderTab("Home") else finish() }
        })
        repository = ProjectRepository(this)
        MotionEffects.motionEnabled = getSharedPreferences("dropmarkup_settings", MODE_PRIVATE).getBoolean("motion", true)
        setContentView(R.layout.activity_main)
        content = findViewById(R.id.mainContent)
        bottomNav = findViewById(R.id.bottomNav)
        renderTab("Home")
    }

    private fun renderTab(tab: String) {
        currentTab = tab
        content.removeAllViews()
        val page = when (tab) {
            "Projects" -> projectsPage()
            "Settings" -> settingsPage()
            else -> homePage()
        }
        content.addView(page, FrameLayout.LayoutParams(-1, -1))
        MotionEffects.enterPage(page)
        renderNavigation()
    }

    private fun renderNavigation() {
        bottomNav.removeAllViews()
        val nav = SlidingPillNavigation(this).apply {
            onTabSelected = { renderTab(it) }
            select(listOf("Home", "Projects", "Settings").indexOf(currentTab).coerceAtLeast(0))
        }
        bottomNav.addView(nav, LinearLayout.LayoutParams(-1, -1))
    }

    private fun pageShell(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(UiKit.dp(this@MainActivity, 20), UiKit.dp(this@MainActivity, 22), UiKit.dp(this@MainActivity, 20), UiKit.dp(this@MainActivity, 18))
        setBackgroundColor(0xFFF7F7F4.toInt())
    }

    private fun homePage(): View {
        val host = FrameLayout(this)
        val lights = SourceLightView(this).apply {
            lightColor = 0xFFE6B89C.toInt()
            motionEnabled = MotionEffects.motionEnabled
        }
        host.addView(lights, FrameLayout.LayoutParams(-1, -1))
        val scroll = ScrollView(this).apply { setBackgroundColor(android.graphics.Color.TRANSPARENT) }
        val root = pageShell().apply { setBackgroundColor(android.graphics.Color.TRANSPARENT) }
        root.addView(UiKit.text(this, "DROPMARKUP", 12f, accent, true))
        root.addView(UiKit.space(this, 18))
        root.addView(UiKit.text(this, "Make the web\nyour canvas.", 32f, ink, true))
        root.addView(UiKit.space(this, 10))
        root.addView(UiKit.text(this, "Design visually. Add motion. Export a real website.", 14f, muted))
        root.addView(UiKit.space(this, 22))
        val create = JellyActionView(this, "+   Create new website") { createProject() }
        root.addView(create, LinearLayout.LayoutParams(-1, UiKit.dp(this, 52)))
        root.addView(UiKit.space(this, 26))
        root.addView(UiKit.text(this, "Recent projects", 19f, ink, true))
        root.addView(UiKit.space(this, 12))
        val recent = repository.all().take(3)
        if (recent.isEmpty()) root.addView(emptyState("Your first canvas is waiting", "Create a website to start designing."))
        else recent.forEach { root.addView(projectCard(it)) }
        root.addView(UiKit.space(this, 20))
        root.addView(UiKit.text(this, "A simple creative workflow", 17f, ink, true))
        root.addView(UiKit.space(this, 8))
        root.addView(UiKit.text(this, "Add elements → style your canvas → preview mobile and desktop → build your website ZIP.", 14f, muted))
        scroll.addView(root)
        host.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        return host
    }

    private fun projectsPage(): View {
        val scroll = ScrollView(this)
        val root = pageShell()
        root.addView(UiKit.text(this, "Projects", 28f, ink, true))
        root.addView(UiKit.space(this, 8))
        root.addView(UiKit.text(this, "Your editable website designs and exports.", 14f, muted))
        root.addView(UiKit.space(this, 16))
        val projectList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun populateProjects(filter: String) {
            projectList.removeAllViews()
            val filtered = repository.all().filter { it.name.contains(filter, true) }
            if (filtered.isEmpty()) projectList.addView(emptyState("No projects found", "Create a new website or change your search."))
            else filtered.forEach { projectList.addView(projectCard(it, true)) }
        }
        val search = ExpandingSearchView(this) { filter -> query = filter; populateProjects(filter) }
        root.addView(search, LinearLayout.LayoutParams(-1, UiKit.dp(this, 48)))
        root.addView(UiKit.space(this, 14))
        root.addView(projectList)
        populateProjects(query)
        root.addView(UiKit.space(this, 14))
        root.addView(UiKit.text(this, "Exported websites", 18f, ink, true))
        repository.all().flatMap { p -> p.artifacts.map { p.name to it } }.forEach { (name, path) ->
            val f = java.io.File(path)
            if (f.exists()) {
                val card = UiKit.panel(this)
                card.addView(UiKit.text(this, name, 14f, ink, true))
                card.addView(UiKit.text(this, f.name, 12f, muted))
                val actions = UiKit.row(this)
                actions.addView(UiKit.button(this, "Preview") {
                    val siteFolder = File(f.parentFile, f.nameWithoutExtension)
                    if (File(siteFolder, "index.html").exists()) startActivity(Intent(this, PreviewActivity::class.java).putExtra("site_path", siteFolder.absolutePath))
                    else Toast.makeText(this, "Preview files are no longer available. Rebuild the project.", Toast.LENGTH_SHORT).show()
                })
                actions.addView(UiKit.button(this, "Share ZIP") { shareFile(f) })
                actions.addView(UiKit.button(this, "Delete") { AlertDialog.Builder(this).setTitle("Delete export?").setNegativeButton("Cancel", null).setPositiveButton("Delete") { _, _ -> f.delete(); File(f.parentFile, f.nameWithoutExtension).deleteRecursively(); renderTab("Projects") }.show() })
                card.addView(actions)
                root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = UiKit.dp(this@MainActivity, 10) })
            }
        }
        scroll.addView(root)
        return scroll
    }

    private fun settingsPage(): View {
        val scroll = ScrollView(this)
        val root = pageShell()
        root.addView(UiKit.text(this, "Settings", 28f, ink, true))
        root.addView(UiKit.space(this, 8))
        root.addView(UiKit.text(this, "Keep your workspace comfortable and responsive.", 14f, muted))
        root.addView(UiKit.space(this, 18))
        val motionRow = UiKit.panel(this)
        motionRow.orientation = LinearLayout.HORIZONTAL; motionRow.gravity = Gravity.CENTER_VERTICAL
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(UiKit.text(this, "Interface motion", 15f, ink, true))
        labels.addView(UiKit.text(this, "Reduce decorative movement and save battery.", 12f, muted))
        motionRow.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        val prefs = getSharedPreferences("dropmarkup_settings", MODE_PRIVATE)
        val toggle = SquashSwitch(this, prefs.getBoolean("motion", true)) { value -> prefs.edit().putBoolean("motion", value).apply(); MotionEffects.motionEnabled = value }
        motionRow.addView(toggle)
        root.addView(motionRow, LinearLayout.LayoutParams(-1, -2))
        root.addView(UiKit.space(this, 12))
        val info = UiKit.panel(this)
        info.addView(UiKit.text(this, "About DropMarkup", 16f, ink, true))
        info.addView(UiKit.space(this, 6))
        info.addView(UiKit.text(this, "A native visual website studio. Projects stay on this device. Exported ZIP files contain your website files.", 13f, muted))
        info.addView(UiKit.space(this, 8))
        info.addView(UiKit.text(this, "Version 1.0.0 · Kotlin + XML", 12f, muted))
        root.addView(info, LinearLayout.LayoutParams(-1, -2))
        scroll.addView(root)
        return scroll
    }

    private fun projectCard(project: ProjectDocument, withActions: Boolean = false): View {
        val card = UiKit.panel(this)
        card.addView(UiKit.text(this, project.name, 16f, ink, true))
        card.addView(UiKit.space(this, 5))
        card.addView(UiKit.text(this, "Edited ${android.text.format.DateFormat.format("MMM d, HH:mm", project.updatedAt)} · ${project.mobileElements.size} mobile elements", 12f, muted))
        card.addView(UiKit.space(this, 10))
        val row = UiKit.row(this)
        row.addView(UiKit.button(this, "Open editor", true) { openEditor(project.id) }, LinearLayout.LayoutParams(0, -2, 1f))
        if (withActions) {
            row.addView(UiKit.button(this, "Rename") { renameProject(project) })
            row.addView(UiKit.button(this, "Delete") { confirmDelete(project) })
        }
        card.addView(row)
        MotionEffects.applyTilt(card)
        MotionEffects.stagger(card, repository.all().indexOfFirst { it.id == project.id })
        return card.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = UiKit.dp(this@MainActivity, 12) } }
    }

    private fun emptyState(title: String, description: String): View = UiKit.panel(this).apply {
        addView(UiKit.text(this@MainActivity, title, 16f, ink, true))
        addView(UiKit.space(this@MainActivity, 5))
        addView(UiKit.text(this@MainActivity, description, 13f, muted))
    }

    private fun createProject() {
        val input = EditText(this).apply { hint = "Website name"; setText("My new website") }
        AlertDialog.Builder(this).setTitle("Create website").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Create") { _, _ ->
                val project = ProjectDocument(name = input.text.toString().trim().ifBlank { "Untitled website" })
                repository.save(project); openEditor(project.id)
            }.show()
    }

    private fun renameProject(project: ProjectDocument) {
        val input = EditText(this).apply { setText(project.name) }
        AlertDialog.Builder(this).setTitle("Rename project").setView(input).setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ -> project.name = input.text.toString().trim().ifBlank { project.name }; repository.save(project); renderTab("Projects") }.show()
    }

    private fun duplicateProject(project: ProjectDocument) {
        val copy = ProjectDocument.fromJson(project.toJson()).copy(id = java.util.UUID.randomUUID().toString(), name = "${project.name} copy", updatedAt = System.currentTimeMillis(), artifacts = mutableListOf())
        repository.save(copy)
        renderTab("Projects")
        Toast.makeText(this, "Project duplicated", Toast.LENGTH_SHORT).show()
    }

    private fun confirmDelete(project: ProjectDocument) {
        val dialog = AlertDialog.Builder(this).setTitle("Delete ${project.name}?")
            .setMessage("Hold the confirmation button until its progress completes. This removes the editable project from this device.")
            .setNegativeButton("Cancel", null).create()
        val hold = JellyActionView(this, "Hold to delete", holdToConfirm = true) {
            repository.delete(project.id); dialog.dismiss(); renderTab("Projects")
        }
        dialog.setView(hold, UiKit.dp(this, 20), UiKit.dp(this, 8), UiKit.dp(this, 20), UiKit.dp(this, 16))
        dialog.show()
    }

    private fun openEditor(id: String) { startActivity(Intent(this, EditorActivity::class.java).putExtra("project_id", id)) }
    private fun shareFile(file: java.io.File) {
        val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.provider", file)
        val intent = Intent(Intent.ACTION_SEND).apply { type = "application/zip"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        startActivity(Intent.createChooser(intent, "Share website ZIP"))
    }

    override fun onResume() { super.onResume(); if (::content.isInitialized) renderTab(currentTab) }
}
