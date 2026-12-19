package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NoticeDaysTest {
    private val saturdays = listOf("2026-12-19", "2026-12-26", "2027-01-02", "2027-01-09", "2027-01-16")

    @Test
    fun `toda semana no mesmo dia`() {
        assertEquals("hoje e aos sábados até 16/1", NoticeDays.label(saturdays, "2026-12-19"))
        assertEquals("amanhã e aos sábados até 16/1", NoticeDays.label(saturdays, "2026-12-18"))
        assertEquals("aos sábados, de 26/12 a 16/1", NoticeDays.label(saturdays.drop(1), "2026-12-20"))
        assertEquals("hoje e sábado (16/1)", NoticeDays.label(saturdays.drop(3), "2027-01-09"))
        assertEquals("hoje", NoticeDays.label(saturdays.drop(4), "2027-01-16"))
    }

    @Test
    fun `dias corridos e dias soltos`() {
        val week = listOf("2026-12-14", "2026-12-15", "2026-12-16", "2026-12-17")
        assertEquals("de hoje a quinta-feira (17/12)", NoticeDays.label(week, "2026-12-14"))
        assertEquals(
            "hoje, sexta-feira (25/12), sábado (26/12) e sexta-feira (1/1)",
            NoticeDays.label(listOf("2026-12-19", "2026-12-25", "2026-12-26", "2027-01-01"), "2026-12-19"),
        )
    }
}
