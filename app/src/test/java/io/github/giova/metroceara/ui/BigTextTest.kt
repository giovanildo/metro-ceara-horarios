package io.github.giova.metroceara.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BigTextTest {

    @Test
    fun `no celular comum o horario so desce com a letra bem grande`() {
        listOf(0.85f, 1f, 1.15f, 1.3f).forEach { assertFalse("$it", isBigText(it, 411)) }
        listOf(1.5f, 1.8f, 2f).forEach { assertTrue("$it", isBigText(it, 411)) }
    }

    @Test
    fun `em tela estreita desce antes, mas nunca com a letra normal`() {
        assertTrue(isBigText(1.3f, 360))
        listOf(240, 320, 360).forEach { assertFalse("$it", isBigText(1f, it)) }
    }

    @Test
    fun `a letra da barra de baixo para em 130 por cento`() {
        assertEquals(1f, tabFontScale(1f, 411), 0f)
        assertEquals(1.3f, tabFontScale(1.3f, 411), 0f)
        assertEquals(1.3f, tabFontScale(2f, 411), 0f)
        assertEquals(1.3f, tabFontScale(2f, 800), 0f)
        assertEquals(1f, tabFontScale(2f, 300), 0f)
        // Quem usa letra pequena continua com ela.
        assertEquals(0.85f, tabFontScale(0.85f, 411), 0f)
    }
}
