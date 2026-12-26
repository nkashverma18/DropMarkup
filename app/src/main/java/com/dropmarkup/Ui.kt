package com.dropmarkup

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.shape.RoundedCornerShape

val Accent = Color(0xFFFF5B2E)
val Ink = Color(0xFF0C0C0D)
val Panel = Color(0xFF1A1A1D)
val Paper = Color(0xFFF7F5F0)
val LocalMotion = compositionLocalOf { true }

/** Magnetic pull toward the finger, jelly spring on release. holdMs > 0 means hold to confirm. */
@Composable fun Jelly(text: String, busy: Boolean = false, holdMs: Int = 0, done: Boolean = false, onClick: () -> Unit) {
  val pos = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
  val fill = remember { Animatable(0f) }
  var down by remember { mutableStateOf(false) }
  val press by animateFloatAsState(if (down) 1f else 0f, spring(0.3f, 300f), label = "press")
  val scope = rememberCoroutineScope()
  val motion = LocalMotion.current
  val grain = remember { java.util.Random(7).let { r -> List(220) { Offset(r.nextFloat(), r.nextFloat()) } } }
  val click by rememberUpdatedState(onClick)
  LaunchedEffect(down) {
    if (down && holdMs > 0) { fill.animateTo(1f, tween(holdMs, easing = LinearEasing)); click(); fill.snapTo(0f) }
    else fill.animateTo(0f)
  }
  Box(Modifier
    .graphicsLayer {
      translationX = pos.value.x; translationY = pos.value.y
      rotationZ = pos.value.x / 10f
      scaleX = 1f + press * 0.06f + kotlin.math.abs(pos.value.x) / 500f
      scaleY = 1f - press * 0.08f + kotlin.math.abs(pos.value.y) / 300f
    }
    .clip(CircleShape).background(if (done) SolidColor(Ink) else Brush.linearGradient(listOf(Accent, Accent)))
    .drawBehind {
      drawRect(Ink, size = size.copy(width = size.width * fill.value))
      drawPoints(grain.map { Offset(it.x * size.width, it.y * size.height) }, PointMode.Points, Paper.copy(0.3f), 2f)
    }
    .semantics { role = Role.Button; onClick(text) { click(); true } }
    .pointerInput(busy, motion) {
      if (!busy) awaitEachGesture {
        val start = awaitFirstDown().position
        down = true
        var moved = 0f
        while (true) {
          val c = awaitPointerEvent().changes.first()
          if (!c.pressed) { if (holdMs == 0 && moved < 40f) click(); break }
          val d = c.position - start
          moved = maxOf(moved, d.getDistance())
          c.consume()
          if (motion) scope.launch { pos.snapTo(d * 0.25f) }
        }
        down = false
        scope.launch { pos.animateTo(Offset.Zero, spring(0.25f, 250f)) }
      }
    }
    .padding(horizontal = 22.dp, vertical = 12.dp), Alignment.Center) {
    if (busy) CircularProgressIndicator(Modifier.size(20.dp), Color.White, 2.dp)
    else Text(text, color = Color.White, fontFamily = FontFamily.Default, fontSize = 16.sp)
  }
}

private const val LENS = """
uniform shader content; uniform float2 size; uniform float d;
half4 main(float2 p) {
  float r = size.y * 0.5;
  float2 n = p - float2(clamp(p.x, r, size.x - r), r);
  float l = length(n);
  float2 dir = n / max(l, 0.001);
  float bevel = min(37.0 * d, r);
  float e = clamp((l - (r - bevel)) / bevel, 0.0, 1.0);
  float2 q = p - dir * (e * e * 48.0 * d * 0.6);
  float2 split = dir * (e * e * 14.0 * d * 0.5);
  float f = 0.4 * 5.0 * d;
  half4 c = (content.eval(q + float2(f, 0.0)) + content.eval(q - float2(f, 0.0)) + content.eval(q + float2(0.0, f)) + content.eval(q - float2(0.0, f))) * 0.25;
  c.r = content.eval(q - split).r;
  c.b = content.eval(q + split).b;
  c.rgb = mix(c.rgb, half3(c.a), 0.12);
  return c + half4(0.08) * e;
}
"""

/** Liquid glass: redraws what is behind, bent at the rim (Android 13+). */
@Composable fun Modifier.glass(back: GraphicsLayer): Modifier {
  val layer = rememberGraphicsLayer()
  var at by remember { mutableStateOf(Offset.Zero) }
  val shader = remember { if (Build.VERSION.SDK_INT >= 33) RuntimeShader(LENS) else null }
  return onGloballyPositioned { at = it.positionInRoot() }.clip(CircleShape).drawBehind {
    layer.record { translate(-at.x, -at.y) { drawLayer(back) } }
    if (Build.VERSION.SDK_INT >= 33 && shader != null) {
      shader.setFloatUniform("size", size.width, size.height)
      shader.setFloatUniform("d", density)
      layer.renderEffect = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
    drawLayer(layer)
    drawRect(Paper.copy(0.16f))
  }.border(1.dp, Brush.verticalGradient(listOf(Paper.copy(0.8f), Accent.copy(0.2f))), CircleShape)
}



val Amber = Color(0xFFFFB627)
val Script = FontFamily(Font(R.font.great_vibes))
val Leaf = RoundedCornerShape(36.dp, 10.dp, 36.dp, 10.dp)

/** Two soft lights drifting behind everything. State is read only while drawing. */
@Composable fun Modifier.lights(dark: Boolean): Modifier {
  val t = if (LocalMotion.current) rememberInfiniteTransition(label = "l").animateFloat(0f, 1f,
    infiniteRepeatable(tween(5000), RepeatMode.Reverse), label = "t") else remember { mutableStateOf(0.5f) }
  return drawBehind {
    drawRect(if (dark) Ink else Color.White)
    fun orb(color: Color, c: Offset) = drawCircle(Brush.radialGradient(listOf(color, color.copy(0f)), c, size.width), size.width, c)
    orb(Accent.copy(0.6f), Offset(size.width * t.value, size.height * 0.12f))
    orb((if (dark) Amber else Amber).copy(0.4f), Offset(size.width * (1f - t.value), size.height * 0.92f))
  }
}

/** Springs into place, one item after another. */
@Composable fun Modifier.pop(i: Int): Modifier {
  val motion = LocalMotion.current
  val p = remember { Animatable(if (motion) 0f else 1f) }
  LaunchedEffect(Unit) { kotlinx.coroutines.delay(minOf(i, 6) * 60L); p.animateTo(1f, spring(0.55f, 220f)) }
  return graphicsLayer { alpha = p.value.coerceIn(0f, 1f); translationY = (1f - p.value) * 120f; scaleX = 0.85f + 0.15f * p.value }
}

/** Card leans toward the finger. Does not consume, so click and scroll still work. */
@Composable fun Modifier.tilt(): Modifier {
  var at by remember { mutableStateOf(Offset.Zero) }
  val motion = LocalMotion.current
  val lean by animateOffsetAsState(at, spring(0.3f, 300f), label = "tilt")
  return graphicsLayer {
    rotationY = lean.x * 9f; rotationX = -lean.y * 9f
    val s = 1f - 0.04f * minOf(1f, lean.getDistance() * 2f); scaleX = s; scaleY = s
  }.pointerInput(motion) {
    if (motion) awaitEachGesture {
      val d = awaitFirstDown(requireUnconsumed = false).position
      at = Offset(d.x / size.width - 0.5f, d.y / size.height - 0.5f)
      waitForUpOrCancellation()
      at = Offset.Zero
    }
  }
}
