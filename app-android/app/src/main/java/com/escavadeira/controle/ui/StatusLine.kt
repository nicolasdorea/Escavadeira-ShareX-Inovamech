package com.escavadeira.controle.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.escavadeira.controle.Ui
import com.escavadeira.controle.proto.RobotState

@Composable
fun StatusLine(ui: Ui) {
    val t = ui.tel
    val (txt, col) = when {
        ui.stale -> "Sem telemetria da máquina" to C.red
        t.state == RobotState.LOWBAT -> "Bateria descarregada: recarregue as células" to C.red
        t.state == RobotState.ESTOP -> "Parada de emergência acionada" to C.red
        t.blocked -> "Anticolisão segurou: perto de ${t.hit.label.ifEmpty { "obstáculo" }}" to C.red
        t.playing -> "Sequência em andamento${ui.step?.let { ", passo ${it.first} de ${it.second}" } ?: ""}" to C.blue
        t.recording -> "Gravando: ${t.recPoints} ${if (t.recPoints == 1) "ponto" else "pontos"}" to C.yellow
        !t.armed -> "Segure para armar e liberar os motores" to hint()
        t.moving -> "Em movimento" to C.green
        else -> "Pronta" to C.green
    }
    Text(txt, if (LocalOnScene.current) Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xB31C2127)).padding(horizontal = 10.dp, vertical = 3.dp) else Modifier, color = col, fontFamily = Cond, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1)
}
