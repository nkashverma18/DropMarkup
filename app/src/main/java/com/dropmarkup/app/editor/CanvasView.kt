package com.dropmarkup.app.editor

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import com.dropmarkup.app.data.ElementModel
import com.dropmarkup.app.data.ElementType
import kotlin.math.max
import kotlin.math.min

class CanvasView(context: Context) : View(context) {
    var elements: MutableList<ElementModel> = mutableListOf()
        set(value) { field = value; invalidate() }
    var pageBackground: String = "#FFFFFF"
        set(value) { field = value; invalidate() }
    var backgroundMode: String = "solid"
        set(value) { field = value; if (value == "rgb" && isAttachedToWindow && motionEnabled) rgbAnimator.start() else rgbAnimator.cancel(); invalidate() }
    var gradientColors: List<String> = listOf("#F7F7F4", "#E9E6DF")
        set(value) { field = value; invalidate() }
    var lightColor: String = "#E6B89C"
        set(value) { field = value; invalidate() }
    var lightX: Float = .68f
    var lightY: Float = .22f
    var lightSize: Float = .70f
    var lightIntensity: Float = .33f
    var gradientAngle: Int = 135
    var motionEnabled: Boolean = true
    private val bitmapCache = HashMap<String, Bitmap>()
    var desktopMode = false
        set(value) { field = value; invalidate() }
    var selectedIndex = -1
        set(value) { field = value; invalidate() }
    var onSelectionChanged: ((Int) -> Unit)? = null
    var onElementsChanged: (() -> Unit)? = null
    private var rgbPhase = 0f
    private val rgbAnimator = android.animation.ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 9000L; repeatCount = android.animation.ValueAnimator.INFINITE
        addUpdateListener { rgbPhase = it.animatedValue as Float; invalidate() }
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false
    private var resizing = false
    private val density get() = resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(237, 237, 233))
        val maxW = width - 24f * density
        val maxH = height - 24f * density
        val ratio = if (desktopMode) 1.45f else 0.56f
        val pageW = min(maxW, maxH * ratio)
        val pageH = pageW / ratio
        val left = (width - pageW) / 2f
        val top = (height - pageH) / 2f
        paint.color = Color.WHITE
        paint.setShadowLayer(18f * density, 0f, 6f * density, 0x22000000)
        canvas.drawRoundRect(left, top, left + pageW, top + pageH, 8f * density, 8f * density, paint)
        paint.clearShadowLayer()
        paint.shader = when (backgroundMode) {
            "gradient" -> {
                val radians = Math.toRadians(gradientAngle.toDouble())
                val dx = kotlin.math.cos(radians).toFloat() * pageW * .5f
                val dy = kotlin.math.sin(radians).toFloat() * pageH * .5f
                android.graphics.LinearGradient(left + pageW * .5f - dx, top + pageH * .5f - dy, left + pageW * .5f + dx, top + pageH * .5f + dy,
                    gradientColors.take(4).map { parseColor(it, Color.WHITE) }.toIntArray(), null, Shader.TileMode.CLAMP)
            }
            "lighting" -> android.graphics.RadialGradient(left + pageW * lightX, top + pageH * lightY, pageW * lightSize,
                intArrayOf((parseColor(lightColor, 0x55E6B89C) and 0x00FFFFFF) or ((lightIntensity.coerceIn(0f, 1f) * 255).toInt() shl 24), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
            "rgb" -> android.graphics.LinearGradient(left, top, left + pageW, top + pageH,
                gradientColors.take(4).map { parseColor(it, Color.WHITE) }.toIntArray(), null, Shader.TileMode.MIRROR).also { shader ->
                    val matrix = Matrix(); matrix.setRotate(rgbPhase, left + pageW / 2f, top + pageH / 2f); shader.setLocalMatrix(matrix)
                }
            else -> null
        }
        paint.color = parseColor(pageBackground, Color.WHITE)
        canvas.drawRoundRect(left, top, left + pageW, top + pageH, 8f * density, 8f * density, paint)
        paint.shader = null
        val list = elements
        list.forEachIndexed { index, e ->
            if (desktopMode && !e.visibleDesktop || !desktopMode && !e.visibleMobile) return@forEachIndexed
            val x = left + e.x * pageW
            val y = top + e.y * pageH
            val w = e.width * pageW
            val h = e.height * pageH
            val rect = RectF(x, y, x + w, y + h)
            canvas.save()
            canvas.rotate(e.rotation, rect.centerX(), rect.centerY())
            when (e.type) {
                ElementType.TEXT -> {
                    textPaint.color = parseColor(e.color, Color.DKGRAY)
                    textPaint.alpha = (e.opacity.coerceIn(0f, 1f) * 255).toInt()
                    textPaint.textSize = e.fontSize * density * (pageW / 360f).coerceIn(.7f, 1.3f)
                    textPaint.typeface = if (e.fontAssetPath.isNotBlank() && java.io.File(e.fontAssetPath).exists()) runCatching { Typeface.createFromFile(e.fontAssetPath) }.getOrDefault(Typeface.create(e.fontFamily.ifBlank { "sans-serif" }, Typeface.BOLD)) else Typeface.create(e.fontFamily.ifBlank { "sans-serif" }, Typeface.BOLD)
                    val words = e.text.split("\n")
                    if (e.textGradientColors.size >= 2 && e.gradientTargetText.isNotBlank() && words.size == 1 && e.text.contains(e.gradientTargetText)) {
                        val line = e.text
                        val start = line.indexOf(e.gradientTargetText)
                        val prefix = line.substring(0, start); val suffix = line.substring(start + e.gradientTargetText.length)
                        textPaint.shader = null
                        canvas.drawText(prefix, x + 2f, y + textPaint.textSize, textPaint)
                        val targetX = x + 2f + textPaint.measureText(prefix)
                        val targetWidth = textPaint.measureText(e.gradientTargetText).coerceAtLeast(1f)
                        textPaint.shader = LinearGradient(targetX, y, targetX + targetWidth, y, e.textGradientColors.take(4).map { parseColor(it, Color.BLACK) }.toIntArray(), null, Shader.TileMode.CLAMP)
                        canvas.drawText(e.gradientTargetText, targetX, y + textPaint.textSize, textPaint)
                        textPaint.shader = null
                        canvas.drawText(suffix, targetX + targetWidth, y + textPaint.textSize, textPaint)
                    } else {
                        textPaint.shader = if (e.textGradientColors.size >= 2) LinearGradient(x, y, x + w, y, e.textGradientColors.take(4).map { parseColor(it, Color.BLACK) }.toIntArray(), null, Shader.TileMode.CLAMP) else null
                        words.forEachIndexed { line, s -> canvas.drawText(s, x + 2f, y + textPaint.textSize * (line + 1), textPaint) }
                        textPaint.shader = null
                    }
                    textPaint.alpha = 255
                }
                ElementType.IMAGE -> {
                    val bitmap = e.assetPath.takeIf { it.isNotBlank() }?.let { path -> bitmapCache[path] ?: runCatching { BitmapFactory.decodeFile(path) }.getOrNull()?.also { bitmapCache[path] = it } }
                    if (bitmap != null && !bitmap.isRecycled) {
                        paint.color = Color.WHITE; paint.alpha = (e.opacity.coerceIn(0f, 1f) * 255).toInt()
                        canvas.drawBitmap(bitmap, null, rect, paint); paint.alpha = 255
                    } else {
                        paint.color = 0xFFE8E8E3.toInt()
                        canvas.drawRoundRect(rect, 8f * density, 8f * density, paint)
                        paint.color = 0xFF777B80.toInt(); paint.textSize = 12f * density
                        canvas.drawText("Tap Image to import", x + 10f, y + h / 2f, paint)
                    }
                }
                ElementType.SHAPE -> {
                    paint.color = parseColor(e.fill, 0xFFE9E6DF.toInt()); paint.alpha = (e.opacity.coerceIn(0f, 1f) * 255).toInt()
                    canvas.drawRoundRect(rect, e.radius * density, e.radius * density, paint); paint.alpha = 255
                }
                ElementType.BUTTON -> {
                    paint.color = parseColor(e.fill, 0xFFC45A36.toInt()); paint.alpha = (e.opacity.coerceIn(0f, 1f) * 255).toInt()
                    canvas.drawRoundRect(rect, e.radius * density, e.radius * density, paint); paint.alpha = 255
                    textPaint.color = parseColor(e.color, Color.WHITE); textPaint.alpha = (e.opacity.coerceIn(0f, 1f) * 255).toInt()
                    textPaint.textSize = 14f * density
                    textPaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    val tw = textPaint.measureText(e.text)
                    canvas.drawText(e.text, x + (w - tw) / 2f, y + h / 2f + textPaint.textSize / 3f, textPaint); textPaint.alpha = 255
                }
                ElementType.CAROUSEL -> {
                    paint.color = 0xFFE7E5E0.toInt(); canvas.drawRoundRect(rect, 12f, 12f, paint)
                    textPaint.color = 0xFF5C6064.toInt(); textPaint.textSize = 12f * density
                    canvas.drawText("${e.carouselStyle} · ${e.carouselItems.size} slides", x + 10f, y + h / 2f, textPaint)
                }
            }
            canvas.restore()
            if (index == selectedIndex) {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.5f * density; paint.color = 0xFFC45A36.toInt()
                canvas.drawRoundRect(rect, 3f * density, 3f * density, paint)
                paint.style = Paint.Style.FILL
                val handle = 5f * density
                paint.color = Color.WHITE; canvas.drawCircle(rect.right, rect.bottom, handle + density, paint)
                paint.color = 0xFFC45A36.toInt(); canvas.drawCircle(rect.right, rect.bottom, handle, paint)
                paint.color = Color.WHITE; canvas.drawCircle(rect.right, rect.top, handle + density, paint)
                paint.color = 0xFFC45A36.toInt(); canvas.drawCircle(rect.right, rect.top, handle, paint)
            }
        }
    }

    private fun pageRect(): RectF {
        val maxW = width - 24f * density; val maxH = height - 24f * density
        val ratio = if (desktopMode) 1.45f else 0.56f
        val w = min(maxW, maxH * ratio); val h = w / ratio
        return RectF((width - w) / 2f, (height - h) / 2f, (width + w) / 2f, (height + h) / 2f)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val page = pageRect()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y; lastX = event.x; lastY = event.y; dragging = false
                val px = (event.x - page.left) / page.width
                val py = (event.y - page.top) / page.height
                selectedIndex = elements.indexOfLast { e ->
                    val visible = if (desktopMode) e.visibleDesktop else e.visibleMobile
                    visible && px >= e.x && px <= e.x + e.width && py >= e.y && py <= e.y + e.height
                }
                resizing = false
                if (selectedIndex >= 0) {
                    val e = elements[selectedIndex]
                    val right = e.x + e.width; val bottom = e.y + e.height
                    resizing = px >= right - .055f && px <= right + .035f && py >= bottom - .055f && py <= bottom + .035f
                }
                onSelectionChanged?.invoke(selectedIndex); invalidate(); return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (selectedIndex >= 0 && !elements[selectedIndex].locked && (kotlin.math.abs(event.x - downX) + kotlin.math.abs(event.y - downY)) > 5f * density) {
                    dragging = true
                    val e = elements[selectedIndex]
                    if (resizing) {
                        e.width = (e.width + (event.x - lastX) / page.width).coerceIn(.08f, 1f - e.x)
                        e.height = (e.height + (event.y - lastY) / page.height).coerceIn(.05f, 1f - e.y)
                    } else {
                        e.x = (e.x + (event.x - lastX) / page.width).coerceIn(0f, 1f - e.width)
                        e.y = (e.y + (event.y - lastY) / page.height).coerceIn(0f, 1f - e.height)
                    }
                    lastX = event.x; lastY = event.y; invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) onElementsChanged?.invoke()
                performClick(); return true
            }
        }
        return true
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (backgroundMode == "rgb" && motionEnabled) rgbAnimator.start() }
    override fun onDetachedFromWindow() { rgbAnimator.cancel(); bitmapCache.values.forEach { if (!it.isRecycled) it.recycle() }; bitmapCache.clear(); super.onDetachedFromWindow() }
    override fun performClick(): Boolean { super.performClick(); return true }

    companion object {
        fun parseColor(value: String, fallback: Int): Int = try { Color.parseColor(value) } catch (_: Exception) { fallback }
    }
}
