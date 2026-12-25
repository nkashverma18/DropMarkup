package com.dropmarkup.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*
import com.dropmarkup.app.R

object UiKit {
    fun dp(c: Context, n: Int) = (n * c.resources.displayMetrics.density).toInt()
    fun text(c: Context, value: String, size: Float = 14f, color: Int = Color.rgb(23,25,27), bold: Boolean = false): TextView = TextView(c).apply {
        text = value; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    fun button(c: Context, label: String, primary: Boolean = false, action: () -> Unit): TextView = TextView(c).apply {
        text = label; textSize = 13f; gravity = Gravity.CENTER; setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12))
        setTextColor(if (primary) Color.WHITE else Color.rgb(23,25,27))
        background = GradientDrawable().apply { setColor(if (primary) Color.rgb(196,90,54) else Color.WHITE); cornerRadius = dp(c, 13).toFloat(); if (!primary) setStroke(dp(c,1), Color.rgb(230,231,228)) }
        setOnClickListener { action() }
    }
    fun panel(c: Context): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(c, 18), dp(c, 18), dp(c, 18), dp(c, 18))
        background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(c, 18).toFloat(); setStroke(dp(c,1), Color.rgb(230,231,228)) }
    }
    fun row(c: Context): LinearLayout = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    fun space(c: Context, h: Int = 12): View = View(c).apply { layoutParams = LinearLayout.LayoutParams(1, dp(c,h)) }
}
