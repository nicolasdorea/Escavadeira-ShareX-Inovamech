package com.escavadeira.controle

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.escavadeira.controle.link.*
import com.escavadeira.controle.proto.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.roundToInt

data class LogLine(val time: Long, val out: Boolean, val text: String)
data class Notice(val id: Long, val text: String, val bad: Boolean)

data class Ui(
    val link: LinkState = LinkState.Idle, val tel: Telemetry = Telemetry(), val telAge: Long = -1, val fw: String = "", val robotName: String = "",
    val latency: Int? = null, val config: Map<String, String> = emptyMap(), val configReady: Boolean = false, val slots: List<Int> = List(Proto.SEQ_SLOTS) { 0 },
    val step: Pair<Int, Int>? = null, val mode: Mode = Mode.DIG, val pattern: Pattern = Pattern.ISO, val speed: Int = 70, val expo: Float = .4f,
    val haptics: Boolean = true, val autoReconnect: Boolean = true, val sticks: Sticks = Sticks(), val gamepad: Boolean = false,
) {
    val ready get() = link is LinkState.Ready
    val demo get() = (link as? LinkState.Ready)?.demo == true
    val stale get() = telAge !in 0..1500
}

class RobotViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    val scanner = Scanner(app)
    private val _ui = MutableStateFlow(Ui(pattern = prefs.pattern, speed = prefs.speed, expo = prefs.expo, haptics = prefs.haptics, autoReconnect = prefs.autoReconnect))
    val ui: StateFlow<Ui> = _ui.asStateFlow()
    val log = MutableStateFlow<List<LogLine>>(emptyList())
    val notices = MutableSharedFlow<Notice>(extraBufferCapacity = 16)
    val lastName get() = prefs.lastName
    val lastAddress get() = prefs.lastAddress

    private var link: Link? = null
    private var jobs: Job? = null
    private var touch = Sticks()
    private var pad = Sticks()
    private var lastTel = 0L
    private var seq = 0L
    private val pings = HashMap<Int, Long>()
    private var userClosed = false
    private var foreground = true

    private inline fun up(f: (Ui) -> Ui) = _ui.update(f)
    private fun notice(t: String, bad: Boolean) { notices.tryEmit(Notice(seq++, t, bad)) }
    private fun logAdd(out: Boolean, t: String) { log.update { (it + LogLine(System.currentTimeMillis(), out, t)).takeLast(300) } }

    fun connect(f: Found) { scanner.stop(); prefs.lastAddress = f.device.address; prefs.lastName = f.name; attach(BleLink(getApplication(), f.device, f.name)) }
    fun reconnect() {
        val a = prefs.lastAddress ?: return; scanner.stop()
        val d = runCatching { scanner.adapter?.getRemoteDevice(a) }.getOrNull() ?: return
        attach(BleLink(getApplication(), d, prefs.lastName))
    }
    fun demo() { scanner.stop(); attach(DemoLink(viewModelScope)) }

    private fun attach(l: Link) {
        jobs?.cancel(); link?.close(); link = l; userClosed = false; lastTel = 0; pings.clear(); log.value = emptyList()
        up { it.copy(tel = Telemetry(), telAge = -1, config = emptyMap(), configReady = false, latency = null, fw = "", robotName = "", step = null, slots = List(Proto.SEQ_SLOTS) { 0 }) }
        jobs = viewModelScope.launch {
            launch { l.lines.collect { onLine(it) } }
            launch { loop(l) }
            launch {
                var was = false
                l.state.collect { s ->
                    up { it.copy(link = s) }
                    if (s is LinkState.Ready) { was = true; send(Proto.HELLO); send(Proto.speed(_ui.value.speed)); send(Proto.CONFIG) }
                    if (s is LinkState.Failed) {
                        notice(s.reason, true)
                        if (was && prefs.autoReconnect && !userClosed && l is BleLink) { delay(1500); if (!userClosed && link === l) reconnect() }
                    }
                }
            }
        }
    }

    fun disconnect() {
        userClosed = true
        viewModelScope.launch { link?.urgent(Proto.DISARM); delay(150); jobs?.cancel(); link?.close(); link = null; up { it.copy(link = LinkState.Idle) } }
    }

    /** 20 Hz: manda direcionais enquanto ativos; um sinal de vida a cada 200 ms mantem o enlace. */
    private suspend fun loop(l: Link) {
        var last = Demand(); var zeros = 0; var beat = 0L; var n = 0
        while (currentCoroutineContext().isActive) {
            delay(50)
            val now = SystemClock.elapsedRealtime()
            up { it.copy(telAge = if (lastTel == 0L) -1 else now - lastTel) }
            if (l.state.value !is LinkState.Ready || !foreground) continue
            val u = _ui.value
            val d = Mixer.mix(u.sticks, u.mode, u.pattern, u.expo)
            zeros = if (d.driveZero && d.jogZero) zeros + 1 else 0
            if (u.tel.armed && zeros < 5) {
                if (!d.driveZero || !last.driveZero || zeros > 0) l.stream('D', d.driveLine())
                if (!d.jogZero || !last.jogZero || zeros > 0) l.stream('J', d.jogLine())
            }
            last = d
            if (now - beat >= 200) { beat = now; n = (n + 1) % 10000; pings[n] = now; if (pings.size > 20) pings.keys.removeAll { k -> now - (pings[k] ?: 0) > 3000 }; l.stream('P', Proto.ping(n)) }
        }
    }

    private fun send(s: String) { if (s[0] !in "PDJ") logAdd(true, s); link?.send(s) }

    private fun onLine(line: String) {
        val m = Parser.parse(line)
        if (m !is Msg.Tel && m !is Msg.Pong) logAdd(false, line)
        when (m) {
            is Msg.Tel -> {
                lastTel = SystemClock.elapsedRealtime(); val old = _ui.value.tel
                up { it.copy(tel = m.t, telAge = 0, step = if (m.t.playing) it.step else null) }
                if (m.t.lowBattery && !old.lowBattery) notice("Bateria fraca: recolha a máquina", true)
            }
            is Msg.Info -> up { it.copy(fw = m.fw, robotName = m.name) }
            Msg.Boot -> { notice("A escavadeira reiniciou", true); send(Proto.HELLO); send(Proto.speed(_ui.value.speed)) }
            is Msg.Pong -> pings.remove(m.id)?.let { t -> val ms = (SystemClock.elapsedRealtime() - t).toInt(); up { it.copy(latency = it.latency?.let { o -> (o * 3 + ms) / 4 } ?: ms) } }
            is Msg.Err -> notice(m.text, true)
            is Msg.Config -> if (m.key == "fim") up { it.copy(configReady = true) } else up { it.copy(config = it.config + (m.key to m.value), robotName = if (m.key == "nome") m.value else it.robotName) }
            is Msg.Slot -> if (m.slot in 0 until Proto.SEQ_SLOTS) up { it.copy(slots = it.slots.toMutableList().apply { set(m.slot, m.points) }) }
            is Msg.Step -> up { it.copy(step = m.i to m.n) }
            is Msg.SeqEnd -> { up { it.copy(step = null) }; notice("Sequência ${m.slot + 1} concluída", false) }
            is Msg.Ack -> if (m.cmd == 'W') notice("Ajustes gravados na escavadeira", false) else if (m.cmd == 'X') { notice("Ajustes de fábrica restaurados", false); send(Proto.CONFIG) }
            is Msg.Unknown -> {}
        }
    }

    fun stop() { touch = Sticks(); pad = Sticks(); up { it.copy(sticks = Sticks()) }; logAdd(true, Proto.STOP); link?.urgent(Proto.STOP) }
    fun arm() = send(Proto.ARM)
    fun disarm() = send(Proto.DISARM)
    fun setMode(m: Mode) { touch = Sticks(); merge(); up { it.copy(mode = m) } }
    fun setPattern(p: Pattern) { prefs.pattern = p; up { it.copy(pattern = p) } }
    fun setExpo(v: Float) { prefs.expo = v; up { it.copy(expo = v) } }
    fun setHaptics(v: Boolean) { prefs.haptics = v; up { it.copy(haptics = v) } }
    fun setAutoReconnect(v: Boolean) { prefs.autoReconnect = v; up { it.copy(autoReconnect = v) } }
    fun setSpeed(v: Int) { prefs.speed = v; up { it.copy(speed = v) }; if (_ui.value.ready) send(Proto.speed(v)) }
    fun preset(i: Int) = send(Proto.preset(i))
    fun goTo(q: List<Float>) = send(Proto.absolute(q.toFloatArray()))
    fun raw(s: String) { val c = s.trim().uppercase().take(60); if (c.isNotEmpty() && c.all { it.code in 32..126 }) send(c) }

    fun recStart() = send(Proto.recStart())
    fun recPoint(hold: Int) = send(Proto.recPoint(hold))
    fun recUndo() = send(Proto.recUndo())
    fun recSave(slot: Int) = send(Proto.recSave(slot))
    fun recErase(slot: Int) = send(Proto.recErase(slot))
    fun play(slot: Int, loop: Boolean) = send(Proto.play(slot, loop))
    fun playStop() = send(Proto.playStop())

    fun setConfig(k: String, v: String) { up { it.copy(config = it.config + (k to v)) }; send(Proto.set(k, v)) }
    fun saveConfig() = send(Proto.SAVE)
    fun factory() = send(Proto.FACTORY)
    fun reloadConfig() { up { it.copy(configReady = false) }; send(Proto.CONFIG) }

    private fun merge() { val s = if (!pad.neutral) pad else touch; up { it.copy(sticks = s) } }
    fun touchLeft(x: Float, y: Float) { touch = touch.copy(lx = x, ly = y); merge() }
    fun touchRight(x: Float, y: Float) { touch = touch.copy(rx = x, ry = y); merge() }
    fun gamepad(s: Sticks) { pad = s; up { it.copy(gamepad = true) }; merge() }

    /** Ao sair da tela o app para de mandar comandos; o firmware ainda tem a parada por tempo. */
    fun onBackground() { foreground = false; touch = Sticks(); pad = Sticks(); merge(); link?.urgent("D,0,0"); link?.send("J,0,0,0,0"); scanner.stop() }
    fun onForeground() { foreground = true }
    override fun onCleared() { link?.urgent(Proto.DISARM); link?.close(); scanner.stop() }
}
