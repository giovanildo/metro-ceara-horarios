package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DirectionNamesTest {

    @Test
    fun `Linha Sul usa os nomes das placas`() {
        assertEquals("Maracanaú", DirectionNames.shown("Linha Sul", "Carlito Benevides"))
        assertEquals("Centro", DirectionNames.shown("Linha Sul", "Chico da Silva"))
    }

    @Test
    fun `outras linhas ficam com a ponta do GTFS`() {
        assertEquals("Chico da Silva", DirectionNames.shown("Linha Oeste", "Chico da Silva"))
        assertEquals("Sumaré", DirectionNames.shown("VLT Sobral - Linha Sul", "Sumaré"))
        assertEquals("Carlito Benevides", DirectionNames.shown(null, "Carlito Benevides"))
    }
}
