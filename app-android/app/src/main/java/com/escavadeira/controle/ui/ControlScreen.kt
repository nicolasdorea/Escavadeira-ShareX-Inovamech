package com.escavadeira.controle.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.escavadeira.controle.*
import com.escavadeira.controle.proto.Arm
import com.escavadeira.controle.proto.RobotState
import kotlin.math.roundToInt

enum class Panel(val title: String) { POSES("Poses"), SEQ("Sequências"), CFG("Ajustes"), LOG("Registro") }

private fun labels(mode: Mode, p: Pattern): Pair<AxisLabels, AxisLabels> = when {
    mode == Mode.DRIVE -> AxisLabels("frente", "ré", "vira\nesq.", "vira\ndir.") to AxisLabels("desce lança", "sobe lança", "gira\nesq.", "gira\ndir.")
    p == Pattern.ISO -> AxisLabels("estende braço", "recolhe braço", "gira\nesq.", "gira\ndir.") to AxisLabels("desce lança", "sobe lança", "fecha\ncaçamba", "abre\ncaçamba")
    else -> AxisLabels("desce lança", "sobe lança", "gira\nesq.", "gira\ndir.") to AxisLabels("estende braço", "recolhe braço", "fecha\ncaçamba", "abre\ncaçamba")
}

@Composable
fun ControlScreen(vm: RobotViewModel, ui: Ui) {
    var panel by remember { mutableStateOf<Panel?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var want3d by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val can3d = remember { has3D(ctx) } && ui.demo; val is3d = can3d && want3d; var made by remember { mutableStateOf(false) }; if (is3d && !made) made = true
    val kept = if (made) rememberGame() else null; val game = if (is3d) kept else null
    val t = ui.tel; val (ll, rl) = labels(ui.mode, ui.pattern); val live = t.armed && !ui.stale
    Box(Modifier.fillMaxSize()) {
    if (game != null) GameView(game, t, Modifier.fillMaxSize())
    CompositionLocalProvider(LocalOnScene provides (game != null)) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val maxPanel = maxWidth - 186.dp
        val joy = minOf(maxHeight * .48f, maxWidth * .185f)
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
            TopBar(vm, ui, if (can3d) is3d else null, { want3d = it }) { panel = if (panel == it) null else it }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.align(Alignment.Center).fillMaxWidth(.44f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (game != null) GameHud(game, Modifier.align(Alignment.TopCenter).padding(top = 6.dp)) else {
                        MachineView(t, ui.stale, Modifier.fillMaxSize())
                        SlewDial(t.q[0], Modifier.align(Alignment.TopStart).padding(6.dp).size(58.dp))
                        Readout(ui, Modifier.align(Alignment.TopEnd).padding(6.dp)) }
                    }
                    StatusLine(ui)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { if (t.recording) Chip("Marcar ponto", active = true, enabled = live) { vm.recPoint(300) }; Arm.PRESETS.forEachIndexed { i, n -> Chip(n, enabled = live) { vm.preset(i) } } }
                }
                Box(Modifier.align(Alignment.BottomStart)) { Joystick(if (ui.mode == Mode.DRIVE) "Rodas" else "Manche esquerdo", ll, joy, ui.sticks.lx, ui.sticks.ly, live, ui.haptics, vm::touchLeft) }
                Box(Modifier.align(Alignment.BottomEnd)) { Joystick(if (ui.mode == Mode.DRIVE) "Torre" else "Manche direito", rl, joy, ui.sticks.rx, ui.sticks.ry, live, ui.haptics, vm::touchRight) }
                Column(Modifier.align(Alignment.TopStart).padding(top = 6.dp).width(188.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (t.armed) HoldButton("Segure para desarmar", C.mute, C.bg, Modifier.fillMaxWidth().height(44.dp)) { vm.disarm() }
                    else HoldButton(if (t.state == RobotState.ESTOP) "Segure para rearmar" else "Segure para armar", C.green, Color(0xFF06210F), Modifier.fillMaxWidth().height(44.dp)) { vm.arm() }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Speed, "Velocidade", Modifier.size(18.dp), tint = hint())
                        Slider(ui.speed.toFloat(), { val v = (it / 10).roundToInt() * 10; if (v != ui.speed) vm.setSpeed(v) }, valueRange = 10f..100f, steps = 8, modifier = Modifier.weight(1f).height(34.dp).padding(horizontal = 4.dp))
                        Text("${ui.speed}%", style = Num, fontSize = 14.sp, modifier = Modifier.width(40.dp))
                    }
                }
                if (game != null) GameButtons(game, Modifier.align(Alignment.TopEnd).padding(top = 76.dp))
                StopButton(Modifier.align(Alignment.TopEnd).padding(top = 6.dp).width(150.dp).height(64.dp)) { vm.stop() }
            }
        }
        panel?.let { p ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .35f)).tapOutside { panel = null })
            Surface(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(minOf(500.dp, maxPanel)).tapOutside { }, color = C.panel, shape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)) { SidePanel(vm, ui, p, { panel = it }) { panel = null } }
            StopButton(Modifier.align(Alignment.TopEnd).padding(top = 60.dp, end = 12.dp).width(150.dp).height(64.dp)) { vm.stop() }
        }
    }
    }
    }
}

@Composable
private fun Readout(ui: Ui, modifier: Modifier) {
    val e = Arm.teeth(ui.tel.q)
    Column(modifier, horizontalAlignment = Alignment.End) {
        Arm.NAMES.forEachIndexed { i, n -> Row(verticalAlignment = Alignment.CenterVertically) { Text(n, color = C.mute, fontSize = 12.sp, lineHeight = 15.sp, fontFamily = Cond); Spacer(Modifier.width(6.dp)); Text("%.0f°".format(ui.tel.q[i]), style = Num, fontSize = 13.sp, lineHeight = 15.sp, modifier = Modifier.width(38.dp), textAlign = TextAlign.End) } }
        Text("alcance %.0f mm, altura %.0f mm".format(e.x, e.z), color = C.mute, fontSize = 11.sp, fontFamily = Cond)
    }
}
