package io.github.giova.metroceara.data

import io.github.giova.metroceara.data.DelayNote.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** As regras de credibilidade do atraso na tela inicial: na dúvida, fica só a tabela. */
class DelayNotesTest {

    private val stops = listOf("Raquel De Queiroz", "Mondubim", "Manoel Sátiro", "Parangaba", "Benfica", "Chico Da Silva")
        .mapIndexed { i, name -> Stop("s$i", name, i) }
    /** Um metrô a cada 18 min; a hora em Parangaba (s3) dá nome à viagem: 07:06, 07:24, 07:42. */
    private val offsets = listOf(-16, -6, -4, 0, 10, 16)
    private val runs = listOf(7 * 60 + 6, 7 * 60 + 24, 7 * 60 + 42)

    private fun trips(from: String, to: String) = runs.map { LegTrip("$it", 1, it + offsets[from.drop(1).toInt()], it + offsets[to.drop(1).toInt()]) }

    /** 30/12/2026 em Fortaleza. */
    private fun at(hour: Int, minute: Int, second: Int = 0) = 1798599600000L + ((hour * 60 + minute) * 60 + second) * 1000L

    private fun seen(stop: Int, run: Int, delay: Int, sure: Boolean = true, second: Int = 20): LivePassage {
        val scheduled = run + offsets[stop]
        return LivePassage("linha sul", "chico da silva", DelayNotes.key(stops[stop].name), at(0, scheduled + delay, second), scheduled, sure)
    }

    private fun note(now: Long, next: Int?, vararg passages: LivePassage) =
        DelayNotes.of(passages.toList(), "Linha Sul", "Chico Da Silva", stops, "s3", next, now, ::trips)

    private val r0724 = 7 * 60 + 24
    private val r0742 = 7 * 60 + 42

    @Test
    fun `atrasado, adiantado e no horario`() {
        val late = note(at(7, 15), r0724, seen(0, r0724, 6))!!
        assertEquals(listOf<Any>(Kind.LATE, 6, "Raquel De Queiroz", 7 * 60 + 14, 7 * 60 + 8, r0724), listOf(late.kind, late.delay, late.station, late.passedAt, late.scheduledThere, late.scheduledHere))
        assertEquals(Kind.EARLY to -3, note(at(7, 16), r0724, seen(1, r0724, -3))!!.let { it.kind to it.delay })
        // "sai em X min" só some quando ele se adiantou: para o atrasado, sair na hora da tabela é o seguro.
        assertFalse(late.hidesCountdown)
        assertTrue(note(at(7, 16), r0724, seen(1, r0724, -3))!!.hidesCountdown)
        assertFalse(note(at(7, 20), r0724, seen(1, r0724, 0))!!.hidesCountdown)
        assertEquals(listOf(Kind.ON_TIME, Kind.ON_TIME, Kind.LATE), listOf(-1, 1, 2).map { note(at(7, 20), r0724, seen(1, r0724, it))!!.kind })
    }

    @Test
    fun `sem medida, de outro metro, sentido ou linha, nada`() {
        assertNull(note(at(7, 15), r0724))
        assertNull("o das 07:42", note(at(7, 27), r0724, seen(0, r0742, 0)))
        assertNull(note(at(7, 15), r0724, seen(0, r0724, 6).copy(headsign = "carlito benevides")))
        assertNull(note(at(7, 15), r0724, seen(0, r0724, 6).copy(line = "linha oeste")))
        assertNull("a grade não tem esse metrô", note(at(7, 15), r0724, seen(0, r0724, 6).let { it.copy(scheduled = it.scheduled + 1) }))
        assertNull(note(at(7, 15), r0724, seen(0, r0724, 6).copy(station = "pici")))
    }

    @Test
    fun `na duvida nao mostra`() {
        assertNull("não conferida", note(at(7, 15), r0724, seen(0, r0724, 6, sure = false)))
        assertNull("nem adiantado", note(at(7, 16), r0724, seen(1, r0724, -3, sure = false)))
        assertNull("atrasado velho", note(at(7, 21), r0724, seen(0, r0724, 6)))
        assertEquals("no horário vale mais tempo", Kind.ON_TIME, note(at(7, 15), r0724, seen(0, r0724, 0))!!.kind)
        assertNull("velho", note(at(7, 19), r0724, seen(0, r0724, 0)))
        assertNull("grande demais para um só", note(at(7, 18), r0724, seen(0, r0724, 9)))
        assertNull(note(at(7, 16), r0724, seen(1, r0724, -9)))
    }

    @Test
    fun `dois celulares no mesmo metro`() {
        assertEquals("um confirma o outro", 5, note(at(7, 24), r0724, seen(0, r0724, 6, sure = false), seen(1, r0724, 5, sure = false))!!.delay)
        assertEquals(12, note(at(7, 21), r0724, seen(0, r0724, 12), seen(0, r0724, 12))!!.delay)
        assertNull("discordam", note(at(7, 21), r0724, seen(1, r0724, 1), seen(0, r0724, 6)))
        assertNull("nem dois convencem", note(at(7, 25), r0724, seen(0, r0724, 16), seen(0, r0724, 16)))
    }

    @Test
    fun `a hora passou e o metro ainda vem`() {
        // 07:27, a tela já mostra o das 07:42; o das 07:24 passou em Manoel Sátiro às 07:26.
        val coming = note(at(7, 27), r0742, seen(2, r0724, 6))!!
        assertEquals(listOf<Any>(Kind.STILL_COMING, 6, r0724), listOf(coming.kind, coming.delay, coming.scheduledHere))
        assertEquals("o último do dia também", Kind.STILL_COMING, note(at(7, 27), null, seen(2, r0724, 6))!!.kind)
        assertEquals(Kind.STILL_COMING, note(at(7, 31), r0742, seen(2, r0724, 6))!!.kind)
        assertNull("já devia ter chegado", note(at(7, 32), r0742, seen(2, r0724, 6)))
        assertNull("já chegou", note(at(7, 31), r0742, seen(3, r0724, 6)))
        assertTrue("parado aqui neste minuto", note(at(7, 30, 40), r0742, seen(3, r0724, 6))!!.stoppedHere)
        assertFalse(coming.stoppedHere)
        assertNull("já passou daqui", note(at(7, 41), r0742, seen(4, r0724, 6)))
        assertNull("no horário: chegou", note(at(7, 25), r0742, seen(2, r0724, 0)))
        assertEquals("vem antes do da tabela", r0724, note(at(7, 27), r0742, seen(0, r0742, 0), seen(2, r0724, 6))!!.scheduledHere)
    }

    @Test
    fun `adiantado que ja passou pela estacao`() {
        val stopped = note(at(7, 21, 40), r0724, seen(3, r0724, -3))!!
        assertEquals("ainda parado aqui", Kind.EARLY to true, stopped.kind to stopped.stoppedHere)
        val passed = note(at(7, 22), r0724, seen(3, r0724, -3))!!
        assertEquals(Kind.PASSED to true, passed.kind to passed.here)
        assertFalse(passed.stoppedHere)
        val ahead = stops.indexOfFirst { it.name == "Benfica" }
        val gone = note(at(7, 24), r0724, seen(ahead, r0724, -11))
        assertNull("11 min é demais para um só", gone)
        assertNull("depois da hora, a tela já mudou", note(at(7, 25), r0742, seen(3, r0724, -3)))
    }

    @Test
    fun `adiantado e sem medida nova pode ja ter passado`() {
        // Mondubim às 07:15 (07:18 na tabela): chegaria a Parangaba às 07:21.
        assertEquals(listOf(false, true, true), listOf(20, 21, 24).map { note(at(7, it), r0724, seen(1, r0724, -3))!!.maybeGone })
        assertFalse(note(at(7, 24), r0724, seen(1, r0724, 0))!!.maybeGone)
    }

    @Test
    fun `desconfia do relogio e casa os nomes com os do servidor`() {
        assertTrue(DelayNotes.sameClock(1_000_000, 1_010_000))
        assertFalse(DelayNotes.sameClock(1_000_000, 1_100_000))
        assertEquals("francisco alves marinho", DelayNotes.key("Jereissati"))
        assertEquals("maracanau", DelayNotes.key("Maracanaú"))
    }
}
