package com.escavadeira.controle.game

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Matriz 4x4 por colunas, como o OpenGL espera. */
class Mat(val m: FloatArray = FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }) {
    operator fun times(o: Mat): Mat { val r = FloatArray(16); for (c in 0..3) for (l in 0..3) { var s = 0f; for (k in 0..3) s += m[k * 4 + l] * o.m[c * 4 + k]; r[c * 4 + l] = s }; return Mat(r) }
    fun point(x: Float, y: Float, z: Float) = floatArrayOf(m[0] * x + m[4] * y + m[8] * z + m[12], m[1] * x + m[5] * y + m[9] * z + m[13], m[2] * x + m[6] * y + m[10] * z + m[14])
    fun dir(x: Float, y: Float, z: Float) = floatArrayOf(m[0] * x + m[4] * y + m[8] * z, m[1] * x + m[5] * y + m[9] * z, m[2] * x + m[6] * y + m[10] * z)
    /** Gira em torno de um ponto, no eixo Y do CAD (positivo leva +Z para +X). */
    fun jointY(x: Float, z: Float, deg: Float) = this * move(x, 0f, z) * rotY(deg) * move(-x, 0f, -z)

    companion object {
        fun move(x: Float, y: Float, z: Float) = Mat().also { it.m[12] = x; it.m[13] = y; it.m[14] = z }
        fun scale(x: Float, y: Float, z: Float) = Mat().also { it.m[0] = x; it.m[5] = y; it.m[10] = z }
        fun rotX(d: Float): Mat { val a = Math.toRadians(d.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat(); return Mat().also { it.m[5] = c; it.m[6] = s; it.m[9] = -s; it.m[10] = c } }
        fun rotY(d: Float): Mat { val a = Math.toRadians(d.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat(); return Mat().also { it.m[0] = c; it.m[2] = -s; it.m[8] = s; it.m[10] = c } }
        fun rotZ(d: Float): Mat { val a = Math.toRadians(d.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat(); return Mat().also { it.m[0] = c; it.m[1] = s; it.m[4] = -s; it.m[5] = c } }
        fun persp(fovY: Float, aspect: Float, n: Float, f: Float): Mat { val t = 1f / tan(Math.toRadians(fovY / 2.0)).toFloat(); return Mat(FloatArray(16)).also { it.m[0] = t / aspect; it.m[5] = t; it.m[10] = (f + n) / (n - f); it.m[11] = -1f; it.m[14] = 2 * f * n / (n - f) } }
        fun ortho(r: Float, n: Float, f: Float) = Mat().also { it.m[0] = 1 / r; it.m[5] = 1 / r; it.m[10] = -2 / (f - n); it.m[14] = -(f + n) / (f - n) }
        fun look(e: FloatArray, c: FloatArray, up: FloatArray = floatArrayOf(0f, 0f, 1f)): Mat {
            val f = unit(c[0] - e[0], c[1] - e[1], c[2] - e[2]); val s = unit(f[1] * up[2] - f[2] * up[1], f[2] * up[0] - f[0] * up[2], f[0] * up[1] - f[1] * up[0])
            val u = floatArrayOf(s[1] * f[2] - s[2] * f[1], s[2] * f[0] - s[0] * f[2], s[0] * f[1] - s[1] * f[0])
            val r = Mat(); for (k in 0..2) { r.m[k * 4] = s[k]; r.m[k * 4 + 1] = u[k]; r.m[k * 4 + 2] = -f[k] }
            return r * move(-e[0], -e[1], -e[2])
        }
        fun unit(x: Float, y: Float, z: Float): FloatArray { val l = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-9f); return floatArrayOf(x / l, y / l, z / l) }
    }
}
