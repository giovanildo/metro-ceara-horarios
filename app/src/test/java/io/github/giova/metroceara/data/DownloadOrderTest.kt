package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ordem dos servidores e esperas do primário, pelo regras.json (22/12/2026). */
class DownloadOrderTest {
    @Test fun padraoEGithubDepoisMetrofor() {
        assertEquals(listOf("github", "metrofor"), Regras.validDownloadOrder(null))
        assertEquals(listOf("github", "metrofor"), Regras.validDownloadOrder(listOf("ftp", "")))
    }

    @Test fun qualquerUmPodeSerOPrimario() {
        assertEquals(listOf("metrofor", "github"), Regras.validDownloadOrder(listOf("metrofor", "github")))
        assertEquals(listOf("github"), Regras.validDownloadOrder(listOf(" GitHub ", "github")))
        assertEquals(listOf("metrofor"), Regras.validDownloadOrder(listOf("metrofor", "outro")))
    }

    @Test fun esperasDoPrimario() {
        assertEquals(listOf(3_000L, 5_000L), Regras.validRetryWaits(null))
        assertEquals(listOf(3_000L, 5_000L, 8_000L), Regras.validRetryWaits(listOf(3, 5, 8)))
        assertEquals(emptyList<Long>(), Regras.validRetryWaits(emptyList()))      // uma tentativa só
        assertEquals(listOf(3_000L, 5_000L), Regras.validRetryWaits(listOf(3, 60)))  // 1 min: não
        assertEquals(listOf(3_000L, 5_000L), Regras.validRetryWaits(listOf(3, -1)))  // texto no lugar de número
        assertEquals(listOf(3_000L, 5_000L), Regras.validRetryWaits(List(6) { 1 }))
    }

    @Test fun copiaLidaDoMetroforPelaTarefaContaComoDele() {
        val copia = ScheduleStore.parseStamp("2026-12-22T11:00:20-03:00")
        assertTrue(ScheduleSource(ScheduleSource.Kind.TODAY, "2026-12-22", copia, mirror = true, metroforOkAt = copia + 2_000).relayed)
        // Feita à mão com o Metrofor recusando: a última leitura boa dele é de antes.
        assertFalse(ScheduleSource(ScheduleSource.Kind.TODAY, "2026-12-22", copia, mirror = true, metroforOkAt = copia - 3_600_000).relayed)
        assertFalse(ScheduleSource(ScheduleSource.Kind.TODAY, "2026-12-22", copia, mirror = true).relayed)
        assertFalse(ScheduleSource(ScheduleSource.Kind.TODAY, "2026-12-22", copia).relayed)
    }
}
