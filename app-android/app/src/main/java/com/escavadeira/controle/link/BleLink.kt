package com.escavadeira.controle.link

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import com.escavadeira.controle.proto.LineAssembler
import com.escavadeira.controle.proto.Proto
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** Cliente GATT do Nordic UART. Tudo roda numa unica thread, com uma escrita por vez. */
@SuppressLint("MissingPermission")
class BleLink(private val ctx: Context, private val device: BluetoothDevice, private val name: String) : Link {
    override val state = MutableStateFlow<LinkState>(LinkState.Connecting(name))
    override val lines = MutableSharedFlow<String>(extraBufferCapacity = 256, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val thread = HandlerThread("ble").apply { start() }
    private val h = Handler(thread.looper)
    private val asm = LineAssembler()
    private var gatt: BluetoothGatt? = null
    private var rx: BluetoothGattCharacteristic? = null
    private var mtu = 23
    private var retries = 0
    private var closed = false
    private val queue = ArrayDeque<String>()
    private val streams = LinkedHashMap<Char, String>()
    private val chunks = ArrayDeque<ByteArray>()
    private var reliable = false
    private var busy = false
    private val watchdog = Runnable { fail("A escavadeira parou de responder") }
    private val connectTimeout = Runnable { fail("Tempo esgotado ao conectar") }

    private fun open() {
        if (closed) return
        h.postDelayed(connectTimeout, 12_000)
        gatt = device.connectGatt(ctx, false, cb, BluetoothDevice.TRANSPORT_LE)
    }

    private fun fail(reason: String) {
        if (closed) return
        h.removeCallbacks(connectTimeout); release()
        // erro 133 e afins: a pilha do Android costuma aceitar na segunda tentativa
        if (state.value is LinkState.Connecting && retries < 2) { retries++; h.postDelayed({ open() }, 600L * retries) } else state.value = LinkState.Failed(reason)
    }

    private fun release() {
        h.removeCallbacks(watchdog); busy = false; chunks.clear(); queue.clear(); streams.clear(); rx = null; asm.clear(); mtu = 23
        gatt?.let { g -> runCatching { g.disconnect() }; runCatching { g.close() } }; gatt = null
    }

    private val cb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, st: Int) { h.post {
            if (g !== gatt) return@post
            if (st == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                if (!g.requestMtu(185)) g.discoverServices()
            } else if (st == BluetoothProfile.STATE_DISCONNECTED) fail(if (status == 0 || status == 19) "A escavadeira desconectou" else "Conexão perdida (código $status)")
        } }
        override fun onMtuChanged(g: BluetoothGatt, m: Int, status: Int) { h.post { if (g === gatt) { if (status == BluetoothGatt.GATT_SUCCESS) mtu = m; if (rx == null) g.discoverServices() } } }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { h.post {
            if (g !== gatt) return@post
            val s = g.getService(Proto.SERVICE); val tx = s?.getCharacteristic(Proto.TX); rx = s?.getCharacteristic(Proto.RX)
            val d = tx?.getDescriptor(Proto.CCCD)
            if (tx == null || rx == null || d == null) { retries = 9; return@post fail("Este aparelho não é uma escavadeira") }
            g.setCharacteristicNotification(tx, true)
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            else @Suppress("DEPRECATION") { d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(d) }
        } }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { h.post {
            if (g !== gatt) return@post
            if (status != BluetoothGatt.GATT_SUCCESS) return@post fail("Falha ao ativar a telemetria")
            h.removeCallbacks(connectTimeout); retries = 0; state.value = LinkState.Ready(name); pump()
        } }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { h.post {
            if (g !== gatt) return@post
            h.removeCallbacks(watchdog); busy = false; if (status != BluetoothGatt.GATT_SUCCESS) chunks.clear(); pump()
        } }
        @Deprecated("API < 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) { @Suppress("DEPRECATION") val k = c.value?.copyOf() ?: return; h.post { input(g, k) } }
        }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) { h.post { input(g, value) } }
    }

    private fun input(g: BluetoothGatt, v: ByteArray) { if (g === gatt) asm.feed(v) { lines.tryEmit(it) } }

    private fun pump() {
        val g = gatt ?: return; val c = rx ?: return
        if (busy || state.value !is LinkState.Ready) return
        if (chunks.isEmpty()) {
            val line = queue.removeFirstOrNull(); reliable = line != null
            val out = line ?: streams.keys.firstOrNull()?.let { streams.remove(it) } ?: return
            (out + "\n").toByteArray(Charsets.US_ASCII).toList().chunked(maxOf(20, mtu - 3)).forEach { chunks.addLast(it.toByteArray()) }
        }
        val data = chunks.removeFirst()
        val type = if (reliable) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        val ok = if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, data, type) == BluetoothStatusCodes.SUCCESS
        else @Suppress("DEPRECATION") { c.writeType = type; c.value = data; g.writeCharacteristic(c) }
        if (ok) { busy = true; h.postDelayed(watchdog, 3000) } else { chunks.addFirst(data); h.postDelayed({ pump() }, 15) }
    }

    override fun send(line: String) { h.post { if (queue.size < 64) queue.addLast(line); pump() } }
    override fun stream(channel: Char, line: String) { h.post { streams[channel] = line; pump() } }
    override fun urgent(line: String) { h.post { streams.clear(); queue.addFirst(line); pump() } }
    override fun close() { h.post { if (!closed) { closed = true; release(); state.value = LinkState.Idle; thread.quitSafely() } } }

    // por ultimo: a thread do BLE so pode comecar com todos os campos prontos
    init { h.post { open() } }
}
