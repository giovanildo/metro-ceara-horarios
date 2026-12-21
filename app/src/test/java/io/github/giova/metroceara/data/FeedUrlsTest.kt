package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** O endereço da grade vem do regras.json, só no domínio do governo do Ceará (21/12/2026). */
class FeedUrlsTest {
    @Test fun aceitaSoHttpsNoCeGovBr() {
        assertTrue(Regras.validFeedUrl("https://info.metrofor.ce.gov.br/gtfs_file"))
        assertTrue(Regras.validFeedUrl("https://www.ce.gov.br/metrofor/gtfs.zip"))
        assertTrue(Regras.validFeedUrl(" https://ce.gov.br/x "))
        assertFalse(Regras.validFeedUrl("http://info.metrofor.ce.gov.br/gtfs_file"))      // sem https
        assertFalse(Regras.validFeedUrl("https://ce.gov.br.exemplo.com/gtfs"))            // parece, mas não é
        assertFalse(Regras.validFeedUrl("https://exemploce.gov.br/gtfs"))
        assertFalse(Regras.validFeedUrl("https://usuario@info.metrofor.ce.gov.br/gtfs"))  // com usuário
        assertFalse(Regras.validFeedUrl("https://raw.githubusercontent.com/x/gtfs.zip"))
        assertFalse(Regras.validFeedUrl("qualquer coisa"))
        assertFalse(Regras.validFeedUrl(""))
    }

    @Test fun listaFiltradaSemRepetir() {
        assertEquals(
            listOf("https://info.metrofor.ce.gov.br/gtfs_file", "https://www.ce.gov.br/gtfs"),
            Regras.validFeedUrls(listOf("https://info.metrofor.ce.gov.br/gtfs_file", "http://x.ce.gov.br", "https://www.ce.gov.br/gtfs", "https://info.metrofor.ce.gov.br/gtfs_file")),
        )
    }

    @Test fun tentativasAlternamEntreOsEnderecos() {
        val dois = listOf("a", "b")
        assertEquals(listOf("a", "b", "a"), (1..3).map { ScheduleStore.feedUrlFor(dois, it) })
        assertEquals(listOf("a", "a", "a"), (1..3).map { ScheduleStore.feedUrlFor(listOf("a"), it) })
    }
}
