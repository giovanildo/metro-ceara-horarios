package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpecialDaysTest {
    private val lines = listOf(
        "Linha Sul", "Linha Oeste", "Linha Nordeste", "VLT Sobral - Linha Norte", "VLT Sobral - Linha Sul", "VLT Cariri", "VLT Aeroporto",
    )
    private val interior = setOf("vlt sobral - linha norte", "vlt sobral - linha sul", "vlt cariri")
    private val site = "https://www.ce.gov.br/metrofor/2026/12/21/x/"

    private val scale = SpecialOperation("5x2", "https://www.instagram.com/p/x/", false, interior, published = "2026-12-16", othersAsUsual = true)
    private val closed = SpecialOperation("Natal", site, false, lines.map { it.lowercase() }.toSet(), published = "2026-12-21")
    private val eve = SpecialOperation(
        "Natal", site, false, emptySet(),
        hours = mapOf("linha sul" to (330 to 1128), "vlt sobral - linha norte" to (327 to 1077)), published = "2026-12-21",
    )

    // Os avisos publicados em 26/12/2026.
    private val real = mapOf(
        "2026-12-25" to closed, "2026-12-26" to scale, "2026-12-31" to eve, "2027-01-01" to closed,
        "2027-01-02" to scale, "2027-01-09" to scale, "2027-01-16" to scale,
    )

    @Test
    fun `a lista de 26 de dezembro - hoje separado e os sabados juntos`() {
        val items = SpecialDays.items(real, "2026-12-26", lines)
        assertEquals(listOf("hoje 26/12", "qui 31/12", "sex 1/1", "sáb 2/1"), items.map { "${it.weekday} ${it.date}" })
        assertEquals("Sem VLT em Sobral e no Cariri", items[0].title)
        assertEquals("Em Fortaleza, funcionamento normal de sábado.", items[0].text)
        assertEquals("Horário especial", items[1].title)
        assertEquals("Das 05:27 às 18:48; varia por linha.", items[1].text)
        assertEquals("Site do Metrofor, 21/12/2026", items[1].source)
        assertEquals("Sem metrô e VLT", items[2].title)
        assertEquals(SpecialDays.Kind.STOPPED, items[2].kind)
        assertEquals("até 16/1", items[3].until)
        assertEquals("Sábados 2, 9 e 16/1. Em Fortaleza, funcionamento normal de sábado.", items[3].text)
        assertEquals("Instagram do Metrofor, 16/12/2026", items[3].source)
    }

    @Test
    fun `um dia diferente no meio separa os iguais`() {
        val items = SpecialDays.items(real, "2026-12-24", lines)
        assertEquals(listOf("amanhã 25/12", "sáb 26/12", "qui 31/12", "sex 1/1", "sáb 2/1"), items.map { "${it.weekday} ${it.date}" })
        assertNull(items[0].until)
    }

    @Test
    fun `como fica cada linha`() {
        val items = SpecialDays.items(real, "2026-12-26", lines)
        assertEquals("normal", items[0].rows.first { it.name == "Linha Sul" }.text)
        assertEquals("não circula", items[0].rows.first { it.name == "VLT Cariri" }.text)
        assertEquals("05:30 às 18:48", items[1].rows.first { it.name == "Linha Sul" }.text)
        // Linha que a notícia não cita: o app não inventa.
        assertEquals("veja a notícia", items[1].rows.first { it.name == "Linha Oeste" }.text)
        assertTrue(items[2].rows.isEmpty())
    }

    @Test
    fun `domingo com metro, dia normal, uma linha parada e nada anunciado`() {
        fun one(day: String, op: SpecialOperation) = SpecialDays.items(mapOf(day to op), "2026-12-01", lines).single()
        assertEquals("Tem metrô e VLT", one("2027-01-10", eve).title)
        val normal = one("2027-03-19", SpecialOperation("São José", site, true, emptySet()))
        assertEquals("Funcionamento normal", normal.title)
        assertEquals("Site do Metrofor", normal.source)
        assertEquals("Linha Oeste não circula", one("2027-01-05", SpecialOperation("Obra", null, false, setOf("linha oeste"))).title)
        val vague = one("2027-01-05", SpecialOperation("Metrô no Carnaval", site, false, emptySet()))
        assertEquals("Metrô no Carnaval", vague.text)
        assertTrue(vague.rows.isEmpty())
        assertTrue(SpecialDays.items(real, "2027-01-17", lines).isEmpty())
    }
}
