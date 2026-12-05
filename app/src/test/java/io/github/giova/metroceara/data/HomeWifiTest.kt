package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tela inicial e widget pelo Wi-Fi da estação (05/12/2026). */
class HomeWifiTest {

    private fun st(id: String, name: String, route: String, lat: Double, lon: Double) =
        Station(id, name, lat, lon, route, "Linha $route", "000000")

    private val stations = listOf(
        st("SBE", "São Benedito", "Sul", -3.7317481, -38.5348996),
        st("JAL", "José de Alencar", "Sul", -3.7260303, -38.5324792),
        st("PGB-NE", "Parangaba - NE", "Nordeste", -3.7765, -38.5636),
        st("MBR", "Moura Brasil", "Oeste", -3.7192908, -38.5369844),
    )

    @Test
    fun `acha a estação pelo nome da tabela do Wi-Fi`() {
        assertEquals("SBE", stations.byWifiName("São Benedito")?.stopId)
    }

    @Test
    fun `o nome do Wi-Fi vem sem o sufixo da linha`() {
        assertEquals("PGB-NE", stations.byWifiName("Parangaba")?.stopId)
    }

    @Test
    fun `estação fora da grade não vira nada`() {
        assertNull(stations.byWifiName("Aracapé"))
    }

    @Test
    fun `a posição da estação do Wi-Fi a põe primeiro na tela inicial`() {
        val sbe = stations.byWifiName("São Benedito")!!
        val near = stations.nearestStations(sbe.lat, sbe.lon, 3_000.0)
        assertEquals("SBE", near.first().first.stopId)
        assertEquals(0.0, near.first().second, 0.1)
    }
}
