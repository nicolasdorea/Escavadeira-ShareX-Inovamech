package com.escavadeira.controle.game

import android.opengl.GLES30.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal fun buf(a: FloatArray) = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }

internal class Program(vs: String, fs: String) {
    val id: Int; private val loc = HashMap<String, Int>()
    init {
        fun sh(t: Int, s: String): Int { val o = glCreateShader(t); glShaderSource(o, "#version 300 es\n$s"); glCompileShader(o); val r = IntArray(1); glGetShaderiv(o, GL_COMPILE_STATUS, r, 0); check(r[0] == 1) { glGetShaderInfoLog(o) }; return o }
        id = glCreateProgram(); glAttachShader(id, sh(GL_VERTEX_SHADER, vs)); glAttachShader(id, sh(GL_FRAGMENT_SHADER, fs)); glLinkProgram(id)
        val r = IntArray(1); glGetProgramiv(id, GL_LINK_STATUS, r, 0); check(r[0] == 1) { glGetProgramInfoLog(id) }
    }
    fun use() = glUseProgram(id)
    fun u(n: String) = loc.getOrPut(n) { glGetUniformLocation(id, n) }
    fun mat(n: String, m: Mat) = glUniformMatrix4fv(u(n), 1, false, m.m, 0)
    fun v3(n: String, a: FloatArray) = glUniform3f(u(n), a[0], a[1], a[2])
    fun f(n: String, x: Float) = glUniform1f(u(n), x)
}

/** Malha pronta na GPU. attribs: posicao (0), normal (1), extra (2). */
internal class Mesh(val group: Int, val color: FloatArray, val count: Int, val vao: Int, val vbo: Int, val ibo: Int = 0) {
    fun draw() { glBindVertexArray(vao); if (ibo != 0) glDrawElements(GL_TRIANGLES, count, GL_UNSIGNED_SHORT, 0) else glDrawArrays(GL_TRIANGLES, 0, count) }
    companion object {
        private fun ids(): Pair<Int, Int> { val v = IntArray(1); glGenVertexArrays(1, v, 0); val b = IntArray(1); glGenBuffers(1, b, 0); glBindVertexArray(v[0]); glBindBuffer(GL_ARRAY_BUFFER, b[0]); return v[0] to b[0] }
        /** Le assets/escavadeira.e3d, gerado dos STL por tools/gera_modelo.py. */
        fun load(d: ByteArray): List<Mesh> {
            val b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN); check(b.int == 0x31443345); val n = b.int
            return List(n) {
                val g = b.get().toInt(); repeat(3) { b.get() }; val c = floatArrayOf(b.float, b.float, b.float); val k = b.int; val bytes = k * 12
                val dst = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder()); dst.put(d, b.position(), bytes); dst.position(0); b.position(b.position() + bytes)
                val (vao, vbo) = ids(); glBufferData(GL_ARRAY_BUFFER, bytes, dst, GL_STATIC_DRAW)
                glEnableVertexAttribArray(0); glVertexAttribPointer(0, 3, GL_SHORT, false, 12, 0); glEnableVertexAttribArray(1); glVertexAttribPointer(1, 3, GL_BYTE, true, 12, 8); Mesh(g, c, k, vao, vbo)
            }
        }
        fun floats(a: FloatArray, color: FloatArray, stride: Int = 6, dynamic: Boolean = false, idx: ShortArray? = null): Mesh {
            val (vao, vbo) = ids(); glBufferData(GL_ARRAY_BUFFER, a.size * 4, buf(a), if (dynamic) GL_DYNAMIC_DRAW else GL_STATIC_DRAW)
            glEnableVertexAttribArray(0); glVertexAttribPointer(0, 3, GL_FLOAT, false, stride * 4, 0); glEnableVertexAttribArray(1); glVertexAttribPointer(1, 3, GL_FLOAT, false, stride * 4, 12)
            if (stride > 6) { glEnableVertexAttribArray(2); glVertexAttribPointer(2, 1, GL_FLOAT, false, stride * 4, 24) }
            var ib = 0
            if (idx != null) { val i = IntArray(1); glGenBuffers(1, i, 0); ib = i[0]; glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ib); val s = ByteBuffer.allocateDirect(idx.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply { put(idx); position(0) }; glBufferData(GL_ELEMENT_ARRAY_BUFFER, idx.size * 2, s, GL_STATIC_DRAW) }
            return Mesh(0, color, idx?.size ?: (a.size / stride), vao, vbo, ib)
        }
        fun boxes(list: List<FloatArray>): FloatArray {   // x0,y0,z0,x1,y1,z1
            val o = ArrayList<Float>()
            for (b in list) for (ax in 0..2) for (s in 0..1) {
                val u = (ax + 1) % 3; val v = (ax + 2) % 3; val nor = FloatArray(3).also { it[ax] = if (s == 1) 1f else -1f }
                val c = listOf(0 to 0, 1 to 0, 1 to 1, 0 to 0, 1 to 1, 0 to 1).map { (p, q) -> FloatArray(3).also { w -> w[ax] = b[ax + 3 * s]; w[u] = b[u + 3 * p]; w[v] = b[v + 3 * q] } }
                for (w in if (s == 1) c else c.reversed()) { w.forEach { o.add(it) }; nor.forEach { o.add(it) } }
            }
            return o.toFloatArray()
        }
        fun cone(r0: Float, r1: Float, z0: Float, z1: Float, n: Int = 20): FloatArray {
            val o = ArrayList<Float>(); fun add(a: Float, r: Float, z: Float, nz: Float) { val c = kotlin.math.cos(a); val s = kotlin.math.sin(a); o += listOf(r * c, r * s, z, c, s, nz) }
            for (i in 0 until n) { val a = 6.2831855f * i / n; val b = 6.2831855f * (i + 1) / n; val nz = (r0 - r1) / (z1 - z0); add(a, r0, z0, nz); add(b, r0, z0, nz); add(b, r1, z1, nz); add(a, r0, z0, nz); add(b, r1, z1, nz); add(a, r1, z1, nz) }
            return o.toFloatArray()
        }
    }
}
