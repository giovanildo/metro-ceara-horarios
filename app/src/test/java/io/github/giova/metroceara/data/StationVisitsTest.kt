package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A segunda olhada (modo alarme) e o metrô percebido só com o app aberto (modo cooperativo). */
class StationVisitsTest {

    private val min = 60_000L
    private val seen = StationVisit("Parangaba", 0)

    @Test
    fun `pergunta na mesma estacao de 1 a 20 minutos depois`() {
        fun asks(gap: Long, station: String = "Parangaba", dismissed: String? = null) =
            SecondLook.asks(seen, station, gap, dismissed, "2026-12-30")
        assertTrue(asks(5 * min))
        assertTrue(asks(20 * min))
        assertFalse("a mesma olhada", asks(30_000))
        assertFalse(asks(21 * min))
        assertFalse(asks(5 * min, station = "Benfica"))
        assertFalse("já disse agora não hoje", asks(5 * min, dismissed = "2026-12-30"))
        assertTrue("o não de ontem não vale", asks(5 * min, dismissed = "2026-12-29"))
        assertFalse(SecondLook.asks(null, "Parangaba", 5 * min, null, "2026-12-30"))
    }

    private val line = listOf("Parangaba", "Juscelino Kubitscheck", "Couto Fernandes", "Porangabussu", "Padre Cícero", "Benfica")
    private var codes = 0
    private fun OpenChain.see(station: String, at: Long) = next(station, at, line) { "c${codes++}" }

    @Test
    fun `duas estacoes num tempo de metro dizem o sentido, e a viagem guarda o codigo`() {
        val start = OpenChain(seen)
        val (same, none) = start.see("Parangaba", 3 * min)
        assertNull("uma estação só pode ser alguém esperando", none)
        val (second, step) = same.see("Couto Fernandes", 7 * min)
        assertEquals(1, step)
        val (third, again) = second.see("Porangabussu", 9 * min)
        assertEquals(1, again)
        assertEquals(second.trip, third.trip)
        val (back, turned) = third.see("Couto Fernandes", 12 * min)
        assertEquals(-1, turned)
        assertNotEquals("outro sentido, outra viagem", third.trip, back.trip)
    }

    // Simulação de 29/12/2026: a rede de Couto Fernandes lida até 20 s depois da saída e a da
    // próxima já no túnel, antes da parada; pela última leitura dava 40 s, e a estação se perdia.
    @Test
    fun `a rede lida depois da saida nao encurta o trecho`() {
        val (at, _) = OpenChain(seen).see("Couto Fernandes", 4 * min)
        val (still, _) = at.see("Couto Fernandes", 4 * min + 45_000)
        val (next, step) = still.see("Porangabussu", 5 * min + 25_000)
        assertEquals(1, step)
        assertEquals(at.trip, next.trip)
    }

    @Test
    fun `tempo impossivel, tempo demais ou estacao de outra linha recomeca`() {
        val start = OpenChain(seen)
        for ((station, at) in listOf("Benfica" to 2 * min, "Couto Fernandes" to 29 * min, "Montese" to 4 * min)) {
            val (next, step) = start.see(station, at)
            assertNull(station, step)
            assertNull(next.trip)
            assertEquals(station, next.last.station)
        }
    }
}
