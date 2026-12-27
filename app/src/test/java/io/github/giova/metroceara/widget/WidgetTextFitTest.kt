package io.github.giova.metroceara.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTextFitTest {

    private val normal = WidgetTextFit(15f, 14f, 24f, 28f, 13f)

    private fun total(fit: WidgetTextFit, smallLines: Int = 2) =
        28f + 12f + 1.4f * (fit.station + smallLines * fit.direction + 2 * fit.time)

    @Test
    fun `letra normal fica como sempre foi`() {
        listOf(0, 110, 224).forEach { assertEquals(normal, fitWidgetText(it, note = false) { sp -> sp }) }
    }

    @Test
    fun `letra dobrada cabe na altura e o horario cresce mais que os nomes`() {
        val fit = fitWidgetText(224, note = false) { it * 2 }
        assertTrue("${total(fit)}", total(fit) <= 224.5f)
        assertTrue(fit.time / 24f > fit.station / 15f)
    }

    @Test
    fun `widget baixo ou com aviso nunca fica menor que a letra normal`() {
        listOf(0 to false, 110 to false, 160 to true).forEach { (height, note) ->
            assertEquals(normal, fitWidgetText(height, note) { it * 2 })
        }
    }

    @Test
    fun `o aviso do dia tambem entra na conta`() {
        val fit = fitWidgetText(300, note = true) { it * 2 }
        assertTrue("${total(fit, 4)}", total(fit, 4) + 18f <= 300.5f)
        assertTrue(fit.time > 24f)
    }

    @Test
    fun `widget esticado respeita a letra do celular`() {
        val fit = fitWidgetText(600, note = false) { it * 1.5f }
        assertEquals(36f, fit.time, 0.01f)
    }
}
