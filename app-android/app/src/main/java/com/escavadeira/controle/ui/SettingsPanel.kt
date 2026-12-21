package com.escavadeira.controle.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.escavadeira.controle.*
import kotlin.math.roundToInt

private val SERVOS = listOf("Giro", "Lança", "Braço", "Caçamba", "Roda frente esq.", "Roda frente dir.", "Roda trás esq.", "Roda trás dir.")

@Composable private fun H(t: String) = Text(t, fontFamily = Cond, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 10.dp))
@Composable private fun Hint(t: String) = Text(t, color = C.mute, fontSize = 13.sp)
@Composable private fun Toggle(t: String, v: Boolean, f: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(t, Modifier.weight(1f)); Switch(v, f) }

/** Slider que so envia ao soltar, para nao inundar o Bluetooth. */
@Composable
private fun NumSlider(title: String, value: Int, range: IntRange, step: Int, unit: String, send: (Int) -> Unit) {
    var v by remember(value) { mutableIntStateOf(value) }
    Column {
        Row { Text(title, Modifier.weight(1f), fontSize = 14.sp); Text("$v$unit", style = Num, fontSize = 14.sp) }
        Slider(v.toFloat(), { v = ((it / step).roundToInt() * step).coerceIn(range) }, valueRange = range.first.toFloat()..range.last.toFloat(), onValueChangeFinished = { send(v) }, modifier = Modifier.height(34.dp))
    }
}

@Composable
private fun ServoRow(n: String, i: Int, tr: Int, d: Int, vm: RobotViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(n, Modifier.weight(1f), fontSize = 14.sp)
        IconBtn(Icons.Filled.Remove, "Diminuir $n", size = 38.dp) { vm.setConfig("trim$i", "${(tr - 5).coerceAtLeast(-400)}") }
        Text("$tr", style = Num, modifier = Modifier.width(44.dp), textAlign = TextAlign.Center)
        IconBtn(Icons.Filled.Add, "Aumentar $n", size = 38.dp) { vm.setConfig("trim$i", "${(tr + 5).coerceAtMost(400)}") }
        Chip(if (d == 1) "normal" else "invertido", d == -1) { vm.setConfig("dir$i", "${-d}") }
    }
}

@Composable
fun Settings(vm: RobotViewModel, ui: Ui) {
    Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        H("Controle")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pattern.entries.forEach { p -> Chip("Padrão ${p.label}", ui.pattern == p) { vm.setPattern(p) } } }
        Hint(ui.pattern.desc)
        NumSlider("Suavidade perto do centro", (ui.expo * 100).roundToInt(), 0..90, 5, "%") { vm.setExpo(it / 100f) }
        Toggle("Vibrar ao mover o manche", ui.haptics) { vm.setHaptics(it) }
        Toggle("Reconectar sozinho", ui.autoReconnect) { vm.setAutoReconnect(it) }
        H("Máquina")
        if (ui.configReady) MachineSettings(vm, ui)
        else Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Lendo ajustes da escavadeira", Modifier.weight(1f)); TextButton({ vm.reloadConfig() }) { Text("Ler de novo") } }
        Hint("App ${BuildConfig.VERSION_NAME}, firmware ${ui.fw.ifEmpty { "--" }}")
    }
        // rodape fixo: se aparecesse dentro da lista, empurraria os botoes sob o dedo
        if (ui.tel.dirty) Surface(Modifier.padding(top = 8.dp), color = C.yellow, contentColor = C.onYellow, shape = RoundedCornerShape(10.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) { Text("Há ajustes não gravados", Modifier.weight(1f), fontWeight = FontWeight.Bold); TextButton({ vm.saveConfig() }) { Text("Gravar", color = C.onYellow, fontWeight = FontWeight.Bold) } }
        }
    }
}

@Composable
private fun MachineSettings(vm: RobotViewModel, ui: Ui) {
    var factory by remember { mutableStateOf(false) }
    var name by remember(ui.config["nome"]) { mutableStateOf(ui.config["nome"] ?: "") }
    fun cfg(k: String, d: Int) = ui.config[k]?.toIntOrNull() ?: d
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(name, { s -> name = s.filter { it.code in 32..126 && it != ',' }.take(16) }, Modifier.weight(1f), singleLine = true, label = { Text("Nome no Bluetooth") })
        Button({ vm.setConfig("nome", name.trim()) }, enabled = name.isNotBlank() && name.trim() != ui.config["nome"], shape = RoundedCornerShape(10.dp)) { Text("Mudar") }
    }
    Hint("O nome novo aparece depois de gravar e religar a máquina.")
    NumSlider("Velocidade máxima das rodas", cfg("vrodas", 100), 10..100, 5, "%") { vm.setConfig("vrodas", "$it") }
    NumSlider("Velocidade máxima do braço", cfg("vbraco", 100), 10..100, 5, "%") { vm.setConfig("vbraco", "$it") }
    Toggle("Anticolisão", cfg("guarda", 1) == 1) { vm.setConfig("guarda", if (it) "1" else "0") }
    if (cfg("guarda", 1) == 0) Text("Sem anticolisão a caçamba pode bater no chassi e forçar os servos.", color = C.red, fontSize = 13.sp)
    H("Calibração dos servos")
    Hint("Juntas: ajuste até a máquina ficar igual ao desenho. Rodas: ajuste até parar por completo com o manche solto.")
    SERVOS.forEachIndexed { i, n -> ServoRow(n, i, cfg("trim$i", 0), cfg("dir$i", 1), vm) }
    NumSlider("Pulso por grau (x100)", cfg("usgrau", 1056), 800..1200, 4, " µs") { vm.setConfig("usgrau", "$it") }
    NumSlider("Zona morta das rodas", cfg("morta", 30), 0..200, 5, " µs") { vm.setConfig("morta", "$it") }
    H("Bateria")
    NumSlider("Avisar abaixo de", cfg("avisomv", 6600), 6000..8400, 50, " mV") { vm.setConfig("avisomv", "$it") }
    NumSlider("Desligar motores abaixo de", cfg("cortemv", 6200), 5500..8000, 50, " mV") { vm.setConfig("cortemv", "$it") }
    NumSlider("Correção da leitura", cfg("adccal", 1000), 800..1200, 5, "") { vm.setConfig("adccal", "$it") }
    Hint("Meça a bateria com multímetro e ajuste até bater com %.2f V na tela.".format(ui.tel.batteryMv / 1000f))
    Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ vm.saveConfig() }, shape = RoundedCornerShape(10.dp)) { Text("Gravar na máquina") }
        OutlinedButton({ factory = true }, shape = RoundedCornerShape(10.dp)) { Text("Restaurar fábrica") }
    }
    if (factory) AlertDialog({ factory = false }, title = { Text("Restaurar ajustes de fábrica?") }, text = { Text("A calibração dos servos será perdida. As sequências ficam.") },
        confirmButton = { TextButton({ factory = false; vm.factory() }) { Text("Restaurar") } }, dismissButton = { TextButton({ factory = false }) { Text("Cancelar") } })
}
