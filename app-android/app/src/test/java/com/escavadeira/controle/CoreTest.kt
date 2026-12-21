package com.escavadeira.controle

import com.escavadeira.controle.proto.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class CoreTest {
    @Test fun telemetria() {
        val t = (Parser.parse("T,12345,1,34,2,7650,-450,-200,-350,125,80,-80,3") as Msg.Tel).t
        assertEquals(RobotState.ARMED, t.state); assertTrue(t.blocked && t.moving && !t.playing); assertEquals(Hit.WHEEL, t.hit)
        assertEquals(listOf(-45f, -20f, -35f, 12.5f), t.q); assertEquals(7650, t.batteryMv); assertEquals(3, t.recPoints); assertEquals(66, t.batteryPct)
    }
    @Test fun lixoNaoDerruba() {
        val r = Random(5)
        repeat(50_000) { Parser.parse(String(CharArray(r.nextInt(80)) { r.nextInt(32, 127).toChar() })) }
        for (s in listOf("", ",", "T", "T,1", "C,x", "R,SLOT", "R,SLOT,a,b", "O,", "K,", "I")) Parser.parse(s)
        assertTrue(Parser.parse("T,1,9,0,0,0,0,0,0,0,0,0,0") is Msg.Unknown)
    }
    @Test fun mensagens() {
        assertEquals(Msg.Info("1.0.0", "Escavadeira"), Parser.parse("I,ESCAV,1.0.0,Escavadeira,6")); assertEquals(Msg.Boot, Parser.parse("I,BOOT,1.0.0"))
        assertEquals(Msg.Slot(1, 3), Parser.parse("R,SLOT,1,3")); assertEquals(Msg.Config("trim4", "-20"), Parser.parse("C,trim4,-20"))
        assertEquals("Movimento bloqueado: ia bater em lança", (Parser.parse("Z,BLOQ,lanca") as Msg.Err).text)
    }
    @Test fun montaLinhas() {
        val out = ArrayList<String>(); val a = LineAssembler(); val full = "T,1,0,0,0,8000,0,0,0,0,0,0,0\nK,U\r\n".toByteArray()
        full.toList().chunked(7).forEach { a.feed(it.toByteArray()) { l -> out += l } }
        assertEquals(listOf("T,1,0,0,0,8000,0,0,0,0,0,0,0", "K,U"), out)
        out.clear(); a.feed(("x".repeat(999) + "\nK,M\n").toByteArray()) { out += it }; assertEquals(listOf("K,M"), out)
    }
    @Test fun comandosCabemEmUmaLinha() {
        for (s in listOf(Proto.drive(-1f, 1f), Proto.jog(-1f, -1f, -1f, -1f), Proto.absolute(floatArrayOf(-90f, -85f, -130f, -90f)), Proto.set("nome", "x".repeat(16)))) assertTrue(s.length <= 62)
        assertEquals("D,100,-100", Proto.drive(5f, -5f)); assertEquals("A,0,-200,-350,125", Proto.absolute(floatArrayOf(0f, -20f, -35f, 12.5f)))
    }
    @Test fun direcionais() {
        fun m(s: Sticks, p: Pattern = Pattern.ISO, mode: Mode = Mode.DIG) = Mixer.mix(s, mode, p, .4f)
        assertTrue("puxar o manche direito sobe a lanca", m(Sticks(ry = -1f)).boom < -.99f)
        assertTrue("direito p/ esquerda fecha a cacamba", m(Sticks(rx = -1f)).bucket > .99f)
        assertTrue("puxar o esquerdo recolhe o braco", m(Sticks(ly = -1f)).stick > .99f)
        assertTrue("esquerdo p/ direita gira p/ direita", m(Sticks(lx = 1f)).slew < -.99f)
        assertTrue("SAE: puxar o esquerdo sobe a lanca", m(Sticks(ly = -1f), Pattern.SAE).boom < -.99f)
        val d = m(Sticks(lx = .05f, ly = 1f), mode = Mode.DRIVE); assertEquals(1f, d.throttle, 1e-6f); assertEquals(0f, d.turn, 0f); assertTrue(d.jogZero)
        assertEquals(0f, Mixer.shape(.07f, .4f), 0f); assertTrue(Mixer.shape(.5f, .4f) < .5f)
    }
    @Test fun cinematicaIgualAoCad() {
        val p = Arm.teeth(listOf(0f, -20f, -35f, -20f)); assertEquals(82.5f, p.z, .1f); assertEquals(190.7f, p.x, .1f)
        val n = Arm.forward(listOf(0f, 0f, 0f, 0f)); assertEquals(105f, n.t.x, .01f); assertEquals(149f, n.t.z, .01f); assertEquals(77f, n.k.z, .01f)
    }
}
