package com.escavadeira.controle.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.escavadeira.controle.*
import com.escavadeira.controle.proto.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SidePanel(vm: RobotViewModel, ui: Ui, p: Panel, go: (Panel) -> Unit, close: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Panel.entries.forEach { Chip(it.title, it == p) { go(it) } }
            Spacer(Modifier.weight(1f)); IconBtn(Icons.Filled.Close, "Fechar", size = 40.dp, onClick = close)
        }
        Spacer(Modifier.height(12.dp))
        when (p) { Panel.POSES -> Poses(vm, ui); Panel.SEQ -> Sequences(vm, ui); Panel.CFG -> Settings(vm, ui); Panel.LOG -> LogPanel(vm) }
    }
}

@Composable private fun H(t: String) = Text(t, fontFamily = Cond, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 6.dp))
@Composable private fun Hint(t: String) = Text(t, color = C.mute, fontSize = 13.sp)

@Composable
private fun Poses(vm: RobotViewModel, ui: Ui) {
    val q = remember { mutableStateListOf<Float>().apply { addAll(ui.tel.q) } }
    val live = ui.tel.armed && !ui.stale
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        H("Ângulo de cada junta"); Hint("Ajuste e toque em Ir. A anticolisão recusa poses impossíveis.")
        Arm.NAMES.forEachIndexed { i, n ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(n, Modifier.width(70.dp), fontFamily = Cond)
                Slider(q[i], { q[i] = it.roundToInt().toFloat() }, valueRange = Arm.MIN[i]..Arm.MAX[i], modifier = Modifier.weight(1f))
                Text("%.0f°".format(q[i]), style = Num, modifier = Modifier.width(52.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ vm.goTo(q.toList()) }, enabled = live, shape = RoundedCornerShape(10.dp)) { Text("Ir") }
            OutlinedButton({ ui.tel.q.forEachIndexed { i, v -> q[i] = v } }, shape = RoundedCornerShape(10.dp)) { Text("Copiar pose atual") }
        }
    }
}

@Composable
private fun Sequences(vm: RobotViewModel, ui: Ui) {
    var hold by remember { mutableFloatStateOf(300f) }; var loop by remember { mutableStateOf(false) }
    val t = ui.tel; val live = t.armed && !ui.stale
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        H("Gravar"); Hint("Mova o braço, marque cada ponto e salve em uma memória. A máquina repete os pontos na ordem.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("Nova") { vm.recStart() }; Chip("Marcar ponto", active = true, enabled = live) { vm.recPoint(hold.roundToInt()) }; Chip("Desfazer", enabled = t.recPoints > 0) { vm.recUndo() }
            Text("${t.recPoints}/${Proto.SEQ_MAX}", style = Num, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Espera no ponto", fontSize = 14.sp); Slider(hold, { hold = (it / 100).roundToInt() * 100f }, valueRange = 0f..3000f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp)); Text("%.1f s".format(hold / 1000), style = Num) }
        H("Memórias")
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Repetir sem parar", Modifier.weight(1f)); Switch(loop, { loop = it }) }
        ui.slots.forEachIndexed { i, n ->
            Surface(color = C.raised, shape = RoundedCornerShape(10.dp)) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f)) { Text("Memória ${i + 1}", fontWeight = FontWeight.Bold); Text(if (n == 0) "vazia" else if (n == 1) "1 ponto" else "$n pontos", color = C.mute, fontSize = 13.sp) }
                    IconBtn(Icons.Filled.PlayArrow, "Tocar memória ${i + 1}", enabled = live && n > 0) { vm.play(i, loop) }
                    IconBtn(Icons.Filled.Save, "Salvar na memória ${i + 1}", enabled = t.recPoints > 0) { vm.recSave(i) }
                    IconBtn(Icons.Filled.Delete, "Apagar memória ${i + 1}", enabled = n > 0) { vm.recErase(i) }
                }
            }
        }
        if (t.playing) Button({ vm.playStop() }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(C.red, Color.White)) { Text("Interromper sequência") }
    }
}

@Composable
private fun LogPanel(vm: RobotViewModel) {
    val log by vm.log.collectAsStateWithLifecycle(); var txt by remember { mutableStateOf("") }
    val f = remember { SimpleDateFormat("HH:mm:ss", Locale.ROOT) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) { items(log.asReversed()) { l -> Text("${f.format(Date(l.time))} ${if (l.out) ">" else "<"} ${l.text}", color = if (l.out) C.yellow else C.ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp) } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(txt, { txt = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Comando, ex.: H") })
            Button({ vm.raw(txt); txt = "" }, shape = RoundedCornerShape(10.dp)) { Text("Enviar") }
        }
    }
}
