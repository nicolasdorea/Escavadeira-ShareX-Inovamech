package com.escavadeira.controle.link

import com.escavadeira.controle.proto.Arm
import com.escavadeira.controle.proto.Guard
import com.escavadeira.controle.proto.Hit
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** Obstaculos do canteiro 3D para a maquina de demonstracao. */
object DemoScene { @Volatile var blocked: ((FloatArray) -> Boolean)? = null }

/** Maquina simulada dentro do app (marcada como DEMO na tela). Usa a mesma anticolisao do firmware. */
class DemoLink(scope: CoroutineScope) : Link {
    override val state = MutableStateFlow<LinkState>(LinkState.Ready("Demonstração", demo = true))
    override val lines = MutableSharedFlow<String>(extraBufferCapacity = 256, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val speed = floatArrayOf(80f, 45f, 70f, 110f)
    private val presets = listOf(listOf(0f, -35f, 0f, 0f), listOf(0f, -20f, -35f, -20f), listOf(0f, 30f, -80f, 0f), listOf(0f, -35f, -35f, 50f), listOf(0f, -35f, -70f, -60f), listOf(0f, 36f, -126f, 0f))
    private val q = floatArrayOf(0f, -35f, 0f, 0f)
    private val rate = FloatArray(4)
    private var target: FloatArray? = null
    private var hit = Hit.NONE; private var bump = false
    private var st = 0; private var thr = 0f; private var trn = 0f; private var scale = 1f; private var ms = 0L
    private val cfg = linkedMapOf("nome" to "Demonstracao").apply {
        for (i in 0..7) { put("trim$i", "0"); put("dir$i", if (i == 5 || i == 7) "-1" else "1") }
        putAll(mapOf("usgrau" to "1056", "vrodas" to "100", "vbraco" to "100", "morta" to "30", "guarda" to "1", "avisomv" to "6600", "cortemv" to "6200", "adccal" to "1000"))
    }
    private val rec = ArrayList<FloatArray>(); private val slots = Array(3) { emptyList<FloatArray>() }
    private var play: List<FloatArray> = emptyList(); private var idx = 0; private var loop = false; private var slot = 0
    private val job = scope.launch(Dispatchers.Default) { delay(200); while (isActive) { delay(50); synchronized(this@DemoLink) { step(0.05f) } } }

    private fun emit(s: String) { lines.tryEmit(s) }
    private fun step(dt: Float) {
        ms += 50
        if (st == 1) {
            val t = target; var moved = false; hit = Hit.NONE; bump = false
            for (i in 0..3) {
                val v = speed[i] * scale * dt; val old = q[i]
                if (t != null) { val e = t[i] - q[i]; q[i] += if (abs(e) < v) e else sign(e) * v } else q[i] += rate[i] * v
                q[i] = q[i].coerceIn(Arm.MIN[i], Arm.MAX[i])
                if (q[i] != old && cfg["guarda"] != "0") Guard.check(q).let { h -> if (h != Hit.NONE) { hit = h; q[i] = old } }
                if (q[i] != old) DemoScene.blocked?.let { b -> if (b(q)) { val now = q[i]; q[i] = old; if (b(q)) q[i] = now else bump = true } }
                if (q[i] != old) moved = true
            }
            if (t != null && !moved && (hit != Hit.NONE || bump)) { target = null; play = emptyList(); emit("Z,BLOQ,${listOf("caixa", "chassi", "roda", "torre", "lanca")[hit.ordinal]}") }
            else if (t != null && (0..3).all { abs(t[it] - q[it]) < .1f }) {
                target = null
                if (play.isNotEmpty()) { if (++idx >= play.size) { if (loop) idx = 0 else { play = emptyList(); emit("R,FIM,$slot") } }; play.getOrNull(idx)?.let { target = it; emit("R,PASSO,${idx + 1},${play.size}") } }
            }
        }
        run {
            val mv = (8100 - ms / 1000).toInt().coerceAtLeast(6700); val l = ((thr + trn) * 100 * scale).coerceIn(-100f, 100f).roundToInt(); val r = ((thr - trn) * 100 * scale).coerceIn(-100f, 100f).roundToInt()
            val f = (if (rec.isNotEmpty()) 4 else 0) or (if (play.isNotEmpty()) 8 else 0) or (if (hit != Hit.NONE || bump) 2 else 0)
            emit("T,$ms,$st,$f,${hit.ordinal},$mv,${q.joinToString(",") { (it * 10).roundToInt().toString() }},$l,$r,${rec.size}")
        }
    }
    private fun handle(line: String) = synchronized(this) {
        val p = line.split(','); fun i(k: Int) = p.getOrNull(k)?.toIntOrNull() ?: 0
        when (p[0]) {
            "H" -> emit("I,ESCAV,DEMO,Demonstracao,6"); "P" -> emit("O,${p.getOrElse(1) { "0" }}")
            "U" -> { st = 1; emit("K,U") }; "M" -> { st = 0; stop(); emit("K,M") }; "S" -> { st = 2; stop(); emit("Z,PARADA") }
            "D" -> if (st == 1) { thr = i(1) / 100f; trn = i(2) / 100f }
            "J" -> if (st == 1 && (target == null || (1..4).any { i(it) != 0 })) { target = null; play = emptyList(); for (k in 0..3) rate[k] = i(k + 1) / 100f }
            "A" -> if (st != 1) emit("Z,DESARMADA") else { target = FloatArray(4) { i(it + 1) / 10f }; emit("K,A") }
            "G" -> if (st != 1) emit("Z,DESARMADA") else { target = presets[i(1)].toFloatArray().also { it[0] = q[0] }; emit("K,G") }
            "V" -> { scale = i(1) / 100f; emit("K,V") }
            "C" -> { if (p[1] in cfg) { cfg[p[1]] = p[2]; emit("K,C") } else emit("Z,VALOR") }; "W" -> emit("K,W"); "X" -> emit("K,X")
            "Q" -> { cfg.forEach { (k, v) -> emit("C,$k,$v") }; slots.forEachIndexed { k, s -> emit("R,SLOT,$k,${s.size}") }; emit("C,fim,1") }
            "R" -> { when (i(1)) {
                0 -> rec.clear(); 1 -> rec.add(q.copyOf()); 6 -> rec.removeLastOrNull(); 4 -> { play = emptyList(); target = null }
                2 -> { slots[i(2)] = rec.toList(); emit("R,SLOT,${i(2)},${rec.size}"); rec.clear() }
                3 -> if (slots[i(2)].isEmpty()) { emit("Z,VAZIO"); return } else { slot = i(2); play = slots[slot]; idx = 0; loop = i(3) == 1; target = play[0] }
                5 -> { slots[i(2)] = emptyList(); emit("R,SLOT,${i(2)},0") } }; emit("K,R") }
        }
    }
    private fun stop() { thr = 0f; trn = 0f; rate.fill(0f); target = null; play = emptyList() }
    override fun send(line: String) { handle(line) }
    override fun stream(channel: Char, line: String) { handle(line) }
    override fun urgent(line: String) { handle(line) }
    override fun close() { job.cancel(); state.value = LinkState.Idle }
}
