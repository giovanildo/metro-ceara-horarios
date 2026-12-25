package io.github.giova.metroceara.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** O dia em que volta uma linha parada hoje, no aviso da tela (25/12/2026). */
class ReturnDayLabelTest {
    @Test fun diaDaSemanaComData() {
        assertEquals("no sábado (26/12)", returnDayLabel("2026-12-26"))
        assertEquals("na segunda (28/12)", returnDayLabel("2026-12-28"))
        assertEquals("na sexta (1/1)", returnDayLabel("2027-01-01"))
    }
}
