package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeStyleTest {
    @Test
    fun `sem escolha guardada, ou com chave desconhecida, vale o trilho`() {
        assertEquals(HomeStyle.RAIL, HomeStyle.of(null))
        assertEquals(HomeStyle.RAIL, HomeStyle.of("outra"))
        assertEquals(HomeStyle.PHRASES, HomeStyle.of("frases"))
    }

    @Test
    fun `quem tinha Minha viagem primeiro (saiu na 1_125) volta ao trilho`() {
        assertEquals(HomeStyle.RAIL, HomeStyle.of("viagem"))
    }

    @Test
    fun `sem integração no caminho, o via é a próxima estação do sentido`() {
        assertEquals("Alto Alegre", viaStation(listOf("Alto Alegre", "Rachel de Queiroz", "Carlito Benevides")) { false })
    }

    @Test
    fun `com integração no caminho, o via é a primeira delas`() {
        val ahead = listOf("Virgílio Távora", "Parangaba", "Benfica", "Chico da Silva")
        assertEquals("Parangaba", viaStation(ahead) { it == "Parangaba" || it == "Benfica" })
    }

    @Test
    fun `integração só no terminal não conta`() {
        assertEquals("São Benedito", viaStation(listOf("São Benedito", "Chico da Silva")) { it == "Chico da Silva" })
    }

    @Test
    fun `se a próxima é o terminal, sem via`() {
        assertNull(viaStation(listOf("Carlito Benevides")) { true })
    }

    @Test
    fun `no terminal, sem via`() {
        assertNull(viaStation(emptyList<String>()) { true })
    }
}
