package com.escavadeira.controle.proto

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Anticolisao da maquina de demonstracao: porte de firmware/lib/EscavCore/src/Kinematics.h (checkPose). */
object Guard {
    private fun pts(vararg v: Float) = List(v.size / 2) { P2(v[2 * it], v[2 * it + 1]) }
    private val BK = pts(-10f, -22f, -33f, -60.7f, -24f, -60f, 15f, -56f, 25f, -44f, 24f, -32f, 12f, -22f)
    private val EAR = pts(-9.5f, -23f, 11.5f, -23f, 10f, 9f, -10f, 9f)
    private val ST = pts(-12f, 11f, -12f, -89f, 12f, -89f, 12f, 11f)
    private val BM = pts(8.5f, -7f, 49.4f, 43f, 45f, 67f, 36.1f, 61.5f, -8.5f, 7f)
    private val TIP = pts(44f, 43f, 88f, 43f, 92f, 47f, 92f, 63f, 88f, 67f, 44f, 67f)
    private fun box(x0: Float, x1: Float, z0: Float, z1: Float) = pts(x0, z0, x1, z0, x1, z1, x0, z1)
    private val TUR = listOf(box(-66f, -19f, 60f, 106.4f), box(-19f, 14.4f, 60f, 92.4f), box(14f, 46f, 60f, 64f), pts(15f, 64f, 45f, 64f, 45f, 97f, 39f, 105f, 21f, 105f, 15f, 97f))

    private fun overlap(a: List<P2>, b: List<P2>, m: Float): Boolean {
        for (s in arrayOf(a, b)) for (i in s.indices) {
            val e = s[(i + 1) % s.size]; val ex = e.x - s[i].x; val ez = e.z - s[i].z; val l = sqrt(ex * ex + ez * ez); if (l < 1e-4f) continue
            val nx = -ez / l; val nz = ex / l; var a0 = 1e9f; var a1 = -1e9f; var b0 = 1e9f; var b1 = -1e9f
            for (p in a) { val d = p.x * nx + p.z * nz; a0 = min(a0, d); a1 = max(a1, d) }
            for (p in b) { val d = p.x * nx + p.z * nz; b0 = min(b0, d); b1 = max(b1, d) }
            if (a1 + m <= b0 || b1 + m <= a0) return false
        }
        return true
    }
    private fun below(a: List<P2>, z: Float): Pair<Float, Float>? {
        var x0 = 1e9f; var x1 = -1e9f
        for (i in a.indices) {
            val p = a[i]; val q = a[(i + 1) % a.size]
            if (p.z <= z) { x0 = min(x0, p.x); x1 = max(x1, p.x) }
            if ((p.z < z) != (q.z < z)) { val x = p.x + (z - p.z) / (q.z - p.z) * (q.x - p.x); x0 = min(x0, x); x1 = max(x1, x) }
        }
        return if (x1 >= x0) x0 to x1 else null
    }
    private fun strip(x: Pair<Float, Float>, slew: Float, rx0: Float, rx1: Float, ry0: Float, ry1: Float, m: Float): Boolean {
        val r = Math.toRadians(slew.toDouble()); val c = cos(r).toFloat(); val s = sin(r).toFloat()
        val a = listOf(P2(x.first, -24f), P2(x.second, -24f), P2(x.second, 24f), P2(x.first, 24f)).map { P2(it.x * c - it.z * s, it.x * s + it.z * c) }
        return overlap(a, box(rx0, rx1, ry0, ry1), m)
    }
    fun check(q: FloatArray, m: Float = 2f): Hit {
        val f = Arm.forward(q.asList()); val bk = Arm.place(BK, f.k, f.rk); val ear = Arm.place(EAR, f.k, f.rk); val st = Arm.place(ST, f.t, f.rs)
        val bm = Arm.place(BM, Arm.A, f.rb); val tip = Arm.place(TIP, Arm.A, f.rb); val mov = listOf(bk, ear, st)
        for (p in mov) for (t in TUR) if (overlap(p, t, m)) return Hit.TURRET
        for (p in mov) {
            below(p, 46f + m)?.let { if (strip(it, q[0], -68f, 68f, -42f, 42f, m)) return Hit.CHASSIS }
            below(p, 60f + m)?.let { if (strip(it, q[0], -33f, 33f, -33f, 33f, m)) return Hit.CHASSIS }
            below(p, 54f + m)?.let { for (i in 0..3) { val wx = if (i and 1 != 0) 21f else -75f; val wy = if (i and 2 != 0) 46f else -68f; if (strip(it, q[0], wx, wx + 54f, wy, wy + 22f, m)) return Hit.WHEEL } }
        }
        return if (overlap(bk, bm, m) || overlap(bk, tip, m) || overlap(ear, bm, m) || overlap(ear, tip, m)) Hit.BOOM else Hit.NONE
    }
}
