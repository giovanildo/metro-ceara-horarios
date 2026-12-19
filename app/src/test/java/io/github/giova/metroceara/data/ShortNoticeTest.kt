package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShortNoticeTest {
    private val sobral = setOf("vlt sobral - linha norte", "vlt sobral - linha sul")
    private fun op(stopped: Set<String>, asUsual: Boolean = true) =
        SpecialOperation("aviso", null, normal = false, stopped = stopped, othersAsUsual = asUsual)

    @Test
    fun `quem está em Fortaleza, ou não se sabe onde, vê uma linha`() {
        val ops = listOf(op(sobral + "vlt cariri"), op(sobral + "vlt cariri"))
        assertEquals("sem VLT em Sobral e no Cariri", ShortNotice.of(ops, setOf("Linha Sul", "Linha Oeste")))
        assertEquals("sem VLT em Sobral e no Cariri", ShortNotice.of(ops, emptySet()))
    }

    @Test
    fun `quem usa a linha parada vê o aviso inteiro`() {
        assertNull(ShortNotice.of(listOf(op(sobral + "vlt cariri")), setOf("VLT Cariri")))
        assertNull(ShortNotice.of(listOf(op(sobral)), setOf("VLT Sobral - Linha Sul")))
    }

    @Test
    fun `operação que muda outras linhas fica inteira`() {
        assertNull(ShortNotice.of(listOf(op(emptySet())), emptySet()))
        assertNull(ShortNotice.of(listOf(op(sobral, asUsual = false)), emptySet()))
        assertNull(ShortNotice.of(listOf(op(setOf("linha oeste"))), emptySet()))
        assertNull(ShortNotice.of(listOf(op(setOf("vlt sobral - linha norte"))), emptySet()))
        assertNull(ShortNotice.of(listOf(op(sobral), op(setOf("vlt cariri"))), emptySet()))
    }
}
