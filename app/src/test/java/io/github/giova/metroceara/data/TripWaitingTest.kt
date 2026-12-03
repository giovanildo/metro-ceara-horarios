package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Integração em Parangaba, 02/12/2026: o GPS achou a pessoa na plataforma 6 min
 * antes do metrô das 19:04 e o horário dele sumiu da tela.
 */
class TripWaitingTest {

    // Parangaba → Benfica, sentido Chico da Silva, o metrô das 19:04.
    private val stops = listOf(
        TripStop("5", "Parangaba", -3.7758, -38.5639, 1144), // 19:04
        TripStop("6", "Juscelino Kubitscheck", -3.7700, -38.5600, 1146),
        TripStop("7", "Couto Fernandes", -3.7600, -38.5550, 1148),
        TripStop("8", "Porangabussu", -3.7500, -38.5500, 1150),
        TripStop("9", "Padre Cícero", -3.7400, -38.5450, 1151),
        TripStop("10", "Benfica", -3.7350, -38.5400, 1154, underground = true),
    )
    private val plan = TripPlan("1", "Linha Sul", "Chico da Silva", stops)

    @Test
    fun `GPS na plataforma antes do metro, o horario dele continua na tela`() {
        val estimator = TripEstimator(plan)
        // 18:58: o GPS acha a pessoa em Parangaba, 6 min antes do metrô.
        estimator.onLocation(stops[0].lat, stops[0].lon, 8f, 1138.3)
        val progress = estimator.progress(1138.3)
        assertEquals(0, progress.index)
        assertTrue(progress.waiting(plan, 1138.3))
        // Passado o horário (e a folga), o metrô é dado como saído.
        assertFalse(estimator.progress(1144.6).waiting(plan, 1144.6))
    }

    @Test
    fun `ainda na plataforma depois do horario, o metro atrasado ainda vem`() {
        val estimator = TripEstimator(plan)
        estimator.onLocation(stops[0].lat, stops[0].lon, 8f, 1140.0)
        estimator.onLocation(stops[0].lat, stops[0].lon, 8f, 1147.0) // 19:07, ainda lá
        val progress = estimator.progress(1147.0)
        assertTrue("atraso ${progress.delayMinutes}", progress.waiting(plan, 1147.0))
    }

    @Test
    fun `antes de chegar a estacao tambem e espera`() {
        assertTrue(TripEstimator(plan).progress(1130.0).waiting(plan, 1130.0))
    }
}
