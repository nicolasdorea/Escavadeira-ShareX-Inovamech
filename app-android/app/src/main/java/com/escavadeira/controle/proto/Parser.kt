package com.escavadeira.controle.proto

object Parser {
    fun parse(line: String): Msg {
        val p = line.trim().split(',')
        fun i(k: Int) = p.getOrNull(k)?.toIntOrNull()
        return when (p[0]) {
            "T" -> runCatching {
                require(p.size >= 13)
                Msg.Tel(Telemetry(p[1].toLong(), RobotState.entries[p[2].toInt()], p[3].toInt(), Hit.entries[p[4].toInt()], p[5].toInt(),
                    List(4) { p[6 + it].toInt() / 10f }, p[10].toInt(), p[11].toInt(), p[12].toInt()))
            }.getOrElse { Msg.Unknown(line) }
            "I" -> if (p.getOrNull(1) == "BOOT") Msg.Boot else if (p.size >= 4) Msg.Info(p[2], p[3]) else Msg.Unknown(line)
            "O" -> i(1)?.let { Msg.Pong(it) } ?: Msg.Unknown(line)
            "K" -> p.getOrNull(1)?.firstOrNull()?.let { Msg.Ack(it) } ?: Msg.Unknown(line)
            "Z" -> if (p.size >= 2) Msg.Err(p[1], p.getOrElse(2) { "" }) else Msg.Unknown(line)
            "C" -> if (p.size >= 3) Msg.Config(p[1], p.drop(2).joinToString(",")) else Msg.Unknown(line)
            "R" -> {
                val a = i(2); val b = i(3)
                when {
                    p.getOrNull(1) == "SLOT" && a != null && b != null -> Msg.Slot(a, b)
                    p.getOrNull(1) == "PASSO" && a != null && b != null -> Msg.Step(a, b)
                    p.getOrNull(1) == "FIM" && a != null -> Msg.SeqEnd(a)
                    else -> Msg.Unknown(line)
                }
            }
            else -> Msg.Unknown(line)
        }
    }
}

/** Junta pedacos de notificacoes BLE em linhas. */
class LineAssembler(private val max: Int = 256) {
    private val sb = StringBuilder()
    private var drop = false
    fun feed(bytes: ByteArray, out: (String) -> Unit) {
        for (b in bytes) when (val c = (b.toInt() and 0xFF).toChar()) {
            '\n' -> { if (!drop && sb.isNotEmpty()) out(sb.toString()); sb.clear(); drop = false }
            '\r' -> {}
            else -> if (sb.length < max) sb.append(c) else drop = true
        }
    }
    fun clear() { sb.clear(); drop = false }
}
