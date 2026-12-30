package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** O aviso de descer: a estação certa, e a hora certa nas viagens gravadas. */
class TripAlertTest {

    private fun line(vararg times: Int) = times.mapIndexed { i, t -> TripStop("$i", "Estação $i", -3.80 + i * 0.01, -38.5, t) }
    private fun plan(stops: List<TripStop>, turn: Int = -1) =
        TripAlert.applyTo(TripPlan("1", "Linha Sul", "Chico da Silva", stops, turnaroundIndex = turn), stations = 2, minutes = 4)

    @Test
    fun `aviso duas estacoes antes quando elas estao espacadas`() {
        // 2 estações antes = 614; 4 min antes = 614: as duas regras dão a mesma.
        assertEquals(7, plan(line(600, 602, 604, 606, 608, 610, 612, 614, 616, 618)).alertIndex)
    }

    @Test
    fun `no tunel as estacoes coladas fazem a margem em minutos valer`() {
        // As três últimas a 1 min uma da outra: 2 estações antes daria só 2 min.
        assertEquals(5, plan(line(600, 603, 606, 609, 612, 615, 618, 619, 620, 621)).alertIndex)
    }

    @Test
    fun `trecho curto nunca avisa na partida`() {
        assertEquals(1, plan(line(600, 602, 604)).alertIndex)
        assertEquals(1, plan(line(600, 610)).alertIndex)
    }

    @Test
    fun `indo sentado pelo terminal, so avisa depois de voltar dele`() {
        // Vai uma estação até o terminal, volta e desce logo na seguinte.
        val p = plan(line(600, 604, 610, 614), turn = 1)
        assertEquals(2, p.alertIndex)
    }

    private fun progress(index: Int, delay: Double = 0.0) = TripProgress(index, TripFix.GPS, delay, 0.0)

    @Test
    fun `descendo ja na proxima estacao, avisa na metade do caminho`() {
        val p = plan(line(600, 604))
        assertFalse(TripAlert.due(p, progress(-1), 603.0)) // ainda não chegou à estação
        assertFalse(TripAlert.due(p, progress(0), 601.9))
        assertTrue(TripAlert.due(p, progress(0), 602.0))
        // O metrô atrasado leva o aviso junto.
        assertFalse(TripAlert.due(p, progress(0, delay = 3.0), 604.9))
        assertTrue(TripAlert.due(p, progress(0, delay = 3.0), 605.0))
        assertTrue(TripAlert.due(p, progress(1), 601.0))
    }

    @Test
    fun `esperando o metro atrasado na estacao, o aviso nao toca`() {
        val p = plan(line(600, 604))
        val estimator = TripEstimator(p)
        var now = 598.0
        while (now < 612.0) {
            estimator.onLocation(p.origin.lat, p.origin.lon, 10f, now)
            assertFalse("$now", TripAlert.due(p, estimator.progress(now), now))
            now += 5.0 / 60
        }
    }

    // ------------------------------------------------ viagens gravadas ----

    private class Trip(val alert: Double, val realAlert: Double?, val end: Double, val seen: Boolean, val realEnd: Double?, val measured: List<String>)

    /**
     * Passa a viagem gravada como o serviço faz: avisa, segue até ver o metrô na estação de
     * descer e termina. [killedAt]: o Android fecha o app nesse minuto, e a pessoa o reabre
     * 3 min depois. [blind]: nenhuma leitura chega.
     */
    private fun replay(file: String, killedAt: Double? = null, blind: Boolean = false): Trip {
        val lines = javaClass.classLoader!!.getResourceAsStream("campo/$file")!!
            .bufferedReader(Charsets.UTF_8).readLines().filter { !it.startsWith("#") }.map { it.split('\t') }
        val under = setOf("Benfica", "São Benedito", "José de Alencar", "Chico da Silva")
        val stops = lines.filter { it[0] == "stop" }
            .map { TripStop(it[1], it[1], it[2].toDouble(), it[3].toDouble(), it[4].toInt(), underground = it[1] in under) }
        val real = lines.filter { it[0] == "real" }.associate { it[1] to it[2].toDouble() }
        val p = plan(MeasuredTimesTest.table.applyTo(TripPlan("1", "Linha Sul", stops.last().name, stops)).stops)
        val measured = mutableListOf<String>()
        fun estimator() = TripEstimator(p).apply { onPassage = { i, _, _ -> measured += stops[i].name } }
        var estimator = estimator()
        val events = if (blind) emptyList() else lines.filter { it[0] == "fix" || it[0] == "wifi" }
        var next = 0
        var now = stops.first().scheduled - 2.0
        var alert: Double? = null
        var seen: Double? = null
        var limit = 0.0
        var killed = false
        while (true) {
            if (!killed && killedAt != null && now >= killedAt) {
                val last = estimator.progress(now)
                killed = true
                now += 3.0
                next = events.indexOfFirst { it[1].toDouble() > now }
                estimator = estimator().apply { resumeFrom(last.index, last.delayMinutes) }
            }
            while (next < events.size && events[next][1].toDouble() <= now) {
                val e = events[next++]
                val t = e[1].toDouble()
                if (e[0] == "wifi") estimator.onWifiStation(e[2], t)
                else estimator.onLocation(e[3].toDouble(), e[4].toDouble(), e[5].toFloat(), t, fromNetwork = e[2] == "network")
            }
            val progress = estimator.progress(now)
            if (alert == null && TripAlert.due(p, progress, now)) {
                alert = now
                limit = maxOf(progress.arrivalMinutes, now) + TripAlert.UNSEEN_MINUTES
            }
            if (seen == null && TripAlert.seenArriving(p, progress)) seen = now
            if (seen?.let { now - it >= TripAlert.STOP_MINUTES } ?: (alert != null && now >= limit)) {
                return Trip(alert!!, real[stops[p.alertIndex].name], now, seen != null, real[stops.last().name], measured.distinct())
            }
            now += 5.0 / 60
        }
    }

    private val files = listOf(
        "2026-12-18-benfica-carlito.tsv", "2026-12-22-benfica-carlito.tsv",
        "2026-12-23-carlito-jose-de-alencar.tsv", "2026-12-23-padre-cicero-virgilio-pane.tsv",
    )

    @Test
    fun `nas viagens gravadas o aviso sai na estacao certa e a viagem acaba na chegada`() {
        for (file in files) {
            val r = replay(file)
            println("$file: aviso %+.1f min da parada na estação do aviso; fim %s min da chegada; mediu ${r.measured.size}"
                .format(r.alert - r.realAlert!!, r.realEnd?.let { "%+.1f".format(r.end - it) }))
            // Um pouco antes pode; depois, não: a pessoa precisa de tempo para descer.
            assertTrue("$file: ${r.alert - r.realAlert}", r.alert - r.realAlert in -2.5..0.5)
            assertTrue("$file: não viu a chegada", r.seen)
            r.realEnd?.let { assertTrue("$file: ${r.end - it}", r.end - it in 0.0..3.0) }
        }
    }

    @Test
    fun `fechado no caminho e aberto de novo, a viagem continua`() {
        for (file in files) {
            val whole = replay(file)
            val r = replay(file, killedAt = whole.alert - 12.0)
            println("$file reaberta: aviso %+.1f".format(r.alert - r.realAlert!!))
            assertTrue("$file: ${r.alert - r.realAlert}", r.alert - r.realAlert in -2.5..0.5)
            assertTrue(r.seen)
        }
    }

    @Test
    fun `sem nenhuma leitura, avisa pela tabela e nao fica ligado`() {
        val r = replay(files[1], blind = true)
        assertFalse(r.seen)
        assertTrue(r.end - r.alert <= TripAlert.UNSEEN_MINUTES + 8)
    }

    // -------------------------------------------------- viagem guardada ----

    @Test
    fun `a viagem guardada so grava de novo quando muda, e vence`() {
        val saved = SavedTrip(plan(line(600, 602, 604, 606)), index = 1, delayMinutes = 2.5, alerted = false, fireAt = 1_000_000, arrivalAt = 2_000_000)
        assertFalse(saved.copy(fireAt = 1_010_000, arrivalAt = 2_010_000).differsFrom(saved))
        assertTrue(saved.copy(fireAt = 1_030_000).differsFrom(saved))
        assertTrue(saved.copy(fireAt = null).differsFrom(saved))
        assertTrue(saved.isRunning(2_000_000, 30))
        assertFalse(saved.isRunning(2_000_000 + 31 * 60_000L, 30))
    }
}
