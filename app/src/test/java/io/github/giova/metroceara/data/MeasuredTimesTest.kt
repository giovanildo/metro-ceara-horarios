package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * Os tempos medidos entre as estações no modo viagem (29/12/2026). A tabela é a do
 * regras.json que vai no app. As viagens de dezembro vieram do app Coleta de Dados:
 * linhas "stop" (grade), "real" (parada vista pelo GPS), "fix" e "wifi".
 */
class MeasuredTimesTest {


    private fun stop(name: String, t: Int, under: Boolean = false) = TripStop(name, name, 0.0, 0.0, t, under)
    private fun plan(line: String, vararg stops: TripStop) = TripPlan("1", line, stops.last().name, stops.toList())

    @Test
    fun `a tabela cobre a superficie da Linha Sul nos dois sentidos e so ela`() {
        val names = listOf(
            "Carlito Benevides", "Francisco Alves Marinho (Jereissati)", "Maracanaú", "Virgílio Távora",
            "Raquel de Queiroz", "Alto Alegre", "Aracapé", "Conjunto Esperança", "Mondubim", "Manoel Sátiro",
            "Vila Pery", "Parangaba", "Juscelino Kubitscheck", "Couto Fernandes", "Porangabussu", "Padre Cícero",
        )
        for (path in listOf(names, names.reversed())) {
            // Na grade, 9 min por trecho: o que não vier da tabela aparece na hora.
            val p = table.applyTo(plan("Linha Sul", *path.mapIndexed { i, n -> stop(n, 600 + 9 * i) }.toTypedArray()))
            p.stops.zipWithNext { a, b -> assertTrue("${a.name} > ${b.name}", b.expected - a.expected < 3.0) }
            assertTrue(p.stops.all { it.timing != null })
        }
        val vlt = plan("Linha Nordeste", stop("Parangaba - NE", 600), stop("Montese", 603))
        assertSame(vlt, table.applyTo(vlt))
    }

    @Test
    fun `o tunel segue pela grade a partir da ultima estacao medida`() {
        val p = table.applyTo(plan("Linha Sul", stop("Porangabussu", 600), stop("Padre Cícero", 601),
            stop("Benfica", 604, true), stop("São Benedito", 606, true)))
        assertEquals(601.47, p.stops[1].expected, 0.001)
        assertEquals(3.0, p.stops[2].expected - p.stops[1].expected, 0.001)
        assertEquals(2.0, p.stops[3].expected - p.stops[2].expected, 0.001)
        assertNull(p.stops[2].timing)
    }

    @Test
    fun `sentado pelo terminal, a volta sai no horario da grade`() {
        val p = table.applyTo(plan("Linha Sul", stop("Raquel de Queiroz", 600), stop("Virgílio Távora", 602),
            stop("Maracanaú", 604), stop("Jereissati", 606), stop("Carlito Benevides", 608),
            stop("Carlito Benevides", 614), stop("Jereissati", 615)).copy(turnaroundIndex = 4))
        assertEquals(614.0, p.stops[5].expected, 0.0)
        assertEquals(615.48, p.stops[6].expected, 0.001)
    }

    @Test
    fun `simulacao segue a tabela de horarios`() {
        val p = plan("Linha Sul", stop("Alto Alegre", 600), stop("Raquel de Queiroz", 604)).copy(simulated = true)
        assertSame(p, table.applyTo(p))
    }

    @Test
    fun `a tabela do app e valida e um valor absurdo e recusado`() {
        assertEquals("15 trechos em cada sentido", 30, line.segments.size)
        assertTrue(MeasuredTimes.valid(line))
        assertFalse(MeasuredTimes.valid(MeasuredTimes.Line(mapOf("A > B" to 190.0), 30.0, 8.0)))
        assertFalse(MeasuredTimes.valid(MeasuredTimes.Line(mapOf("A > B" to 1.9), 300.0, 8.0)))
        assertFalse(MeasuredTimes.valid(MeasuredTimes.Line(emptyMap(), 30.0, 8.0)))
    }

    @Test
    fun `o GPS mede a parada, nao a entrada no raio`() {
        val timing = StopTiming(gpsLeadSeconds = 30.0, wifiLeadSeconds = 8.0)
        assertEquals(0.5, timing.gpsLeadMinutes(300.0), 0.001)
        assertEquals(0.25, timing.gpsLeadMinutes(75.0), 0.001)
        assertEquals(0.0, timing.gpsLeadMinutes(0.0), 0.0)
    }

    // ------------------------------------------------- viagens gravadas --

    private class Run(val far: List<Double>, val near: List<Double>, val reached: Map<String, Double>, val real: Map<String, Double>)

    /**
     * Repassa a viagem ao estimador do app e compara a hora prevista de cada estação com a
     * real. [after]: só as previsões feitas depois dessa estação.
     */
    private fun run(file: String, measured: Boolean, after: String? = null): Run {
        val lines = javaClass.classLoader!!.getResourceAsStream("campo/$file")!!
            .bufferedReader(Charsets.UTF_8).readLines().filter { !it.startsWith("#") }.map { it.split('\t') }
        val under = setOf("Benfica", "São Benedito", "José de Alencar", "Chico da Silva")
        val stops = lines.filter { it[0] == "stop" }
            .map { TripStop(it[1], it[1], it[2].toDouble(), it[3].toDouble(), it[4].toInt(), underground = it[1] in under) }
        val real = lines.filter { it[0] == "real" }.associate { it[1] to it[2].toDouble() }
        val base = TripPlan("1", "Linha Sul", stops.last().name, stops)
        val plan = if (measured) table.applyTo(base) else base
        val estimator = TripEstimator(plan)
        val reached = mutableMapOf<String, Double>()
        val far = mutableListOf<Double>()
        val near = mutableListOf<Double>()
        fun tick(now: Double) {
            val progress = estimator.progress(now)
            val here = plan.stops.getOrNull(progress.index) ?: return
            if (here.name in reached) return
            for (i in 0..progress.index) reached.putIfAbsent(plan.stops[i].name, now)
            if (progress.index <= plan.stops.indexOfFirst { it.name == after }.coerceAtLeast(0)) return
            for (j in progress.index + 1..plan.stops.lastIndex) {
                val at = real[plan.stops[j].name] ?: continue
                (if (j - progress.index >= 5) far else near) += plan.stops[j].expected + progress.delayMinutes - at
            }
        }
        val events = lines.filter { it[0] == "fix" || it[0] == "wifi" }
        var clock = events.first()[1].toDouble()
        for (e in events) {
            val t = e[1].toDouble()
            while (clock + 0.25 < t) { clock += 0.25; tick(clock) }
            if (e[0] == "wifi") estimator.onWifiStation(e[2], t)
            else estimator.onLocation(e[3].toDouble(), e[4].toDouble(), e[5].toFloat(), t, fromNetwork = e[2] == "network")
            tick(t)
        }
        return Run(far, near, reached, real)
    }

    private fun List<Double>.mean() = map(::abs).average()
    private fun List<Double>.big() = count { abs(it) > 2 }

    @Test
    fun `nas viagens gravadas a previsao melhora e a troca de estacao fica igual`() {
        // 23/12 à noite: pane de 4 min em Porangabussu. O que se previu antes dela não conta: a
        // tabela não adivinha pane, e a folga da grade só parece acertar ali. Mesmo depois dela, a
        // previsão de longe só empata (0,71 e 0,74 min): basta não piorar mais que 0,1.
        for ((file, after) in listOf(
            "2026-12-18-benfica-carlito.tsv" to null, "2026-12-22-benfica-carlito.tsv" to null,
            "2026-12-23-carlito-jose-de-alencar.tsv" to null,
            "2026-12-23-padre-cicero-virgilio-pane.tsv" to "Porangabussu",
        )) {
            val old = run(file, measured = false, after)
            val new = run(file, measured = true, after)
            val log = "$file longe %.2f → %.2f min, >2 min %d → %d de %d; perto %.2f → %.2f".format(
                old.far.mean(), new.far.mean(), old.far.big(), new.far.big(), new.far.size, old.near.mean(), new.near.mean())
            println(log)
            // A troca de estação na tela continua na mesma hora: só muda a previsão.
            assertEquals(log, old.reached, new.reached)
            assertTrue(log, new.far.mean() < old.far.mean() + if (after == null) 0.0 else 0.1)
            assertTrue(log, new.far.big() <= old.far.big())
            assertTrue(log, new.near.mean() < old.near.mean())
        }
    }

    companion object {
        /** A tabela que vai no app (sem o leitor de JSON do Android, que não roda aqui). */
        private val line = File("src/main/assets/regras.json").readText().substringAfter("\"tempos_medidos\"").let { block ->
            fun number(key: String) = Regex("\"$key\": (-?[0-9.]+)").find(block)!!.groupValues[1].toDouble()
            fun pairs(text: String) = Regex("\"([^\"]+ > [^\"]+)\": (-?[0-9.]+)").findAll(text)
                .associate { it.groupValues[1] to it.groupValues[2].toDouble() }
            MeasuredTimes.Line(
                segments = pairs(block.substringAfter("\"trechos_min\"").substringBefore("}")),
                gpsLeadSeconds = number("gps_antes_s"),
                wifiLeadSeconds = number("wifi_antes_s"),
                wifiExceptions = pairs(block.substringAfter("\"wifi_antes_excecoes_s\"").substringBefore("}")),
            )
        }
        /** Usada também pelo [MetroPassageTest]. */
        val table = MeasuredTimes(mapOf("linha sul" to line))
    }
}
