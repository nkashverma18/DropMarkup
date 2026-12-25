package com.dropmarkup.app.ui

import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import android.os.Bundle
import android.view.Gravity
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.net.Uri
import java.io.File

class PreviewActivity : ComponentActivity() {
    private lateinit var web: WebView
    private var loaded = false
    private var webCreated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (webCreated && web.canGoBack()) web.goBack() else finish() }
        })
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFFF7F7F4.toInt()) }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(12, 6, 12, 6) }
        val back = TextView(this).apply {
            text = "‹"; textSize = 26f; setTextColor(0xFF17191B.toInt()); gravity = Gravity.CENTER
            setOnClickListener { finish() }
        }
        bar.addView(back, LinearLayout.LayoutParams(42, 44))
        val title = TextView(this).apply { text = "Preview"; textSize = 15f; setTextColor(0xFF17191B.toInt()); setTypeface(typeface, android.graphics.Typeface.BOLD) }
        bar.addView(title, LinearLayout.LayoutParams(0, 44, 1f))
        bar.addView(modeButton("Auto") { setMode("auto") })
        bar.addView(modeButton("Mobile") { setMode("mobile") })
        bar.addView(modeButton("Desktop") { setMode("desktop") })
        root.addView(bar)

        web = WebView(this)
        webCreated = true
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true
        web.settings.allowContentAccess = false
        web.settings.javaScriptCanOpenWindowsAutomatically = false
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) { loaded = true }
        }
        web.webChromeClient = WebChromeClient()
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        val folder = File(intent.getStringExtra("site_path").orEmpty())
        val index = File(folder, "index.html")
        if (index.exists()) web.loadUrl(Uri.fromFile(index).toString())
        else web.loadData("<h2>Preview unavailable</h2><p>The generated index.html was not found.</p>", "text/html", "UTF-8")
    }

    private fun modeButton(label: String, action: () -> Unit) = TextView(this).apply {
        text = label; textSize = 11f; setTextColor(Color.rgb(196, 90, 54)); gravity = Gravity.CENTER
        setPadding(8, 8, 8, 8); setOnClickListener { action() }
    }

    private fun setMode(mode: String) {
        val script = when (mode) {
            "mobile" -> "document.querySelector('.dm-mobile').style.display='block';document.querySelector('.dm-desktop').style.display='none';document.querySelector('.dm-mobile').style.width='min(100%,430px)';document.querySelector('meta[name=viewport]').setAttribute('content','width=device-width,initial-scale=1');"
            "desktop" -> "document.querySelector('.dm-mobile').style.display='none';document.querySelector('.dm-desktop').style.display='block';document.querySelector('.dm-desktop').style.width='100%';document.querySelector('meta[name=viewport]').setAttribute('content','width=1440,initial-scale=0.5');"
            else -> "document.querySelector('.dm-mobile').style.display='';document.querySelector('.dm-desktop').style.display='';document.querySelector('.dm-mobile').style.width='';document.querySelector('.dm-desktop').style.width='';document.querySelector('meta[name=viewport]').setAttribute('content','width=device-width,initial-scale=1');"
        }
        if (loaded) web.evaluateJavascript(script, null)
    }

    override fun onDestroy() { web.stopLoading(); web.loadUrl("about:blank"); web.destroy(); super.onDestroy() }
}
