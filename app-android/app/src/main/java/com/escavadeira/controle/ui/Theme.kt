package com.escavadeira.controle.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

object C {
    val bg = Color(0xFF1B1F24); val panel = Color(0xFF252B32); val raised = Color(0xFF323A43); val line = Color(0xFF434D58)
    val ink = Color(0xFFEEF2F5); val mute = Color(0xFF9FACB8); val yellow = Color(0xFFF5B301); val onYellow = Color(0xFF221A00)
    val red = Color(0xFFE5484D); val green = Color(0xFF46C07A); val blue = Color(0xFF5BB0F5); val soil = Color(0xFF5A4632)
}
val Cond = FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed"), weight = FontWeight.Normal), Font(DeviceFontFamilyName("sans-serif-condensed"), weight = FontWeight.Bold), Font(DeviceFontFamilyName("sans-serif-condensed-medium"), weight = FontWeight.Medium))
val Num = TextStyle(fontFamily = Cond, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")

@Composable fun AppTheme(content: @Composable () -> Unit) {
    val s = darkColorScheme(primary = C.yellow, onPrimary = C.onYellow, background = C.bg, surface = C.panel, onSurface = C.ink, onBackground = C.ink, surfaceVariant = C.raised, onSurfaceVariant = C.mute, outline = C.line, error = C.red, secondaryContainer = C.raised, onSecondaryContainer = C.ink)
    MaterialTheme(colorScheme = s) { Surface(color = C.bg, contentColor = C.ink, content = content) }
}

@Composable fun IconBtn(icon: ImageVector, label: String, active: Boolean = false, enabled: Boolean = true, size: Dp = 44.dp, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(10.dp), color = if (active) C.yellow else C.raised, contentColor = if (active) C.onYellow else C.ink, modifier = Modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(22.dp)) }
    }
}

@Composable fun Chip(text: String, active: Boolean = false, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(8.dp), color = if (active) C.yellow else C.raised, contentColor = if (active) C.onYellow else if (enabled) C.ink else C.mute, modifier = modifier.heightIn(min = 40.dp)) {
        Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { Text(text, fontFamily = Cond, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 1) }
    }
}

/** Dispara ao encostar o dedo, sem esperar soltar. */
@Composable fun StopButton(modifier: Modifier = Modifier, onStop: () -> Unit) {
    val cb by rememberUpdatedState(onStop)
    Surface(shape = RoundedCornerShape(12.dp), color = C.red, contentColor = Color.White, border = BorderStroke(2.dp, Color(0xFFFFB3B5)),
        modifier = modifier.semantics { role = Role.Button; contentDescription = "Parada de emergência" }.pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); cb(); waitForUpOrCancellation() } }) {
        Box(contentAlignment = Alignment.Center) { Text("PARAR", fontFamily = Cond, fontWeight = FontWeight.Bold, fontSize = 22.sp) }
    }
}

/** Precisa segurar: evita armar sem querer. */
@Composable fun HoldButton(text: String, color: Color, onColor: Color, modifier: Modifier = Modifier, holdMs: Int = 700, onDone: () -> Unit) {
    var p by remember { mutableFloatStateOf(0f) }; var down by remember { mutableStateOf(false) }; val cb by rememberUpdatedState(onDone)
    LaunchedEffect(down) { p = 0f; if (down) { val n = holdMs / 20; repeat(n) { delay(20); p = (it + 1f) / n }; cb(); down = false } }
    Surface(shape = RoundedCornerShape(12.dp), color = C.raised, contentColor = C.ink, border = BorderStroke(2.dp, color),
        modifier = modifier.semantics { role = Role.Button; contentDescription = text }.pointerInput(Unit) { awaitEachGesture { awaitFirstDown(); down = true; waitForUpOrCancellation(); down = false } }) {
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(p).background(color))
            Text(text, fontFamily = Cond, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (p > .5f) onColor else C.ink)
        }
    }
}
