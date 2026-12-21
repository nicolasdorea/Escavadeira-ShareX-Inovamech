package com.escavadeira.controle.game

import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import kotlinx.coroutines.flow.MutableStateFlow
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

enum class Cam(val label: String) { FOLLOW("Seguir"), FREE("Livre"), CAB("Cabine"), TOP("Topo") }
data class Hud(val load: Int = 0, val bin: Int = 0, val trips: Int = 0, val fps: Int = 0)

class GameRenderer(private val model: ByteArray) : GLSurfaceView.Renderer {
    val world = World()
    val hud = MutableStateFlow(Hud())
    @Volatile var target = floatArrayOf(0f, -35f, 0f, 0f)
    @Volatile var left = 0f; @Volatile var right = 0f
    @Volatile var cam = Cam.FOLLOW
    @Volatile var resetAsked = false
    private var az = -38f; private var el = 24f; private var dist = 620f; private var followYaw = 0f
    @Synchronized fun orbit(dx: Float, dy: Float, zoom: Float) { az -= dx * .25f; el = (el + dy * .2f).coerceIn(4f, 80f); dist = (dist / zoom).coerceIn(260f, 1700f) }
    @Synchronized fun center() { az = -38f; el = 24f; dist = 620f }
    @Synchronized private fun view() = floatArrayOf(az, el, dist)

    private lateinit var main: Program; private lateinit var depth: Program; private lateinit var sky: Program; private lateinit var dust: Program
    private lateinit var parts: List<Mesh>; private lateinit var terrain: Mesh; private lateinit var far: Mesh; private lateinit var bin: Mesh; private lateinit var fill: Mesh; private lateinit var cone: Mesh; private lateinit var coneBase: Mesh; private lateinit var ball: Mesh
    private var dustVao = 0; private var dustVbo = 0; private var skyVao = 0; private var fbo = 0; private var smap = 0; private var w = 1; private var hPx = 1; private var last = 0L; private var acc = 0f; private var frames = 0
    private val tv = FloatArray(World.N * World.N * 7)
    private val sunDir = Mat.unit(-.42f, -.55f, .78f)
    private val cones = listOf(floatArrayOf(300f, -120f), floatArrayOf(-320f, -330f), floatArrayOf(640f, 330f), floatArrayOf(-150f, 330f), floatArrayOf(250f, -360f))

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) {
        main = Program(MAIN_VS, MAIN_FS); depth = Program(DEPTH_VS, DEPTH_FS); sky = Program(SKY_VS, SKY_FS); dust = Program(DUST_VS, DUST_FS)
        parts = Mesh.load(model); val n = World.N
        val idx = ShortArray((n - 1) * (n - 1) * 6); var t = 0
        for (j in 0 until n - 1) for (i in 0 until n - 1) { val k = j * n + i; for (v in intArrayOf(k, k + 1, k + n + 1, k, k + n + 1, k + n)) idx[t++] = v.toShort() }
        terrain = Mesh.floats(tv, floatArrayOf(1f, 1f, 1f), 7, true, idx); world.dirty0 = 0; world.dirty1 = n - 1
        val e = World.HALF; val f = 9000f
        far = Mesh.floats(listOf(floatArrayOf(-f, -f, f, -e), floatArrayOf(-f, e, f, f), floatArrayOf(-f, -e, -e, e), floatArrayOf(e, -e, f, e)).flatMap { (x0, y0, x1, y1) -> listOf(x0, y0, x1, y0, x1, y1, x0, y0, x1, y1, x0, y1).chunked(2).flatMap { (x, y) -> listOf(x, y, 0f, 0f, 0f, 1f) } }.toFloatArray(), floatArrayOf(1f, 1f, 1f))
        val bw = World.BW; val bd = World.BD; val q = 7f; val bh = World.BH
        bin = Mesh.floats(Mesh.boxes(listOf(floatArrayOf(-bw - q, -bd - q, -4f, bw + q, bd + q, 4f), floatArrayOf(-bw - q, -bd - q, 4f, -bw, bd + q, bh), floatArrayOf(bw, -bd - q, 4f, bw + q, bd + q, bh), floatArrayOf(-bw, -bd - q, 4f, bw, -bd, bh), floatArrayOf(-bw, bd, 4f, bw, bd + q, bh),
            floatArrayOf(-bw - q - 3, -bd - q - 3, bh - 9, bw + q + 3, -bd - q, bh - 2), floatArrayOf(-bw - q - 3, bd + q, bh - 9, bw + q + 3, bd + q + 3, bh - 2))), floatArrayOf(.12f, .36f, .66f))
        fill = Mesh.floats(Mesh.boxes(listOf(floatArrayOf(-bw, -bd, 0f, bw, bd, 1f))), floatArrayOf(1f, 1f, 1f))
        cone = Mesh.floats(Mesh.cone(17f, 3f, 4f, 62f), floatArrayOf(.95f, .33f, .06f)); coneBase = Mesh.floats(Mesh.boxes(listOf(floatArrayOf(-22f, -22f, 0f, 22f, 22f, 5f))), floatArrayOf(.12f, .12f, .13f))
        ball = Mesh.floats(sphere(), floatArrayOf(1f, 1f, 1f))
        val a = IntArray(2); glGenVertexArrays(2, a, 0); dustVao = a[0]; skyVao = a[1]; glGenBuffers(1, a, 0); dustVbo = a[0]
        glBindVertexArray(dustVao); glBindBuffer(GL_ARRAY_BUFFER, dustVbo); glBufferData(GL_ARRAY_BUFFER, 300 * 12, null, GL_DYNAMIC_DRAW); glEnableVertexAttribArray(0); glVertexAttribPointer(0, 3, GL_FLOAT, false, 12, 0)
        glGenTextures(1, a, 0); smap = a[0]; glBindTexture(GL_TEXTURE_2D, smap); glTexStorage2D(GL_TEXTURE_2D, 1, GL_DEPTH_COMPONENT24, 1536, 1536)
        for ((k, v) in listOf(GL_TEXTURE_MIN_FILTER to GL_LINEAR, GL_TEXTURE_MAG_FILTER to GL_LINEAR, GL_TEXTURE_WRAP_S to GL_CLAMP_TO_EDGE, GL_TEXTURE_WRAP_T to GL_CLAMP_TO_EDGE, GL_TEXTURE_COMPARE_MODE to GL_COMPARE_REF_TO_TEXTURE, GL_TEXTURE_COMPARE_FUNC to GL_LEQUAL)) glTexParameteri(GL_TEXTURE_2D, k, v)
        glGenFramebuffers(1, a, 0); fbo = a[0]; glBindFramebuffer(GL_FRAMEBUFFER, fbo); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, smap, 0); glDrawBuffers(1, intArrayOf(GL_NONE), 0); glReadBuffer(GL_NONE); glBindFramebuffer(GL_FRAMEBUFFER, 0)
        last = 0L
    }
    private fun sphere(): FloatArray { val o = ArrayList<Float>(); val m = 10
        for (i in 0 until m) for (j in 0 until 2 * m) { val c = listOf(i to j, i + 1 to j, i + 1 to j + 1, i to j, i + 1 to j + 1, i to j + 1); for ((a, b) in c) { val th = Math.PI * a / m; val ph = Math.PI * b / m; val x = (sin(th) * cos(ph)).toFloat(); val y = (sin(th) * sin(ph)).toFloat(); val z = cos(th).toFloat(); o += listOf(x, y, z, x, y, z) } }
        return o.toFloatArray() }
    override fun onSurfaceChanged(gl: GL10?, ww: Int, hh: Int) { w = max(1, ww); hPx = max(1, hh) }

    private fun upload() {
        val n = World.N; if (world.dirty1 < world.dirty0) return
        val j0 = max(0, world.dirty0 - 1); val j1 = min(n - 1, world.dirty1 + 1); world.dirty0 = n; world.dirty1 = -1; val h = world.h
        for (j in j0..j1) for (i in 0 until n) {
            val k = j * n + i; val o = k * 7; val dx = h[j * n + min(n - 1, i + 1)] - h[j * n + max(0, i - 1)]; val dy = h[min(n - 1, j + 1) * n + i] - h[max(0, j - 1) * n + i]; val nn = Mat.unit(-dx, -dy, 2 * World.CELL)
            tv[o] = i * World.CELL - World.HALF; tv[o + 1] = j * World.CELL - World.HALF; tv[o + 2] = h[k]; tv[o + 3] = nn[0]; tv[o + 4] = nn[1]; tv[o + 5] = nn[2]; tv[o + 6] = h[k] - world.h0[k]
        }
        val from = j0 * n * 7; val len = (j1 - j0 + 1) * n * 7; glBindBuffer(GL_ARRAY_BUFFER, terrain.vbo); val b = buf(tv.copyOfRange(from, from + len)); glBufferSubData(GL_ARRAY_BUFFER, from * 4, len * 4, b)
    }

    /** Desenha tudo que faz sombra; p = programa ativo, full = com cores. */
    private fun scene(p: Program, full: Boolean, hideCab: Boolean) {
        fun put(m: Mesh, t: Mat, k: Float, kind: Int, gloss: Float) {
            if (full) { p.mat("model", t); p.v3("color", m.color); glUniform1i(p.u("kind"), kind); p.f("gloss", gloss) } else p.mat("m", sunM * t)
            p.f("k", k); glVertexAttrib1f(2, 0f); m.draw()
        }
        val wd = world; val c = wd.chassis(); val t = wd.turret(c); val b = wd.boom(t); val s = wd.stick(b); val bk = wd.bucket(s); val fr = arrayOf(c, t, b, s, bk)
        for (m in parts) if (m.group < 5) { if (!(hideCab && m.group == 1 && kotlin.math.abs(m.color[2] - .21f) < .005f)) put(m, fr[m.group], .01f, 0, if (m.color[0] > .9f) .55f else .35f) }
        else for (i in 0..3) {
            val front = i and 1 == 0; val lft = i < 2; val px = if (front) 48f else -48f; val a = if (lft) wd.wheelL else -wd.wheelR
            put(m, c * Mat.move(px, 0f, 27f) * Mat.rotZ(if (lft) 0f else 180f) * Mat.rotY(a) * Mat.move(-48f, 0f, -27f), .01f, 0, .15f)
        }
        val f = wd.load / World.CAP
        if (f > .03f) put(ball, bk * Mat.move(102f, 0f, 77f - 50f + 10f * f) * Mat.rotY(-18f) * Mat.scale(19f, 20f, 5f + 14f * f), 1f, 3, 0f)
        val bz = wd.height(World.BX, World.BY); put(bin, Mat.move(World.BX, World.BY, bz), 1f, 0, .4f)
        val lv = wd.bin / World.BIN_CAP * (World.BH - 8f); if (lv > .4f) put(fill, Mat.move(World.BX, World.BY, bz + 4f) * Mat.scale(1f, 1f, lv), 1f, 3, 0f)
        for (o in cones) { val m = Mat.move(o[0], o[1], wd.height(o[0], o[1]) - 1f); put(cone, m, 1f, 4, .3f); put(coneBase, m, 1f, 0, .2f) }
        put(terrain, Mat(), 1f, 1, 0f)
    }
    private var sunM = Mat()

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime(); val dt = if (last == 0L) .016f else ((now - last) / 1e9f).coerceIn(.001f, .05f); last = now
        if (resetAsked) { resetAsked = false; world.reset() }
        var left0 = dt; while (left0 > 0f) { val d = min(left0, .0167f); world.step(d, target, left, right); left0 -= d }
        acc += dt; frames++
        if (acc > .25f) { hud.value = Hud((world.load / World.CAP * 100).toInt(), (world.bin / World.BIN_CAP * 100).toInt(), world.trips, (frames / acc).toInt()); acc = 0f; frames = 0 }
        upload()
        val c = floatArrayOf(world.x, world.y, world.z + 60f); sunM = Mat.ortho(620f, 100f, 2600f) * Mat.look(floatArrayOf(c[0] + sunDir[0] * 1300, c[1] + sunDir[1] * 1300, c[2] + sunDir[2] * 1300), c)
        glEnable(GL_DEPTH_TEST); glDepthMask(true); glDisable(GL_BLEND)
        glBindFramebuffer(GL_FRAMEBUFFER, fbo); glViewport(0, 0, 1536, 1536); glClear(GL_DEPTH_BUFFER_BIT); glEnable(GL_POLYGON_OFFSET_FILL); glPolygonOffset(1.6f, 3f); depth.use(); scene(depth, false, false); glDisable(GL_POLYGON_OFFSET_FILL)
        glBindFramebuffer(GL_FRAMEBUFFER, 0); glViewport(0, 0, w, hPx); glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)

        val (a0, e0, d0) = view(); followYaw += (world.yaw - followYaw) * (1f - exp(-dt * 4f)); val fov = if (cam == Cam.CAB) 68f else 46f
        val eye: FloatArray; val at: FloatArray; var up = floatArrayOf(0f, 0f, 1f)
        when (cam) {
            Cam.CAB -> { val t = world.turret(); eye = t.point(-34f, 52f, 168f); at = t.point(190f, 4f - (a0 + 38f) * .8f, 40f - (e0 - 24f) * 1.4f) }
            Cam.TOP -> { eye = floatArrayOf(c[0], c[1], c[2] + d0 * 1.5f); at = c; val r = Math.toRadians(followYaw.toDouble()); up = floatArrayOf(cos(r).toFloat(), sin(r).toFloat(), 0f) }
            else -> { val r = Math.toRadians((a0 + 180f + if (cam == Cam.FOLLOW) followYaw else 0f).toDouble()); val el = Math.toRadians(e0.toDouble()); at = floatArrayOf(c[0], c[1], c[2] + 62f)
                eye = floatArrayOf(at[0] + (cos(r) * cos(el)).toFloat() * d0, at[1] + (sin(r) * cos(el)).toFloat() * d0, at[2] + sin(el).toFloat() * d0); eye[2] = max(eye[2], world.height(eye[0], eye[1]) + 25f) }
        }
        val asp = w.toFloat() / hPx; val v = Mat.look(eye, at, up); val vp = Mat.persp(fov, asp, 12f, 9000f) * v; val ty = tan(Math.toRadians(fov / 2.0)).toFloat()
        main.use(); main.mat("vp", vp); main.mat("sun", sunM); main.v3("eye", eye); main.v3("sunDir", sunDir); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, smap); glUniform1i(main.u("sm"), 0)
        scene(main, true, cam == Cam.CAB); main.mat("model", Mat()); glUniform1i(main.u("kind"), 2); main.f("k", 1f); glVertexAttrib1f(2, 0f); far.draw()
        val m = v.m; sky.use(); sky.v3("r", floatArrayOf(m[0], m[4], m[8])); sky.v3("u", floatArrayOf(m[1], m[5], m[9])); sky.v3("f", floatArrayOf(-m[2], -m[6], -m[10])); sky.v3("sunDir", sunDir); sky.f("tx", ty * asp); sky.f("ty", ty); glBindVertexArray(skyVao); glDepthFunc(GL_LEQUAL); glDrawArrays(GL_TRIANGLES, 0, 3); glDepthFunc(GL_LESS)
        val g = world.grains; if (g.isNotEmpty()) { val n = min(300, g.size); val f = FloatArray(n * 3) { g[it / 3][it % 3] }; glBindBuffer(GL_ARRAY_BUFFER, dustVbo); glBufferSubData(GL_ARRAY_BUFFER, 0, n * 12, buf(f)); dust.use(); dust.mat("vp", vp); dust.f("px", hPx / ty / 2f); glBindVertexArray(dustVao); glDrawArrays(GL_POINTS, 0, n) }
        glBindVertexArray(0)
    }
}
