package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A reserva pelo GitHub quando o Metrofor recusa (21/12/2026). */
class MirrorFallbackTest {
    private val hoje = "2026-12-21"
    private val copia = ScheduleStore.parseStamp("2026-12-21T11:25:00-03:00")
    private val nove = ScheduleStore.parseStamp("2026-12-21T09:00:29-03:00")

    @Test fun lerAHoraDaCopia() {
        assertEquals(1797863100000L, copia) // 14:25 UTC
        assertEquals(0L, ScheduleStore.parseStamp("ontem"))
        assertEquals(0L, ScheduleStore.parseStamp(null))
    }

    @Test fun copiaDeHojeMaisNovaEntra() {
        assertTrue(ScheduleStore.mirrorIsBetter(hoje, copia, hoje, null, 0L))          // celular sem grade
        assertTrue(ScheduleStore.mirrorIsBetter(hoje, copia, hoje, "2026-12-18", nove)) // guardada de sexta
        assertTrue(ScheduleStore.mirrorIsBetter(hoje, copia, hoje, hoje, nove))          // de hoje, mais velha
    }

    @Test fun copiaVelhaOuDeOutroDiaNaoEntra() {
        assertFalse(ScheduleStore.mirrorIsBetter("2026-12-18", copia, hoje, null, 0L))
        assertFalse(ScheduleStore.mirrorIsBetter(hoje, nove, hoje, hoje, copia))         // a do celular é mais nova
        assertFalse(ScheduleStore.mirrorIsBetter(hoje, copia, hoje, hoje, copia))        // a mesma
        assertFalse(ScheduleStore.mirrorIsBetter(hoje, 0L, hoje, null, 0L))              // sem hora
    }

    @Test fun chavesDoIndice() {
        assertEquals("dia-util", ScheduleStore.mirrorKey(DayType.WEEKDAY))
        assertEquals("sabado", ScheduleStore.mirrorKey(DayType.SATURDAY))
    }

    @Test
    fun `a previsao e a do ultimo dia comum, nao a da vespera de Natal`() {
        val eve = ScheduleStore.MirrorCopy("2026-12-24", 269, commonGrade = false)
        val normal = ScheduleStore.MirrorCopy("2026-12-23", 337, commonGrade = false)
        assertEquals(normal, ScheduleStore.bestForecast(eve, normal))
        // O sábado da escala 5x2 é o comum: mais novo e inteiro, serve; pela metade, não.
        val scale = ScheduleStore.MirrorCopy("2026-12-26", 288, commonGrade = true)
        val saturday = ScheduleStore.MirrorCopy("2026-12-12", 290, commonGrade = false)
        assertEquals(scale, ScheduleStore.bestForecast(scale, saturday))
        assertEquals(saturday, ScheduleStore.bestForecast(scale.copy(trips = 200), saturday))
        // Espelho antigo, sem "normais".
        assertEquals(eve, ScheduleStore.bestForecast(eve, null))
    }
}
