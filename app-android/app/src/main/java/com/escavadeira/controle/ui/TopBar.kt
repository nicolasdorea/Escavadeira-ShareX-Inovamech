package com.escavadeira.controle.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.escavadeira.controle.*
import com.escavadeira.controle.link.LinkState
import com.escavadeira.controle.proto.RobotState

@Composable
fun TopBar(vm: RobotViewModel, ui: Ui, is3d: Boolean?, set3d: (Boolean) -> Unit, open: (Panel) -> Unit) {
    val t = ui.tel
    Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(if (ui.stale) C.red else if (t.armed) C.green else C.yellow))
        Column(Modifier.widthIn(max = 150.dp)) {
            Text((if (ui.demo) "Demonstração" else ui.robotName).ifEmpty { (ui.link as? LinkState.Ready)?.name ?: "" }, fontFamily = Cond, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
            Text(if (ui.stale) "Sem telemetria" else t.state.label, color = if (ui.stale || t.state == RobotState.ESTOP || t.state == RobotState.LOWBAT) C.red else hint(), fontSize = 12.sp, maxLines = 1)
        }
        if (ui.demo) Text("DEMO", color = C.onYellow, fontFamily = Cond, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(C.yellow).padding(horizontal = 8.dp, vertical = 3.dp))
        Spacer(Modifier.weight(1f))
        Row(Modifier.clip(RoundedCornerShape(10.dp)).background(C.panel).padding(3.dp)) { Chip("Cavar", ui.mode == Mode.DIG) { vm.setMode(Mode.DIG) }; Chip("Dirigir", ui.mode == Mode.DRIVE) { vm.setMode(Mode.DRIVE) } }
        if (is3d != null) Row(Modifier.clip(RoundedCornerShape(10.dp)).background(C.panel).padding(3.dp)) { Chip("2D", !is3d) { set3d(false) }; Chip("3D", is3d) { set3d(true) } }
        Spacer(Modifier.weight(1f))
        if (ui.gamepad) Icon(Icons.Filled.SportsEsports, "Controle físico ligado", tint = C.blue)
        Column(horizontalAlignment = Alignment.End) { Text(ui.latency?.let { "$it ms" } ?: "-- ms", style = Num, fontSize = 14.sp, color = if ((ui.latency ?: 0) > 150) C.red else C.ink); Text("atraso", color = hint(), fontSize = 11.sp) }
        val pct = t.batteryPct
        Column(horizontalAlignment = Alignment.End) {
            Text(if (pct == null) "USB" else "$pct%", style = Num, fontSize = 14.sp, color = if (t.lowBattery) C.red else C.ink)
            Text(if (pct == null) "sem bateria" else "%.1f V".format(t.batteryMv / 1000f), color = hint(), fontSize = 11.sp)
        }
        IconBtn(Icons.Filled.Adjust, "Poses") { open(Panel.POSES) }
        IconBtn(Icons.Filled.FiberManualRecord, "Sequências", t.recording) { open(Panel.SEQ) }
        IconBtn(Icons.Filled.Settings, "Ajustes") { open(Panel.CFG) }
    }
}
