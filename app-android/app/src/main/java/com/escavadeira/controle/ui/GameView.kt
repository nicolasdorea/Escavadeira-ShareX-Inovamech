package com.escavadeira.controle.ui

import android.app.ActivityManager
import android.content.Context
import android.opengl.GLSurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.escavadeira.controle.game.Cam
import com.escavadeira.controle.game.GameRenderer
import com.escavadeira.controle.proto.Telemetry
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay

fun has3D(c: Context) = (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion >= 0x30000

@Composable
fun rememberGame(): GameRenderer { val c = LocalContext.current; return remember { GameRenderer(c.assets.open("escavadeira.e3d").use { it.readBytes() }) } }

/** Suavizacao de bordas 4x quando o aparelho oferece. */
private class Chooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, d: EGLDisplay): EGLConfig {
        for (s in intArrayOf(4, 2, 0)) {
            val a = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, if (s == 0) 16 else 24, EGL10.EGL_RENDERABLE_TYPE, 0x40, EGL10.EGL_SAMPLE_BUFFERS, if (s > 0) 1 else 0, EGL10.EGL_SAMPLES, s, EGL10.EGL_NONE)
            val o = arrayOfNulls<EGLConfig>(1); val n = IntArray(1); if (egl.eglChooseConfig(d, a, o, 1, n) && n[0] > 0) return o[0]!!
        }
        error("sem OpenGL ES 3")
    }
}

/** Canteiro 3D em tela cheia. A maquina segue a mesma telemetria do desenho 2D. */
@Composable
fun GameView(g: GameRenderer, t: Telemetry, modifier: Modifier = Modifier) {
    SideEffect { g.target = t.q.toFloatArray(); g.left = if (t.armed) t.left.toFloat() else 0f; g.right = if (t.armed) t.right.toFloat() else 0f }
    val life = LocalLifecycleOwner.current.lifecycle; var view by remember { mutableStateOf<GLSurfaceView?>(null) }
    DisposableEffect(life, view) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) view?.onPause() else if (e == Lifecycle.Event.ON_RESUME) view?.onResume() }
        life.addObserver(o); com.escavadeira.controle.link.DemoScene.blocked = g.world::hitsBin; onDispose { com.escavadeira.controle.link.DemoScene.blocked = null; life.removeObserver(o) }
    }
    Box(modifier) {
        AndroidView({ c -> GLSurfaceView(c).apply { setEGLContextClientVersion(3); setEGLConfigChooser(Chooser()); preserveEGLContextOnPause = true; setRenderer(g); view = this } }, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xB0101418), .17f to Color(0x00101418), .55f to Color(0x00101418), 1f to Color(0x8C101418)))
            .pointerInput(g) { detectTransformGestures { _, pan, zoom, _ -> g.orbit(pan.x, pan.y, zoom) } })
    }
}

@Composable
private fun Bar(label: String, pct: Int, color: Color) = Column(Modifier.width(96.dp)) {
    Row { Text(label, fontFamily = Cond, fontSize = 13.sp, modifier = Modifier.weight(1f)); Text("$pct%", style = Num, fontSize = 13.sp) }
    LinearProgressIndicator({ pct / 100f }, Modifier.fillMaxWidth().height(5.dp), color = color, trackColor = Color(0x55FFFFFF), drawStopIndicator = {})
}

@Composable
fun GameHud(g: GameRenderer, modifier: Modifier = Modifier) {
    val h by g.hud.collectAsStateWithLifecycle()
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xB31C2127)).padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Bar("Caçamba", h.load, C.yellow); Bar("Caixa azul", h.bin, C.blue)
        Text(if (h.trips == 1) "1 caixa cheia" else "${h.trips} caixas cheias", fontFamily = Cond, fontSize = 14.sp)
        IconBtn(Icons.Filled.Refresh, "Refazer terreno", size = 36.dp) { g.resetAsked = true }
    }
}

@Composable
fun GameButtons(g: GameRenderer, modifier: Modifier = Modifier) {
    var cam by remember { mutableStateOf(g.cam) }
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip("Câmera: ${cam.label}") { cam = Cam.entries[(cam.ordinal + 1) % Cam.entries.size]; g.cam = cam; g.center() }
    }
}

/** Sobre a cena 3D o texto secundario precisa ser claro. */
val LocalOnScene = compositionLocalOf { false }
@Composable fun hint() = if (LocalOnScene.current) Color(0xFFF4F6F8) else C.mute
