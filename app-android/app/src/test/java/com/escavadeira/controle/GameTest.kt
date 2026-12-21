package com.escavadeira.controle

import com.escavadeira.controle.game.World
import com.escavadeira.controle.proto.Arm
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class GameTest {
    private fun run(w: World, q: FloatArray, s: Float = 2.5f, l: Float = 0f, r: Float = 0f) { var t = 0f; while (t < s) { w.step(1f / 60, q, l, r); t += 1f / 60 } }
    private val rest = floatArrayOf(0f, -35f, 0f, 0f)
    @Test fun dentesIguaisAoDesenho2D() {
        val w = World(); val q = floatArrayOf(0f, -20f, -35f, -20f); run(w, q); val b = w.bucket(w.stick(w.boom(w.turret()))).point(105f - 33f, 0f, 77f - 60.7f); val e = Arm.teeth(q.asList())
        assertEquals(e.x + w.x, b[0], 1.5f); assertEquals(e.z + w.z, b[2], 1.5f)
    }
    @Test fun terraSeConserva() {
        val w = World(); val v0 = w.soil(); run(w, floatArrayOf(0f, 30f, -80f, 0f)); run(w, floatArrayOf(0f, 45f, -60f, 10f)); run(w, floatArrayOf(0f, 45f, -20f, 60f))
        assertTrue("carregou ${w.load}", w.load > 5000f); assertTrue(w.h.indices.any { w.h[it] < w.h0[it] - 8f })
        run(w, floatArrayOf(0f, -50f, -30f, 70f)); run(w, floatArrayOf(60f, -40f, -40f, -20f)); assertTrue("sobrou ${w.load}", w.load < 2000f)
        assertEquals(0.0, (w.soil() - v0) / 1e6, .02)
    }
    @Test fun despejaNaCaixa() {
        val w = World(); w.load = 30_000f; val v0 = w.soil(); run(w, floatArrayOf(-83f, -10f, -60f, 60f), 3f); val antes = w.load; run(w, floatArrayOf(-83f, -10f, -80f, -80f), 3f)
        assertTrue("caixa ${w.bin} carga $antes", w.bin > 8_000f); assertEquals(0.0, (w.soil() - v0) / 1e6, .02)
    }
    @Test fun caixaEhSolida() {
        val w = World(); assertFalse(w.hitsBin(rest)); assertTrue((0..40).any { w.hitsBin(floatArrayOf(-80f, -20f + it * 2f, -50f, 0f)) }); w.yaw = 90f; assertFalse((0..40).any { w.hitsBin(floatArrayOf(0f, -20f + it * 2f, -50f, 0f)) })
    }
    @Test fun andaGiraENaoAtravessaACaixa() {
        val w = World(); run(w, rest, 1f, 50f, 50f); assertTrue(w.x > 100f && abs(w.y) < 2f)
        val y0 = w.yaw; run(w, rest, .5f, 60f, -60f); assertTrue("direita", w.yaw < y0 - 10f)
        val k = World(); k.yaw = -82f; run(k, rest, 6f, 100f, 100f); assertTrue("y ${k.y}", k.y > World.BY + World.BD + 80f)
        val m = World(); run(m, rest, 60f, 100f, 100f); assertTrue(abs(m.x) < World.HALF - 120f); assertTrue(m.h.all { it.isFinite() })
    }
}
