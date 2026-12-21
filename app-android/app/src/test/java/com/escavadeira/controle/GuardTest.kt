package com.escavadeira.controle

import com.escavadeira.controle.proto.Guard
import org.junit.Assert.assertEquals
import org.junit.Test

class GuardTest {
    @Test fun guardaIgualAoFirmware() {
        val l = javaClass.getResource("/guarda.csv")!!.readText().trim().lines(); assertEquals(3000, l.size)
        val dif = l.count { val p = it.split(','); Guard.check(FloatArray(4) { k -> p[k].toFloat() }).ordinal != p[4].trim().toInt() }
        assertEquals("poses diferentes do firmware", 0, dif)
    }
}
