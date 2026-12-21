package com.escavadeira.controle.ui

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.escavadeira.controle.RobotViewModel
import com.escavadeira.controle.Ui
import com.escavadeira.controle.link.LinkState
import com.escavadeira.controle.proto.Telemetry

@Composable
fun ConnectScreen(vm: RobotViewModel, ui: Ui) {
    val found by vm.scanner.found.collectAsStateWithLifecycle()
    val scanning by vm.scanner.scanning.collectAsStateWithLifecycle()
    val err by vm.scanner.error.collectAsStateWithLifecycle()
    var denied by remember { mutableStateOf(false) }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.scanner.start() }
    val go = { if (vm.scanner.adapter?.isEnabled == false) runCatching { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } else vm.scanner.start() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> denied = r.values.any { !it }; if (!denied) go() }
    val search = { if (vm.scanner.granted()) { go(); Unit } else ask.launch(vm.scanner.permissions()) }
    val connecting = ui.link as? LinkState.Connecting

    Row(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Escavadeira", fontFamily = Cond, fontWeight = FontWeight.Bold, fontSize = 40.sp, color = C.ink)
                Text("Ligue a chave da máquina e toque em Procurar.", color = C.mute, fontSize = 16.sp)
            }
            MachineView(Telemetry(q = listOf(0f, -20f, -35f, -20f)), false, Modifier.weight(1f).fillMaxWidth())
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { if (scanning) vm.scanner.stop() else search() }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f).height(52.dp), enabled = connecting == null) {
                    Icon(if (scanning) Icons.Filled.Stop else Icons.Filled.BluetoothSearching, null); Spacer(Modifier.width(8.dp)); Text(if (scanning) "Parar busca" else "Procurar", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { vm.demo() }, shape = RoundedCornerShape(10.dp), modifier = Modifier.height(52.dp)) { Text("Demonstração") }
            }
            if (connecting != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp); Text("Conectando a ${connecting.name}", Modifier.weight(1f)); TextButton(onClick = { vm.disconnect() }) { Text("Cancelar") }
            }
            (ui.link as? LinkState.Failed)?.let { Text(it.reason, color = C.red) }
            err?.let { Text(it, color = C.red) }
            if (denied) Text("Sem permissão de Bluetooth não dá para encontrar a escavadeira. Libere em Configurações, Apps, Escavadeira, Permissões.", color = C.red)
            if (connecting == null && vm.lastAddress != null && found.none { it.device.address == vm.lastAddress }) Surface(onClick = { if (vm.scanner.granted()) vm.reconnect() else ask.launch(vm.scanner.permissions()) }, color = C.panel, shape = RoundedCornerShape(10.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.History, null, tint = C.mute); Spacer(Modifier.width(12.dp)); Text("Reconectar a ${vm.lastName}", Modifier.weight(1f)); Icon(Icons.Filled.ChevronRight, null, tint = C.mute) }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                items(found, key = { it.device.address }) { f ->
                    Surface(onClick = { if (connecting == null) vm.connect(f) }, color = C.raised, shape = RoundedCornerShape(10.dp)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Bluetooth, null, tint = C.yellow); Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) { Text(f.name, fontWeight = FontWeight.Bold, fontSize = 17.sp); Text("${f.device.address}, sinal ${f.rssi} dBm", color = C.mute, fontSize = 13.sp) }
                            Text("Conectar", color = C.yellow, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (scanning && found.isEmpty()) item { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)); Text("Procurando escavadeiras por perto", color = C.mute) } }
            }
        }
    }
}
