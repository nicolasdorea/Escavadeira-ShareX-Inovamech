package com.escavadeira.controle.proto

import kotlin.math.cos
import kotlin.math.sin

/** Mesma geometria do firmware (mm), para desenhar a maquina em escala real. */
data class P2(val x: Float, val z: Float) { operator fun plus(o: P2) = P2(x + o.x, z + o.z) }

fun rot(p: P2, deg: Float): P2 { val a = Math.toRadians(deg.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat(); return P2(p.x * c + p.z * s, -p.x * s + p.z * c) }

object Arm {
    val A = P2(30f, 94f)
    private val BOOM = P2(75f, 55f)
    private val STICK = P2(0f, -72f)
    val NAMES = listOf("Giro", "Lança", "Braço", "Caçamba")
    val MIN = listOf(-90f, -85f, -130f, -90f)
    val MAX = listOf(90f, 50f, 35f, 90f)
    val PRESETS = listOf("Transporte", "Trabalho", "Cavar", "Carregar", "Despejar", "Alcance")
    data class Frames(val t: P2, val k: P2, val rb: Float, val rs: Float, val rk: Float)
    fun forward(q: List<Float>): Frames { val rb = q[1]; val rs = rb + q[2]; val t = A + rot(BOOM, rb); return Frames(t, t + rot(STICK, rs), rb, rs, rs + q[3]) }
    /** x = distancia do eixo de giro, z = altura do chao, em mm */
    fun teeth(q: List<Float>): P2 { val f = forward(q); return f.k + rot(P2(-33f, -60.7f), f.rk) }
    val boom = listOf(P2(8.5f, -7f), P2(49.4f, 43f), P2(88f, 43f), P2(92f, 47f), P2(92f, 63f), P2(88f, 67f), P2(45f, 67f), P2(36.1f, 61.5f), P2(-5f, 11f), P2(-12f, 3f), P2(-8f, -10f), P2(3f, -13f))
    val stick = listOf(P2(-11f, 5f), P2(-5f, 11f), P2(5f, 11f), P2(11f, 5f), P2(12f, -84f), P2(7f, -89f), P2(-7f, -89f), P2(-12f, -84f))
    val bucket = listOf(P2(-10f, 4f), P2(-5f, 10f), P2(5f, 10f), P2(10f, 4f), P2(12f, -22f), P2(24f, -32f), P2(25f, -44f), P2(15f, -56f), P2(-24f, -60f), P2(-33f, -60.7f), P2(-22f, -57f), P2(-12f, -26f))
    fun place(poly: List<P2>, o: P2, deg: Float) = poly.map { o + rot(it, deg) }
}
