package com.escavadeira.controle.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.escavadeira.controle.Mixer
import kotlin.math.hypot

data class AxisLabels(val up: String, val down: String, val left: String, val right: String)

@Composable private fun AxisText(t: String, m: Modifier = Modifier) = Text(t, color = hint(), fontFamily = Cond, fontSize = 12.sp, lineHeight = 13.sp, softWrap = true, textAlign = TextAlign.Center, modifier = m)

/** Manche: x direita +, y para cima +. Volta ao centro ao soltar. */
@Composable
fun Joystick(title: String, labels: AxisLabels, size: Dp, x: Float, y: Float, enabled: Boolean, haptics: Boolean, onMove: (Float, Float) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val cb by rememberUpdatedState(onMove)
    val hp by rememberUpdatedState(haptics)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AxisText(labels.up)
        Row(verticalAlignment = Alignment.CenterVertically) {
            AxisText(labels.left, Modifier.width(54.dp))
            Box(Modifier.size(size).semantics { contentDescription = title }.pointerInput(Unit) {
                awaitEachGesture {
                    val first = awaitFirstDown(); first.consume()
                    val r = this.size.width / 2f; var out = false
                    fun put(p: Offset) {
                        var dx = (p.x - r) / (r * .72f); var dy = -(p.y - r) / (r * .72f)
                        val l = hypot(dx, dy); if (l > 1f) { dx /= l; dy /= l }
                        val o = hypot(dx, dy) > Mixer.DEADZONE
                        if (o != out) { out = o; if (hp) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        cb(dx, dy)
                    }
                    put(first.position)
                    try {
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                            if (!ch.pressed) break
                            ch.consume(); put(ch.position)
                        }
                    } finally { cb(0f, 0f) }
                }
            }) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = this.size.minDimension / 2; val c = center; val on = if (enabled) C.yellow else C.line
                    drawCircle(Brush.radialGradient(listOf(C.raised, C.panel), c, r), r)
                    drawCircle(C.line, r - 2, style = Stroke(3f))
                    for (d in listOf(Offset(1f, 0f), Offset(-1f, 0f), Offset(0f, 1f), Offset(0f, -1f))) drawLine(C.line, c + d * (r * .80f), c + d * (r * .93f), 4f)
                    val k = c + Offset(x, -y) * (r * .72f)
                    drawLine(on.copy(alpha = .55f), c, k, r * .16f, StrokeCap.Round)
                    drawCircle(Color.Black.copy(alpha = .35f), r * .34f, k + Offset(0f, 6f)); drawCircle(on, r * .33f, k)
                    val ring = if (enabled) C.onYellow else C.bg
                    drawCircle(ring.copy(alpha = .28f), r * .33f, k, style = Stroke(5f)); drawCircle(ring.copy(alpha = .18f), r * .14f, k)
                }
            }
            AxisText(labels.right, Modifier.width(54.dp))
        }
        AxisText(labels.down)
        Text(title, color = C.ink, fontFamily = Cond, fontWeight = FontWeight.Medium, fontSize = 13.sp)
    }
}
