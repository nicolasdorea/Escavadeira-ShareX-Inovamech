package com.escavadeira.controle.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import com.escavadeira.controle.proto.Arm
import com.escavadeira.controle.proto.P2
import com.escavadeira.controle.proto.Telemetry
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Vista lateral em escala (mm do CAD) com a pose vinda da telemetria. */
@Composable
fun MachineView(t: Telemetry, stale: Boolean, modifier: Modifier = Modifier) {
    val q = List(4) { i -> animateFloatAsState(t.q[i], tween(110), label = "q$i").value }
    Canvas(modifier) {
        val x0 = -95f; val x1 = 275f; val z0 = -62f; val z1 = 262f
        val s = min(size.width / (x1 - x0), size.height / (z1 - z0))
        val ox = (size.width - s * (x1 - x0)) / 2 - x0 * s; val oz = size.height - (size.height - s * (z1 - z0)) / 2 + z0 * s
        fun o(x: Float, z: Float) = Offset(ox + x * s, oz - z * s)
        fun poly(p: List<P2>) = Path().apply { p.forEachIndexed { i, v -> val k = o(v.x, v.z); if (i == 0) moveTo(k.x, k.y) else lineTo(k.x, k.y) }; close() }
        fun box(a: Float, b: Float, c: Float, d: Float, col: Color, r: Float = 4f) = drawRoundRect(col, o(a, d), Size((b - a) * s, (d - c) * s), CornerRadius(r * s))
        val a = if (stale) .45f else 1f; val ye = C.yellow.copy(alpha = a); val dk = Color(0xFF59636D).copy(alpha = a)
        drawRect(C.soil.copy(alpha = .35f), Offset(0f, oz), Size(size.width, size.height - oz)); drawLine(C.soil, Offset(0f, oz), Offset(size.width, oz), 3f)
        for (k in -1..5) drawLine(C.line.copy(alpha = .35f), o(k * 50f, 0f), o(k * 50f, z1), 1f)
        for (k in 1..5) drawLine(C.line.copy(alpha = .35f), o(x0, k * 50f), o(x1, k * 50f), 1f)
        box(-68f, 68f, 11f, 46f, dk); box(-33f, 33f, 46f, 60f, Color(0xFF8B959E).copy(alpha = a), 2f)
        val v = (t.left + t.right) / 200f
        for (w in listOf(-48f, 48f)) {
            val c = o(w, 27f); drawCircle(Color(0xFF101316), 27 * s, c); drawCircle(Color(0xFF3A424A), 21 * s, c); drawCircle(Color(0xFF101316), 5 * s, c)
            if (v != 0f) drawArc(C.green, -90f, 150f * v, false, c - Offset(24 * s, 24 * s), Size(48 * s, 48 * s), style = Stroke(4 * s, cap = StrokeCap.Round))
        }
        box(-66f, 46f, 60f, 64f, ye, 1f); box(-66f, -19f, 62f, 104f, ye); box(-66f, -19f, 104f, 107f, dk, 1f)
        box(-19f, 14f, 62f, 90f, ye, 2f); box(-19f, 14f, 90f, 92.5f, dk, 1f); box(15f, 45f, 62f, 105f, ye, 8f)
        val f = Arm.forward(q)
        fun part(p: List<P2>, org: P2, deg: Float, col: Color) { val h = poly(Arm.place(p, org, deg)); drawPath(h, col); drawPath(h, C.bg.copy(alpha = .75f), style = Stroke(2.2f * s)) }
        part(Arm.stick, f.t, f.rs, Color(0xFFE0A200).copy(alpha = a)); part(Arm.bucket, f.k, f.rk, dk); part(Arm.boom, Arm.A, f.rb, ye)
        for (p in listOf(Arm.A, f.t, f.k)) { drawCircle(C.bg, 5.5f * s, o(p.x, p.z)); drawCircle(C.mute, 2.6f * s, o(p.x, p.z)) }
        if (t.blocked) { val e = Arm.teeth(q); drawCircle(C.red.copy(alpha = .3f), 26 * s, o(e.x, e.z)); drawCircle(C.red, 26 * s, o(e.x, e.z), style = Stroke(3 * s)) }
    }
}

/** Mostrador de giro visto de cima. 0 = frente (para cima). */
@Composable
fun SlewDial(deg: Float, modifier: Modifier = Modifier) {
    val a = animateFloatAsState(deg, tween(110), label = "giro").value
    Canvas(modifier) {
        val r = size.minDimension / 2; val c = center
        drawCircle(C.panel, r); drawArc(C.line, 180f, 180f, false, c - Offset(r - 6, r - 6), Size(2 * r - 12, 2 * r - 12), style = Stroke(6f))
        drawRoundRect(Color(0xFF59636D), c - Offset(r * .26f, r * .42f), Size(r * .52f, r * .84f), CornerRadius(6f))
        val t = Math.toRadians(a.toDouble()); val d = Offset((-sin(t)).toFloat(), (-cos(t)).toFloat())
        drawLine(C.yellow, c - d * (r * .28f), c + d * (r * .82f), r * .20f, StrokeCap.Round); drawCircle(C.bg, r * .09f, c)
    }
}
