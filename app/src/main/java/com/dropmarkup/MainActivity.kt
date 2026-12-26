package com.dropmarkup

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.webkit.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject
import java.io.File

class MainActivity : ComponentActivity() {
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(0), androidx.activity.SystemBarStyle.dark(0))
    val prefs = getSharedPreferences("settings", MODE_PRIVATE)
    setContent {
      var motion by remember { mutableStateOf(prefs.getBoolean("motion", true)) }
      MaterialTheme(darkColorScheme(primary = Accent, background = Ink, surface = Panel, onBackground = Paper, onSurface = Paper)) {
        CompositionLocalProvider(LocalMotion provides motion) {
          Surface(Modifier.fillMaxSize(), color = Ink) {
            App(File(filesDir, "projects").apply { mkdirs() }) { motion = it; prefs.edit().putBoolean("motion", it).apply() }
          }
        }
      }
    }
  }
}

@Composable fun App(dir: File, setMotion: (Boolean) -> Unit) {
  val stack = remember { mutableStateListOf("home") }
  var version by remember { mutableStateOf(0) }
  val back = rememberGraphicsLayer()
  val motion = LocalMotion.current
  val page = stack.last()
  fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex); version++ }
  BackHandler(stack.size > 1) { pop() }
  if (page.startsWith("edit:")) { Editor(File(dir, page.drop(5)), ::pop); return }
  val projects = remember(version) { dir.listFiles().orEmpty().sortedByDescending { it.lastModified() } }
  Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().drawWithContent { back.record { this@drawWithContent.drawContent() }; drawLayer(back) }
      .background(Ink).statusBarsPadding().padding(horizontal = 20.dp)) {
      Text(if (page == "home") "DropMarkup" else page.replaceFirstChar { it.uppercase() },
        Modifier.padding(vertical = 20.dp), fontSize = 32.sp, fontWeight = FontWeight.Bold)
      AnimatedContent(page, transitionSpec = {
        if (motion) slideInHorizontally { it / 3 } + fadeIn() togetherWith fadeOut() else EnterTransition.None togetherWith ExitTransition.None
      }, label = "page") { p ->
        if (p == "settings") Row(Modifier.fillMaxSize(), Arrangement.SpaceBetween) {
          Text("Animations"); Switch(motion, setMotion)
        } else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 130.dp)) {
          if (p == "home") item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Paper).padding(24.dp), Arrangement.spacedBy(16.dp)) {
              Text("Design a page. Get the website.", color = Ink, fontSize = 22.sp)
              Jelly("New project") { stack.add("edit:${System.currentTimeMillis()}.json") }
            }
          }
          if (projects.isEmpty()) item { Text("No projects yet") }
          itemsIndexed(projects, key = { _, f -> f.name }) { i, f ->
            Row(Modifier.animateItem().fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel)
              .clickable { stack.add("edit:${f.name}") }.padding(18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
              Text("Project ${projects.size - i}")
              if (p == "projects") Jelly("Hold to delete", holdMs = 1200) { f.delete(); version++ }
              else Icon(Icons.Rounded.ChevronRight, "Open")
            }
          }
        }
      }
    }
    Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp).fillMaxWidth().height(68.dp).glass(back)) {
      listOf("home" to Icons.Rounded.Home, "projects" to Icons.Rounded.Folder, "settings" to Icons.Rounded.Settings).forEach { (name, icon) ->
        Box(Modifier.weight(1f).fillMaxHeight().padding(6.dp).clip(CircleShape).background(if (page == name) Accent else Color.Transparent)
          .clickable { if (page != name) { if (name == "home") { while (stack.size > 1) stack.removeAt(stack.lastIndex) } else stack.add(name) } },
          Alignment.Center) { Icon(icon, name, tint = Color.White) }
      }
    }
  }
}

class Bridge(private val onSave: (String) -> Unit, private val onSelect: (String) -> Unit) {
  @JavascriptInterface fun save(json: String) = onSave(json)
  @JavascriptInterface fun selected(type: String) = onSelect(type)
}

@Composable fun Tool(icon: ImageVector, label: String, onClick: () -> Unit) {
  Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(14.dp, 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(icon, null); Text(label, fontSize = 12.sp)
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable fun Editor(file: File, close: () -> Unit) {
  val context = LocalContext.current
  var selected by remember { mutableStateOf("") }
  var preview by remember { mutableStateOf(false) }
  var ready by remember { mutableStateOf(false) }
  val web = remember {
    WebView(context).apply {
      settings.javaScriptEnabled = true
      setBackgroundColor(android.graphics.Color.TRANSPARENT)
      addJavascriptInterface(Bridge({ file.writeText(it) }, { selected = it }), "Android")
      webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String) {
          val json = if (file.exists()) file.readText() else ""
          view.evaluateJavascript("load(${JSONObject.quote(json)})") { ready = true }
        }
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
          if (request.url.scheme == "http" || request.url.scheme == "https")
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
          return true
        }
      }
      loadUrl("file:///android_asset/canvas.html")
    }
  }
  DisposableEffect(Unit) { onDispose { web.destroy() } }
  fun js(code: String) { if (ready) web.evaluateJavascript(code, null) }
  fun dataUrl(uri: Uri): String? {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    if (bytes.size > 4_000_000) { android.widget.Toast.makeText(context, "Pick a file under 4 MB", 0).show(); return null }
    return "data:${context.contentResolver.getType(uri) ?: "font/ttf"};base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
  }
  val image = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
    uri?.let(::dataUrl)?.let { js("ed.image(${JSONObject.quote(it)})") }
  }
  val font = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
    uri?.let(::dataUrl)?.let { js("ed.font('font${System.currentTimeMillis()}', ${JSONObject.quote(it)})") }
  }
  fun setPreview(on: Boolean) { preview = on; js("ed.preview($on)") }
  BackHandler(preview) { setPreview(false) }

  Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
    Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
      IconButton(close) { Icon(Icons.Rounded.ArrowBack, "Back") }
      Jelly(if (preview) "Edit" else "Preview") { setPreview(!preview) }
    }
    Box(Modifier.weight(1f)) {
      AndroidView({ web }, Modifier.fillMaxSize())
      if (!ready) Box(Modifier.fillMaxSize().padding(20.dp).clip(RoundedCornerShape(20.dp)).background(Panel))
    }
    if (!preview) {
      if (selected.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.SpaceEvenly) {
          listOf("#111111", "#ffffff", "#ff5b2e", "#8a8a8a", "#1677ff", "#19a463").forEach { c ->
            Box(Modifier.size(30.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor(c)))
              .border(1.dp, Paper, CircleShape).clickable { js("ed.color('$c')") })
          }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
          if (selected == "text" || selected == "button") {
            Tool(Icons.Rounded.Edit, "Edit") { js("ed.edit()") }
            Tool(Icons.Rounded.Add, "Bigger") { js("ed.size(2)") }
            Tool(Icons.Rounded.Remove, "Smaller") { js("ed.size(-2)") }
            Tool(Icons.Rounded.FontDownload, "Font") { font.launch("*/*") }
          }
          if (selected == "button") Tool(Icons.Rounded.Bolt, "On tap") { js("ed.action()") }
          Tool(Icons.Rounded.FlipToFront, "Front") { js("ed.front()") }
          Tool(Icons.Rounded.Delete, "Delete") { js("ed.remove()") }
        }
      }
      Row(Modifier.fillMaxWidth().background(Panel), Arrangement.SpaceEvenly) {
        Tool(Icons.Rounded.TextFields, "Text") { js("ed.text()") }
        Tool(Icons.Rounded.Image, "Image") { image.launch("image/*") }
        Tool(Icons.Rounded.Category, "Shape") { js("ed.shape()") }
        Tool(Icons.Rounded.SmartButton, "Button") { js("ed.button()") }
        Tool(Icons.Rounded.Description, "Pages") { js("ed.pages()") }
      }
    }
  }
}
