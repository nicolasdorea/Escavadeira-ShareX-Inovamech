package com.escavadeira.controle.link

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.*
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import com.escavadeira.controle.proto.Proto
import kotlinx.coroutines.flow.MutableStateFlow

data class Found(val device: BluetoothDevice, val name: String, val rssi: Int, val seen: Long)

@SuppressLint("MissingPermission")
class Scanner(private val ctx: Context) {
    val found = MutableStateFlow<List<Found>>(emptyList())
    val scanning = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val adapter get() = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun permissions() = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    fun granted() = permissions().all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private val cb = object : ScanCallback() {
        override fun onScanResult(type: Int, r: ScanResult) {
            val f = Found(r.device, r.scanRecord?.deviceName ?: r.device.name ?: "Escavadeira", r.rssi, System.currentTimeMillis())
            found.value = (found.value.filter { it.device.address != f.device.address && f.seen - it.seen < 15_000 } + f).sortedBy { it.device.address }
        }
        override fun onScanFailed(code: Int) { scanning.value = false; error.value = "A busca falhou (código $code). Desligue e ligue o Bluetooth." }
    }

    fun start() {
        if (scanning.value || !granted()) return
        val a = adapter ?: run { error.value = "Este aparelho não tem Bluetooth"; return }
        if (!a.isEnabled) { error.value = "Ligue o Bluetooth para procurar a escavadeira"; return }
        error.value = null; found.value = emptyList()
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(Proto.SERVICE)).build()
        val set = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        runCatching { a.bluetoothLeScanner.startScan(listOf(filter), set, cb); scanning.value = true }.onFailure { error.value = it.message }
    }
    fun stop() { if (scanning.value) { scanning.value = false; runCatching { adapter?.bluetoothLeScanner?.stopScan(cb) } } }
}
