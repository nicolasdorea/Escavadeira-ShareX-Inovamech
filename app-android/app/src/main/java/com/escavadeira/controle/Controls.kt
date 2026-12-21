package com.escavadeira.controle

import com.escavadeira.controle.proto.Proto
import kotlin.math.abs
import kotlin.math.sign

enum class Mode { DIG, DRIVE }

/** Posicao dos dois direcionais: x direita positivo, y para cima positivo. */
data class Sticks(val lx: Float = 0f, val ly: Float = 0f, val rx: Float = 0f, val ry: Float = 0f) {
    val neutral get() = lx == 0f && ly == 0f && rx == 0f && ry == 0f
}

data class Demand(val throttle: Float = 0f, val turn: Float = 0f, val slew: Float = 0f, val boom: Float = 0f, val stick: Float = 0f, val bucket: Float = 0f) {
    fun driveLine() = Proto.drive(throttle, turn)
    fun jogLine() = Proto.jog(slew, boom, stick, bucket)
    val driveZero get() = throttle == 0f && turn == 0f
    val jogZero get() = slew == 0f && boom == 0f && stick == 0f && bucket == 0f
}

object Mixer {
    const val DEADZONE = .08f
    /** Zona morta + curva exponencial: fino perto do centro, total na ponta. */
    fun shape(v: Float, expo: Float): Float {
        val a = abs(v); if (a < DEADZONE) return 0f
        val x = ((a - DEADZONE) / (1 - DEADZONE)).coerceIn(0f, 1f)
        return sign(v) * ((1 - expo) * x + expo * x * x * x)
    }
    /**
     * Sinais do firmware: giro + = esquerda (anti-horario), lanca + = desce, braco + = recolhe, cacamba + = fecha.
     * Padroes reais: manche para tras sobe a lanca; para a esquerda fecha a cacamba; para tras recolhe o braco.
     */
    fun mix(s: Sticks, mode: Mode, pattern: Pattern, expo: Float): Demand {
        val lx = shape(s.lx, expo); val ly = shape(s.ly, expo); val rx = shape(s.rx, expo); val ry = shape(s.ry, expo)
        if (mode == Mode.DRIVE) return Demand(throttle = ly, turn = lx, slew = -rx, boom = ry)
        return if (pattern == Pattern.ISO) Demand(slew = -lx, stick = -ly, boom = ry, bucket = -rx)
        else Demand(slew = -lx, boom = ly, stick = -ry, bucket = -rx)
    }
}
