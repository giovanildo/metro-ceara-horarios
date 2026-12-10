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
    fun `com a rede da estacao a vista o GPS nao pula para a proxima`() {
        val estimator = TripEstimator(plan)
        estimator.onLocation(stops[0].lat, stops[0].lon, 8f, 1143.0)
        estimator.onLocation(stops[0].lat, stops[0].lon, 8f, 1144.0)
        // Parado em Couto Fernandes, rede à vista; o satélite já põe a pessoa no raio
        // de Porangabussu (posição pulando): o Wi-Fi vale mais (10/12/2026).
        estimator.onWifiStation("Couto Fernandes", 1148.25)
        estimator.onLocation(stops[3].lat, stops[3].lon, 8f, 1148.3)
        estimator.onLocation(stops[3].lat, stops[3].lon, 8f, 1148.35)
        assertEquals(2, estimator.progress(1148.35).index)
        assertEquals(TripFix.WIFI, estimator.progress(1148.35).fix)
        // A rede sumiu (o metrô saiu): o GPS volta a valer.
        estimator.onLocation(stops[3].lat, stops[3].lon, 8f, 1150.0)
        assertEquals(3, estimator.progress(1150.0).index)
    }

    @Test
    fun `registro de testes anota quem mudou a estacao e o que foi ignorado`() {
        val estimator = TripEstimator(plan)
        val notes = mutableListOf<Pair<String, Map<String, Any?>>>()
        estimator.onDecision = { kind, fields -> notes += kind to fields.toMap() }
        estimator.onWifiStation("Couto Fernandes", 1148.25)
        estimator.onLocation(stops[3].lat, stops[3].lon, 8f, 1148.3)
        estimator.onLocation(stops[3].lat, stops[3].lon, 8f, 1148.35)
        val station = notes.first { it.first == "station" }.second
        assertEquals("wifi", station["source"])
        assertEquals("Couto Fernandes", station["to"])
        val ignored = notes.filter { it.first == "ignored" }
        assertEquals("a mesma leitura ignorada em sequência sai uma vez", 1, ignored.size)
        assertEquals("gps_wifi_hold", ignored[0].second["reason"])
        assertEquals("Porangabussu", ignored[0].second["seen"])
        assertEquals("Couto Fernandes", ignored[0].second["wifi"])
    }

    @Test
    fun `GPS chegou primeiro e a 1a leitura do Wi-Fi mede o atraso`() {
        val estimator = TripEstimator(plan)
        estimator.onLocation(stops[0].lat, stops[0].lon, 8f, 1143.0)
        estimator.onLocation(stops[0].lat, stops[0].lon, 8f, 1144.0)
        // O raio de 300 m do GPS pega Couto às 19:09 (grade 19:08): +1.
        estimator.onLocation(stops[2].lat, stops[2].lon, 8f, 1149.0)
        estimator.onLocation(stops[2].lat, stops[2].lon, 8f, 1149.05)
        assertEquals(1.0, estimator.progress(1149.05).delayMinutes, 0.01)
        // A rede aparece às 19:09:45: o Wi-Fi mede (19:09:30 → +1,5) e só uma vez.
        estimator.onWifiStation("Couto Fernandes", 1149.75)
        assertEquals(1.5, estimator.progress(1149.75).delayMinutes, 0.01)
        estimator.onWifiStation("Couto Fernandes", 1150.0)
        assertEquals(1.5, estimator.progress(1150.0).delayMinutes, 0.01)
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
    fun `uma leitura solta para tras nao volta, nem pula longe demais`() {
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
    fun `grade passou a frente e duas leituras do Wi-Fi trazem a viagem de volta`() {
        val estimator = TripEstimator(plan)
        estimator.onWifiStation("Couto Fernandes", 1148.25) // no horário
        // Sem GPS nem rede, a grade anda sozinha até Padre Cícero (19:11).
        assertEquals(4, estimator.progress(1152.0).index)
        // O metrô parou: às 19:12 a rede de Couto Fernandes ainda está lá.
        estimator.onWifiStation("Couto Fernandes", 1152.0)
        assertEquals("uma leitura só não volta", 4, estimator.progress(1152.0).index)
        estimator.onWifiStation("Couto Fernandes", 1152.1)
        val progress = estimator.progress(1152.1)
        assertEquals(2, progress.index)
        assertEquals(TripFix.WIFI, progress.fix)
        // Ainda em Couto (19:08) às 19:12:06, menos 1,5 min de plataforma.
        assertEquals(2.6, progress.delayMinutes, 0.01)
        assertEquals(stops.last().scheduled + 2.6, progress.arrivalMinutes, 0.01)
    }

    @Test
    fun `leituras para tras espacadas demais nao voltam`() {
        val estimator = TripEstimator(plan)
        estimator.onWifiStation("Couto Fernandes", 1148.25)
        estimator.progress(1152.0)
        estimator.onWifiStation("Couto Fernandes", 1152.0)
        estimator.onWifiStation("Couto Fernandes", 1153.0)
        assertEquals(4, estimator.progress(1153.0).index)
    }

    @Test
    fun `com a rede da estacao aparecendo a grade nao passa dela`() {
        val estimator = TripEstimator(plan)
        // Metrô parado em Couto Fernandes de 19:08 a 19:11, rede a cada ~6 s.
        var t = 1148.25
        while (t <= 1151.0) {
            estimator.onWifiStation("Couto Fernandes", t)
            assertEquals(2, estimator.progress(t).index)
            t += 0.1
        }
        // Parado ~3 min: o atraso acompanha a última leitura (menos 1,5 min de plataforma).
        assertEquals(1.45, estimator.progress(1151.0).delayMinutes, 0.06)
    }

    @Test
    fun `posicao pela rede de celular nao contradiz o Wi-Fi`() {
        val estimator = TripEstimator(plan)
        estimator.onWifiStation("Couto Fernandes", 1148.25)
        val next = stops[3]
        estimator.onLocation(next.lat, next.lon, 100f, 1148.4, fromNetwork = true)
        assertEquals(2, estimator.progress(1148.4).index)
    }

    @Test
    fun `satelite continua avisando a proxima estacao antes do Wi-Fi`() {
        val estimator = TripEstimator(plan)
        estimator.onWifiStation("Couto Fernandes", 1148.25)
        val next = stops[3]
        estimator.onLocation(next.lat, next.lon, 8f, 1149.8)
        estimator.onLocation(next.lat, next.lon, 8f, 1149.9)
        val progress = estimator.progress(1149.9)
        assertEquals(3, progress.index)
        assertEquals(TripFix.GPS, progress.fix)
    }

    @Test
    fun `passado um minuto sem a rede, a posicao volta a ser presumida`() {
        val estimator = TripEstimator(plan)
        estimator.onWifiStation("Couto Fernandes", 1148.25)
        assertEquals(TripFix.SCHEDULE, estimator.progress(1149.5).fix)
    }

    @Test
    fun `codigo da rede igual ao do registro de testes`() {
        // SHA-256 do endereço em minúsculas, 8 primeiros caracteres (conferido em Python).
        assertEquals("30494f84", StationWifi.hash("02:15:B2:00:01:00"))
    }

    @Test
    fun `tabela escolhe a rede mais forte e ignora sinal fraco`() {
        val table = StationWifi(mapOf("bc23faac" to "Benfica", "464129cb" to "São Benedito"))
        assertEquals("Benfica", table.stationOf(listOf("bc23faac" to -66, "464129cb" to -80, "ffffffff" to -40)))
        assertNull(table.stationOf(listOf("bc23faac" to -95)))
    }
}
