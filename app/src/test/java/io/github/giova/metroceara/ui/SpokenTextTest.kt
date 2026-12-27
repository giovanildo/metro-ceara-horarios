package io.github.giova.metroceara.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenTextTest {

    @Test
    fun `a seta vira para`() {
        assertEquals("Parangaba para Caucaia", spokenArrows("Parangaba → Caucaia"))
        assertEquals("Benfica", spokenArrows("Benfica"))
    }

    @Test
    fun `os dias curtos viram a palavra inteira`() {
        assertEquals("segunda a sexta", spokenDays("seg a sex"))
        assertEquals("segunda, quarta, sábado", spokenDays("seg, qua, sáb"))
        assertEquals("Amanhã, terça 29/12", spokenDays("Amanhã, ter 29/12"))
        assertEquals("domingo", spokenDays("dom"))
    }

    @Test
    fun `nao mexe dentro das outras palavras`() {
        listOf("segunda (28/12)", "Terminal", "sexta", "hoje", "amanhã", "Quixadá, quiosque", "terça").forEach { assertEquals(it, spokenDays(it)) }
    }
}
