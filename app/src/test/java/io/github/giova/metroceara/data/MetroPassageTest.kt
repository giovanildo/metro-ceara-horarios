package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** O que o modo cooperativo mandaria nas viagens gravadas, comparado com a parada vista pelo GPS. */
class MetroPassageTest {

    private fun stop(name: String, t: Int) = TripStop(name, name, 0.0, 0.0, t)
    private fun plan(line: String, vararg stops: TripStop) = TripPlan("1", line, stops.last().name, stops.toList())
    private val sul = plan("Linha Sul", stop("Padre Cícero", 600), stop("Porangabussu", 602), stop("Couto Fernandes", 604))

    @Test
    fun `cada estacao vai uma vez por fonte, e nunca pela tabela`() {
        val c = PassageCollector(sul, "a")
        assertEquals(MetroPassage("a", "Linha Sul", "Couto Fernandes", "Porangabussu", 5, "gps", scheduled = 602), c.collect(1, 5, TripFix.GPS))
        assertNull(c.collect(1, 6, TripFix.GPS))
        assertEquals("wifi", c.collect(1, 7, TripFix.WIFI)?.source)
        assertNull(c.collect(2, 8, TripFix.SCHEDULE))
        assertNull("a origem é a pessoa esperando, não o metrô", c.collect(0, 1, TripFix.GPS))
        assertNull(c.collect(9, 1, TripFix.GPS))
    }

    @Test
    fun `outra linha, simulacao e a ida ate o terminal ficam de fora`() {
        assertNull(PassageCollector(plan("Linha Oeste", stop("Caucaia", 600), stop("Araturi", 605))).collect(1, 1, TripFix.GPS))
        assertNull(PassageCollector(sul.copy(simulated = true)).collect(1, 1, TripFix.GPS))
        val seated = PassageCollector(sul.copy(turnaroundIndex = 1))
        assertNull(seated.collect(1, 1, TripFix.GPS))
        assertEquals("Couto Fernandes", seated.collect(2, 1, TripFix.GPS)?.station)
    }

    @Test
    fun `o codigo muda a cada viagem`() {
        assertTrue(PassageCollector.newCode().matches(Regex("[0-9a-f]{16}")))
        assertNotEquals(PassageCollector.newCode(), PassageCollector.newCode())
    }

    /** Estação → (hora medida − parada real, em minutos), por fonte. */
    private fun replay(file: String): Map<Pair<String, String>, Double> {
        val lines = javaClass.classLoader!!.getResourceAsStream("campo/$file")!!
            .bufferedReader(Charsets.UTF_8).readLines().filter { !it.startsWith("#") }.map { it.split('\t') }
        val under = setOf("Benfica", "São Benedito", "José de Alencar", "Chico da Silva")
        val stops = lines.filter { it[0] == "stop" }
            .map { TripStop(it[1], it[1], it[2].toDouble(), it[3].toDouble(), it[4].toInt(), underground = it[1] in under) }
        val real = lines.filter { it[0] == "real" }.associate { it[1] to it[2].toDouble() }
        val trip = MeasuredTimesTest.table.applyTo(TripPlan("1", "Linha Sul", stops.last().name, stops))
        val collector = PassageCollector(trip, "x")
        val errors = linkedMapOf<Pair<String, String>, Double>()
        val estimator = TripEstimator(trip)
        estimator.onPassage = { index, at, fix ->
            collector.collect(index, (at * 60_000).toLong(), fix)?.let { p ->
                real[p.station]?.let { errors[p.station to p.source] = p.atMillis / 60_000.0 - it }
            }
        }
        for (e in lines.filter { it[0] == "fix" || it[0] == "wifi" }) {
            val t = e[1].toDouble()
            if (e[0] == "wifi") estimator.onWifiStation(e[2], t)
            else estimator.onLocation(e[3].toDouble(), e[4].toDouble(), e[5].toFloat(), t, fromNetwork = e[2] == "network")
            estimator.progress(t)
        }
        return errors
    }

    @Test
    fun `nas viagens gravadas a hora enviada bate com a parada`() {
        val all = listOf(
            "2026-12-18-benfica-carlito.tsv", "2026-12-22-benfica-carlito.tsv",
            "2026-12-23-carlito-jose-de-alencar.tsv", "2026-12-23-padre-cicero-virgilio-pane.tsv",
        ).flatMap { file ->
            val errors = replay(file)
            println("$file: " + errors.entries.joinToString { (k, v) -> "${k.first} ${k.second} %+.0fs".format(v * 60) })
            errors.entries.map { Triple(file, it.key, it.value) }
        }
        val sizes = all.map { abs(it.third) }.sorted()
        val text = "n=${sizes.size} mediana=%.0fs 9 em 10=%.0fs pior=%.0fs".format(
            sizes[sizes.size / 2] * 60, sizes[sizes.size * 9 / 10] * 60, sizes.last() * 60)
        println(text)
        assertTrue(text, sizes.size >= 80)
        assertTrue(text, sizes[sizes.size / 2] < 0.25)
        assertTrue(text, sizes[sizes.size * 9 / 10] < 0.75)
    }
}
