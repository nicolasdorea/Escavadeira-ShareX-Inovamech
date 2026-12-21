package com.escavadeira.controle.game

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Canteiro virtual em milimetros. A terra e um mapa de alturas: o volume cavado vai para a cacamba e volta ao despejar. */
class World {
    companion object {
        const val N = 161; const val CELL = 15f; const val HALF = (N - 1) * CELL / 2; const val AREA = CELL * CELL
        const val FLOOR = -110f; const val CAP = 38_000f; const val BIN_CAP = 380_000f
        const val BX = 40f; const val BY = -240f; const val BW = 105f; const val BD = 80f; const val BH = 46f   // caixa: centro, meias medidas internas, altura
        const val V_MAX = 280f; const val TRACK = 114f
    }
    val h = FloatArray(N * N); val h0 = FloatArray(N * N)
    val q = floatArrayOf(0f, -35f, 0f, 0f)
    var x = 0f; var y = 0f; var z = 0f; var yaw = 0f; var pitch = 0f; var roll = 0f
    var wheelL = 0f; var wheelR = 0f; var load = 0f; var bin = 0f; var trips = 0
    var dirty0 = 0; var dirty1 = N - 1                       // linhas do terreno que a GPU precisa atualizar
    private var rx0 = N; private var rx1 = -1; private var ry0 = N; private var ry1 = -1   // regiao a acomodar
    /** Graos caindo: x,y,z,vx,vy,vz,chao por grao. */
    val grains = ArrayDeque<FloatArray>()
    private var seed = 12345
    private fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 16) and 0x7fff) / 32767f }

    init { reset() }

    fun reset() {
        for (j in 0 until N) for (i in 0 until N) {
            val wx = i * CELL - HALF; val wy = j * CELL - HALF; val far = ((hypot(wx, wy) - 170f) / 200f).coerceIn(0f, 1f)
            val edge = ((HALF - max(abs(wx), abs(wy))) / 150f).coerceIn(0f, 1f)
            var v = (sin(wx * .011f) * cos(wy * .013f) * 7f + sin(wx * .037f + wy * .021f) * 2.5f) * far
            v += 105f * bump(wx - 390f, wy - 60f, 150f) + 75f * bump(wx - 250f, wy - 420f, 130f) + 90f * bump(wx + 480f, wy - 260f, 170f) + 60f * bump(wx + 260f, wy + 520f, 150f)
            if (abs(wx - BX) < BW + 70 && abs(wy - BY) < BD + 60) v *= .15f
            h[j * N + i] = v * edge
        }
        h.copyInto(h0); x = 0f; y = 0f; yaw = 0f; load = 0f; bin = 0f; trips = 0; grains.clear(); dirty0 = 0; dirty1 = N - 1; rx1 = -1; ry1 = -1; rx0 = N; ry0 = N
        z = height(0f, 0f); pitch = 0f; roll = 0f
    }
    private fun bump(dx: Float, dy: Float, r: Float): Float { val d = (dx * dx + dy * dy) / (r * r); return exp(-d * d * 1.6f) }

    fun height(wx: Float, wy: Float): Float {
        val fx = ((wx + HALF) / CELL).coerceIn(0f, N - 1.001f); val fy = ((wy + HALF) / CELL).coerceIn(0f, N - 1.001f); val i = fx.toInt(); val j = fy.toInt(); val u = fx - i; val v = fy - j; val k = j * N + i
        return (h[k] * (1 - u) + h[k + 1] * u) * (1 - v) + (h[k + N] * (1 - u) + h[k + N + 1] * u) * v
    }
    /** Volume total de terra (mm3): solo + cacamba + caixa. Serve para provar que nada some. */
    fun soil(): Double { var s = 0.0; for (v in h) s += v; return s * AREA + load + bin + trips * BIN_CAP.toDouble() }

    fun chassis() = Mat.move(x, y, z) * Mat.rotZ(yaw) * Mat.rotY(pitch) * Mat.rotX(roll)
    fun turret(c: Mat = chassis()) = c * Mat.rotZ(q[0])
    fun boom(t: Mat) = t.jointY(30f, 94f, q[1])
    fun stick(b: Mat) = b.jointY(105f, 149f, q[2])
    fun bucket(s: Mat) = s.jointY(105f, 77f, q[3])

    fun step(dt: Float, target: FloatArray, left: Float, right: Float) {
        val a = 1f - exp(-dt * 14f); for (i in 0..3) q[i] += (target[i] - q[i]) * a
        drive(dt, left, right); val bk = bucket(stick(boom(turret()))); dig(bk); dump(bk, dt); relax()
        val it = grains.iterator()
        while (it.hasNext()) { val g = it.next(); g[5] -= 2600f * dt; for (k in 0..2) g[k] += g[k + 3] * dt; if (g[2] < g[6]) it.remove() }
    }

    private fun drive(dt: Float, left: Float, right: Float) {
        val vl = left / 100f * V_MAX; val vr = right / 100f * V_MAX; val v = (vl + vr) / 2
        val ny = yaw + Math.toDegrees((vr - vl) / TRACK * .6 * dt).toFloat(); val r = Math.toRadians(ny.toDouble())
        val nx = x + cos(r).toFloat() * v * dt; val nyy = y + sin(r).toFloat() * v * dt
        wheelL += vl * dt / 27f * 57.2958f; wheelR += vr * dt / 27f * 57.2958f
        val near = hypot(max(abs(nx - BX) - BW - 8f, 0f), max(abs(nyy - BY) - BD - 8f, 0f)) < 92f
        val s = if (v >= 0) 1f else -1f; val ahead = height(nx + cos(r).toFloat() * 75f * s, nyy + sin(r).toFloat() * 75f * s)
        if (abs(nx) < HALF - 130 && abs(nyy) < HALF - 130 && !near && ahead - z < 48f && ahead - z > -60f) { x = nx; y = nyy }
        yaw = ny
        val c = cos(r).toFloat(); val sn = sin(r).toFloat()
        fun at(px: Float, py: Float) = height(x + px * c - py * sn, y + px * sn + py * c)
        val fl = at(48f, 57f); val fr = at(48f, -57f); val bl = at(-48f, 57f); val br = at(-48f, -57f); val k = 1f - exp(-dt * 10f)
        z += ((fl + fr + bl + br) / 4 - z) * k
        pitch += (-Math.toDegrees(kotlin.math.atan2((fl + fr - bl - br) / 2.0, 96.0)).toFloat() - pitch) * k
        roll += (Math.toDegrees(kotlin.math.atan2((fl + bl - fr - br) / 2.0, 114.0)).toFloat() - roll) * k
    }

    private fun touch(i: Int, j: Int) { dirty0 = min(dirty0, j); dirty1 = max(dirty1, j); rx0 = min(rx0, i); rx1 = max(rx1, i); ry0 = min(ry0, j); ry1 = max(ry1, j) }
    private fun cell(wx: Float, wy: Float): Int { val i = ((wx + HALF) / CELL + .5f).toInt(); val j = ((wy + HALF) / CELL + .5f).toInt(); return if (i < 2 || j < 2 || i > N - 3 || j > N - 3) -1 else j * N + i }

    /** Quanto a cacamba segura nesta inclinacao: boca para cima = cheia, boca para baixo = nada. */
    fun holds(bk: Mat) = ((bk.dir(-.855f, 0f, .517f)[2] + .45f) / .75f).coerceIn(0f, 1f) * CAP

    private val edgeX = floatArrayOf(-33f, -24f, -11f, 2f, 15f, 25f); private val edgeZ = floatArrayOf(-60.7f, -60f, -58.7f, -57.3f, -56f, -44f)
    private fun dig(bk: Mat) {
        val cap = holds(bk)
        for (e in edgeX.indices) for (s in -2..2) {
            val p = bk.point(105f + edgeX[e], s * 10f, 77f + edgeZ[e]); val k = cell(p[0], p[1]); if (k < 0) continue
            val goal = max(p[2], FLOOR); if (h[k] <= goal) continue
            val vol = (h[k] - goal) * AREA; h[k] = goal; touch(k % N, k / N)
            val take = if (e < 3) min(vol, max(0f, cap - load)) else 0f          // so o dente e o labio carregam; o fundo empurra
            load += take; val rest = vol - take
            if (rest > 0f) { val d = bk.dir(-1f, 0f, 0f); val l = hypot(d[0], d[1]).coerceAtLeast(.01f); val sg = if (e < 3) 1f else -1f; deposit(p[0] + d[0] / l * 34f * sg, p[1] + d[1] / l * 34f * sg, rest) }
        }
    }
    /** A caixa e solida: a pose encosta a cacamba na parede ou no fundo dela? */
    fun hitsBin(p: FloatArray): Boolean {
        val c = chassis() * Mat.rotZ(p[0]); val bk = c.jointY(30f, 94f, p[1]).jointY(105f, 149f, p[2]).jointY(105f, 77f, p[3]); val bz = height(BX, BY)
        for (e in solidX.indices) for (s in -1..1) {
            val w = bk.point(105f + solidX[e], s * 22f, 77f + solidZ[e]); val dx = abs(w[0] - BX); val dy = abs(w[1] - BY)
            if (dx < BW + 9 && dy < BD + 9 && w[2] < bz + BH && (dx > BW - 2 || dy > BD - 2 || w[2] < bz + 5f)) return true
        }
        return false
    }
    private val solidX = floatArrayOf(-33f, -22f, -9f, 3f, 15f, 25f, 24f, 12f, 0f); private val solidZ = floatArrayOf(-60.7f, -57f, -58.5f, -57f, -56f, -44f, -32f, -22f, 0f)

    private fun deposit(wx: Float, wy: Float, vol: Float) {
        val lim = HALF - 3 * CELL; val k = cell(wx.coerceIn(-lim, lim), wy.coerceIn(-lim, lim)); val i0 = k % N; val j0 = k / N
        val dh = vol / AREA / 16f
        for (j in -1..1) for (i in -1..1) { val w = (2 - abs(i)) * (2 - abs(j)); h[k + j * N + i] += dh * w; touch(i0 + i, j0 + j) }
    }
    fun overBin(wx: Float, wy: Float) = abs(wx - BX) < BW + 6 && abs(wy - BY) < BD + 6
    private fun dump(bk: Mat, dt: Float) {
        val cap = holds(bk); if (load <= cap) return
        val out = min(load - cap, 70_000f * dt); load -= out
        val p = bk.point(105f - 26f, (rnd() - .5f) * 34f, 77f - 48f); val ground: Float
        if (overBin(p[0], p[1]) && p[2] > 0f) {
            bin += out; ground = height(BX, BY) + 4f + bin / BIN_CAP * (BH - 8f)
            if (bin >= BIN_CAP) { bin -= BIN_CAP; trips++ }
        } else { deposit(p[0], p[1], out); ground = height(p[0], p[1]) }
        if (grains.size < 260) repeat(3) { grains.addLast(floatArrayOf(p[0] + (rnd() - .5f) * 14f, p[1] + (rnd() - .5f) * 14f, p[2] + rnd() * 10f, (rnd() - .5f) * 60f, (rnd() - .5f) * 60f, -40f * rnd(), ground)) }
    }

    /** Acomoda a terra: encosta mais inclinada que o talude natural escorrega para o vizinho. */
    private fun relax() {
        if (rx1 < rx0) return
        val i0 = max(2, rx0 - 2); val i1 = min(N - 3, rx1 + 2); val j0 = max(2, ry0 - 2); val j1 = min(N - 3, ry1 + 2); rx0 = N; rx1 = -1; ry0 = N; ry1 = -1
        for (j in j0..j1) for (i in i0..i1) {
            val k = j * N + i
            for (n in 0..3) { val o = k + (if (n == 0) 1 else if (n == 1) -1 else if (n == 2) N else -N); val d = h[k] - h[o] - CELL * .85f
                if (d > .4f) { val m = d * .22f; h[k] -= m; h[o] += m; touch(i, j); touch(o % N, o / N) } }
        }
    }
}
