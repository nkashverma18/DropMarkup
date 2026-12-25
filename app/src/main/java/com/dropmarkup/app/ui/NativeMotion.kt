package com.dropmarkup.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.abs

/** XML/View-system adaptation of Cool Gits' Compose motion skills. */
class JellyActionView(context: Context, label: String, private val holdToConfirm: Boolean = false, private val action: () -> Unit) : TextView(context) {
    private var downX = 0f
    private var downY = 0f
    private var held = false
    private var progress = 0f
    private var holdAnimator: ValueAnimator? = null
    private var offsetX = 0f
    private var offsetY = 0f
    init {
        text = label; textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        setPadding(22, 14, 22, 14); setBackgroundColor(Color.TRANSPARENT)
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        isClickable = true
    }
    override fun onDraw(canvas: Canvas) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = height / 2f
        p.color = Color.rgb(196, 90, 54)
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, p)
        if (progress > 0f) { p.color = Color.rgb(38, 122, 87); canvas.drawRoundRect(0f, 0f, width * progress, height.toFloat(), r, r, p) }
        super.onDraw(canvas)
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y; held = true
                animate().scaleX(1.06f).scaleY(.92f).setDuration(110).start()
                if (holdToConfirm) {
                    holdAnimator?.cancel()
                    holdAnimator = ValueAnimator.ofFloat(progress, 1f).apply {
                        duration = 1200L; addUpdateListener { progress = it.animatedValue as Float; invalidate() }
                        addListener(object : android.animation.AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: android.animation.Animator) { if (held && progress >= .999f) { held = false; action() }; progress = 0f; invalidate() }
                        }); start()
                    }
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX; val dy = event.y - downY
                if (!holdToConfirm && abs(dx) + abs(dy) < 160f) { offsetX = dx * .25f; offsetY = dy * .25f; translationX = offsetX; translationY = offsetY; rotation = offsetX / 10f; scaleX = 1.06f + abs(offsetX) / 500f; scaleY = .92f + abs(offsetY) / 300f }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasHeld = held; held = false; holdAnimator?.cancel()
                if (holdToConfirm) { progress = 0f; invalidate() }
                else if (event.actionMasked == MotionEvent.ACTION_UP && abs(event.x - downX) + abs(event.y - downY) < 40f) performClick()
                animate().translationX(0f).translationY(0f).rotation(0f).scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(OvershootInterpolator(1.8f)).start()
                return true
            }
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); action(); return true }
}

class SourceLightView(context: Context) : View(context) {
    var lightColor: Int = Color.rgb(230, 184, 156)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 7000L; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }
    var motionEnabled = true
        set(value) { field = value; if (value) animator.start() else { animator.cancel(); phase = .5f; invalidate() } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (motionEnabled) animator.start() }
    override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(247, 247, 244))
        val xTop = width * phase
        paint.shader = android.graphics.RadialGradient(xTop, height * .12f, width.toFloat(), intArrayOf((lightColor and 0x00FFFFFF) or (0x55 shl 24), 0x00FFFFFF), null, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        val xBottom = width * (1f - phase)
        paint.shader = android.graphics.RadialGradient(xBottom, height * .92f, width.toFloat(), intArrayOf(0x33D7D2C8, 0x00FFFFFF), null, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }
}

class SquashSwitch(context: Context, initial: Boolean, private val changed: (Boolean) -> Unit) : View(context) {
    var checked = initial
        set(value) { if (field == value) return; field = value; animateThumb(value); changed(value) }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var progress = if (initial) 1f else 0f
    private var thumbAnimator: ValueAnimator? = null
    init { setOnClickListener { checked = !checked } }
    private fun animateThumb(on: Boolean) {
        thumbAnimator?.cancel()
        thumbAnimator = ValueAnimator.ofFloat(progress, if (on) 1f else 0f).apply {
            duration = 360; interpolator = OvershootInterpolator(1.15f)
            addUpdateListener { progress = (it.animatedValue as Float).coerceIn(0f, 1f); invalidate() }; start()
        }
    }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) { setMeasuredDimension((68 * resources.displayMetrics.density).toInt(), (38 * resources.displayMetrics.density).toInt()) }
    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density; val w = width.toFloat(); val h = height.toFloat()
        p.color = if (checked) Color.rgb(196, 90, 54) else Color.rgb(210, 211, 207)
        canvas.drawRoundRect(RectF(0f, 0f, w, h), h / 2, h / 2, p)
        val x = (4f + 30f * progress) * d
        val stretch = (kotlin.math.sin(progress * Math.PI).toFloat() * 12f) * d
        p.color = Color.WHITE
        canvas.drawRoundRect(RectF(x - stretch / 2, 4f * d, x + 30f * d + stretch / 2, 34f * d), 15f * d, 15f * d, p)
    }
    override fun onDetachedFromWindow() { thumbAnimator?.cancel(); super.onDetachedFromWindow() }
}

class ExpandingSearchView(context: Context, private val onQuery: (String) -> Unit) : FrameLayout(context) {
    private val field = android.widget.EditText(context)
    private val button = TextView(context)
    private var expanded = false
    init {
        setBackgroundColor(Color.rgb(241, 241, 237)); field.hint = "Search projects"; field.textSize = 14f
        field.background = null; field.visibility = GONE
        button.text = "⌕"; button.textSize = 25f; button.gravity = Gravity.CENTER
        addView(field, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { leftMargin = 48 })
        addView(button, LayoutParams(48, LayoutParams.MATCH_PARENT, Gravity.START))
        button.setOnClickListener { expanded = !expanded; field.visibility = if (expanded) VISIBLE else GONE; animate().alpha(1f).setDuration(220).start(); if (!expanded) { field.setText(""); onQuery("") } }
        field.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { onQuery(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
    }
}

/** Native View adaptation of the Cool Gits loading button skill. */
class LoadingActionView(context: Context, private val label: String, private val action: () -> Unit) : TextView(context) {
    private var angle = 0f
    private val spinnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2.2f * resources.displayMetrics.density; strokeCap = Paint.Cap.ROUND }
    private val spinner = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 850; repeatCount = ValueAnimator.INFINITE
        addUpdateListener { angle = it.animatedValue as Float; invalidate() }
    }
    var loading: Boolean = false
        set(value) {
            field = value; text = if (value) "Building" else label; isEnabled = !value; alpha = if (value) .9f else 1f
            if (value) spinner.start() else spinner.cancel()
            invalidate()
        }
    init {
        text = label; gravity = Gravity.CENTER; textSize = 13f; setTextColor(Color.WHITE)
        setPadding(18, 12, 18, 12); isClickable = true
        background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.rgb(196, 90, 54)); cornerRadius = 14f * resources.displayMetrics.density }
        setOnClickListener { if (!loading) action() }
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (loading) {
            val d = resources.displayMetrics.density; val r = 7f * d
            val cx = width - 17f * d; val cy = height / 2f
            canvas.drawArc(cx-r, cy-r, cx+r, cy+r, angle, 270f, false, spinnerPaint)
        }
    }
    override fun onDetachedFromWindow() { spinner.cancel(); super.onDetachedFromWindow() }
}

/** Lightweight skeleton placeholder; no infinite animator when detached. */
class SkeletonBlock(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private val pulse = ValueAnimator.ofFloat(.2f, .6f).apply {
        duration = 800; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); pulse.start() }
    override fun onDetachedFromWindow() { pulse.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        paint.color = Color.rgb(231, 231, 226)
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 12f, 12f, paint)
        paint.color = Color.argb((phase * 35).toInt(), 255, 255, 255)
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 12f, 12f, paint)
    }
}

/** Sliding selected pill navigation adapted from the uploaded Compose skill. */
class SlidingPillNavigation(context: Context) : android.widget.LinearLayout(context) {
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(196, 90, 54) }
    private var selected = 0f
    private var target = 0f
    private var animator: ValueAnimator? = null
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var swiping = false
    private val labels = listOf("Home", "Projects", "Settings")
    var onTabSelected: ((String) -> Unit)? = null
    init {
        orientation = HORIZONTAL
        setWillNotDraw(false)
        setPadding(dp(5), dp(5), dp(5), dp(5))
        labels.forEachIndexed { index, label ->
            val item = TextView(context).apply {
                text = label; gravity = Gravity.CENTER; textSize = 13f
                setTextColor(if (index == 0) Color.WHITE else Color.rgb(104, 108, 111))
                setOnClickListener { select(index, true) }
            }
            addView(item, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(Color.WHITE); cornerRadius = dp(22).toFloat(); setStroke(dp(1), Color.rgb(231, 231, 226))
        }
    }
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { touchStartX = event.x; touchStartY = event.y; swiping = false }
            MotionEvent.ACTION_MOVE -> if (kotlin.math.abs(event.x - touchStartX) > dp(18) && kotlin.math.abs(event.x - touchStartX) > kotlin.math.abs(event.y - touchStartY)) swiping = true
        }
        return swiping || super.onInterceptTouchEvent(event)
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!swiping) return super.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val usable = (width - paddingLeft - paddingRight).coerceAtLeast(1)
            val index = ((event.x - paddingLeft) / usable * 3f).toInt().coerceIn(0, 2)
            select(index, true); swiping = false; return true
        }
        return true
    }
    fun select(index: Int, notify: Boolean = false) {
        val next = index.coerceIn(0, labels.lastIndex).toFloat()
        animator?.cancel(); animator = ValueAnimator.ofFloat(selected, next).apply {
            duration = 300; interpolator = OvershootInterpolator(1.05f)
            addUpdateListener { selected = it.animatedValue as Float; updateTextColors(); invalidate() }; start()
        }
        if (notify) onTabSelected?.invoke(labels[index])
    }
    private fun updateTextColors() {
        for (i in 0 until childCount) (getChildAt(i) as? TextView)?.setTextColor(if (kotlin.math.abs(selected - i) < .48f) Color.WHITE else Color.rgb(104,108,111))
    }
    override fun onDraw(canvas: Canvas) {
        val cell = (width - paddingLeft - paddingRight).toFloat() / 3f
        val left = paddingLeft + selected * cell + dp(2)
        val rect = android.graphics.RectF(left, paddingTop + dp(1).toFloat(), left + cell - dp(4), height - paddingBottom - dp(1).toFloat())
        canvas.drawRoundRect(rect, dp(18).toFloat(), dp(18).toFloat(), pill)
        super.onDraw(canvas)
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}

/** Adds a restrained 4.5-degree finger tilt to tappable cards. */
object MotionEffects {
    var motionEnabled: Boolean = true
    fun applyTilt(view: View) {
        if (!motionEnabled) return
        var startX = 0f; var startY = 0f
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startX = event.x; startY = event.y; true }
                MotionEvent.ACTION_MOVE -> {
                    val nx = (event.x / v.width.coerceAtLeast(1) - .5f).coerceIn(-.5f,.5f)
                    val ny = (event.y / v.height.coerceAtLeast(1) - .5f).coerceIn(-.5f,.5f)
                    v.rotationY = nx * 9f; v.rotationX = -ny * 9f; v.scaleX = .98f; v.scaleY = .98f; true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().rotationX(0f).rotationY(0f).scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(.8f)).start()
                    if (event.actionMasked == MotionEvent.ACTION_UP) v.performClick()
                    true
                }
                else -> false
            }
        }
    }

    fun stagger(view: View, index: Int, enabled: Boolean = true) {
        if (!enabled || !motionEnabled) return
        view.alpha = 0f; view.translationY = 24f; view.scaleX = .98f
        view.animate().alpha(1f).translationY(0f).scaleX(1f)
            .setStartDelay((index.coerceAtMost(6) * 60L)).setDuration(360)
            .setInterpolator(OvershootInterpolator(.75f)).start()
    }
    fun enterPage(view: View) {
        if (!motionEnabled) return
        view.alpha = 0f; view.translationX = 48f
        view.animate().alpha(1f).translationX(0f).setDuration(260)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }
}
