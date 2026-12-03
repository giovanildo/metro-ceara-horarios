package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Viagens de 02/12/2026 (versão de teste): as estações reconhecidas pelo Wi-Fi do
 * Metrofor.
 */
class TripWifiTest {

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
    fun `Wi-Fi da estacao poe o metro nela e mede o atraso`() {
        val estimator = TripEstimator(plan)
        estimator.onLocation(stops[0].lat, stops[0].lon, 8f, 1143.0)
        // Couto Fernandes pelo Wi-Fi às 19:12:15 (grade 19:08): 4 min de atraso.
        estimator.onWifiStation("Couto Fernandes", 1152.25)
        val progress = estimator.progress(1152.25)
        assertEquals(2, progress.index)
        assertEquals(TripFix.WIFI, progress.fix)
        assertEquals(4.0, progress.delayMinutes, 0.01)
        assertNull(progress.gpsSilentMinutes)
    }

    @Test
    fun `metro adiantado a noite, o Wi-Fi poe a viagem na frente da grade`() {
        val estimator = TripEstimator(plan)
        // Começou já no metrô, sem GPS; Porangabussu pelo Wi-Fi 3 min antes da grade.
        estimator.onWifiStation("Porangabussu", 1147.25)
        val progress = estimator.progress(1147.25)
        assertEquals(3, progress.index)
        assertEquals(-3.0, progress.delayMinutes, 0.01)
        assertEquals(stops.last().scheduled - 3.0, progress.arrivalMinutes, 0.01)
    }

    @Test
    fun `Wi-Fi nunca volta estacao nem pula longe demais`() {
        val estimator = TripEstimator(plan)
        estimator.onWifiStation("Couto Fernandes", 1148.25)
        estimator.onWifiStation("Parangaba", 1148.5) // rede que ainda chega de trás
        assertEquals(2, estimator.progress(1148.5).index)
        val far = TripEstimator(plan)
        far.onWifiStation("Parangaba", 1144.25)
        far.onWifiStation("Benfica", 1145.0) // 5 estações adiante: não confia
        assertEquals(0, far.progress(1145.0).index)
    }

    @Test
    fun `passado um minuto sem a rede, a posicao volta a ser presumida`() {
        val estimator = TripEstimator(plan)
        estimator.onWifiStation("Couto Fernandes", 1148.25)
        assertEquals(TripFix.SCHEDULE, estimator.progress(1149.5).fix)
    }

    @Test
    fun `tabela escolhe a rede mais forte e ignora sinal fraco`() {
        val table = StationWifi(mapOf("bc23faac" to "Benfica", "464129cb" to "São Benedito"))
        assertEquals("Benfica", table.stationOf(listOf("bc23faac" to -66, "464129cb" to -80, "ffffffff" to -40)))
        assertNull(table.stationOf(listOf("bc23faac" to -95)))
    }
}
