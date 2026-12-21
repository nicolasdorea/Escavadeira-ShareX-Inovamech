package com.escavadeira.controle.proto

import java.util.UUID
import kotlin.math.roundToInt

/** Protocolo de texto do firmware: uma linha por mensagem. Espelho de lib/EscavCore. */
object Proto {
    val SERVICE: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    val RX: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E") // app -> robo
    val TX: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E") // robo -> app
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    const val SEQ_SLOTS = 3
    const val SEQ_MAX = 24
    private fun pct(v: Float) = (v.coerceIn(-1f, 1f) * 100).roundToInt()
    const val HELLO = "H"; const val STOP = "S"; const val ARM = "U"; const val DISARM = "M"
    const val CONFIG = "Q"; const val SAVE = "W"; const val FACTORY = "X"
    fun ping(id: Int) = "P,$id"
    fun drive(throttle: Float, turn: Float) = "D,${pct(throttle)},${pct(turn)}"
    fun jog(slew: Float, boom: Float, stick: Float, bucket: Float) = "J,${pct(slew)},${pct(boom)},${pct(stick)},${pct(bucket)}"
    fun absolute(q: FloatArray) = "A," + q.joinToString(",") { (it * 10).roundToInt().toString() }
    fun preset(i: Int) = "G,$i"
    fun speed(p: Int) = "V,${p.coerceIn(10, 100)}"
    fun set(k: String, v: String) = "C,$k,$v"
    fun recStart() = "R,0"
    fun recPoint(holdMs: Int) = "R,1,${holdMs.coerceIn(0, 10000)}"
    fun recSave(slot: Int) = "R,2,$slot"
    fun play(slot: Int, loop: Boolean) = "R,3,$slot,${if (loop) 1 else 0}"
    fun playStop() = "R,4"
    fun recErase(slot: Int) = "R,5,$slot"
    fun recUndo() = "R,6"
}

enum class RobotState(val label: String) { DISARMED("Desarmada"), ARMED("Armada"), ESTOP("Parada de emergência"), LOWBAT("Bateria descarregada") }
enum class Hit(val label: String) { NONE(""), CHASSIS("chassi"), WHEEL("roda"), TURRET("torre"), BOOM("lança") }

data class Telemetry(
    val ms: Long = 0, val state: RobotState = RobotState.DISARMED, val flags: Int = 0, val hit: Hit = Hit.NONE, val batteryMv: Int = 0,
    val q: List<Float> = listOf(0f, -35f, 0f, 0f), val left: Int = 0, val right: Int = 0, val recPoints: Int = 0,
) {
    val linkLost get() = flags and 1 != 0
    val blocked get() = flags and 2 != 0
    val recording get() = flags and 4 != 0
    val playing get() = flags and 8 != 0
    val lowBattery get() = flags and 16 != 0
    val moving get() = flags and 32 != 0
    val dirty get() = flags and 128 != 0
    val noBattery get() = flags and 256 != 0
    val armed get() = state == RobotState.ARMED
    /** Curva aproximada de 2 celulas 18650 em repouso. */
    val batteryPct: Int? get() {
        if (noBattery) return null
        val t = intArrayOf(6000, 0, 6600, 8, 7000, 18, 7300, 38, 7500, 55, 7700, 70, 7900, 82, 8200, 96, 8400, 100)
        if (batteryMv <= t[0]) return 0
        for (i in 2 until t.size step 2) if (batteryMv <= t[i]) return t[i - 1] + (batteryMv - t[i - 2]) * (t[i + 1] - t[i - 1]) / (t[i] - t[i - 2])
        return 100
    }
}

sealed interface Msg {
    data class Tel(val t: Telemetry) : Msg
    data class Info(val fw: String, val name: String) : Msg
    data object Boot : Msg
    data class Pong(val id: Int) : Msg
    data class Ack(val cmd: Char) : Msg
    data class Err(val code: String, val detail: String) : Msg { val text get() = errorText(code, detail) }
    data class Config(val key: String, val value: String) : Msg
    data class Slot(val slot: Int, val points: Int) : Msg
    data class Step(val i: Int, val n: Int) : Msg
    data class SeqEnd(val slot: Int) : Msg
    data class Unknown(val line: String) : Msg
}

fun errorText(code: String, detail: String): String = when (code) {
    "BLOQ" -> "Movimento bloqueado: ia bater em ${if (detail == "lanca") "lança" else detail}"
    "DESARMADA" -> "Arme a máquina primeiro"
    "PARADA" -> "Parada de emergência"
    "LINK" -> "Sem comandos: a máquina parou sozinha"
    "BATERIA" -> "Bateria descarregada"
    "VAZIO" -> "Sequência vazia"
    "CHEIO" -> "Sequência cheia (${Proto.SEQ_MAX} pontos)"
    "SLOT" -> "Nada para salvar nesta memória"
    "GRAVAR" -> "Falha ao gravar na memória"
    "VALOR" -> "Valor fora da faixa"
    "FORMATO", "COMANDO" -> "Comando recusado pelo firmware"
    else -> code
}
