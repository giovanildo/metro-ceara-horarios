package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "A semana" e quando o metrô volta, com o quadro e os avisos reais do fim de 2026
 * (semana-grades.txt). Os textos são os mesmos que a lite dá (docs/horarios/semana.js).
 */
class WeekPlanTest {
    private data class Row(val type: String, val route: String, val name: String, val stop: String?, val direction: Int, val times: List<Int>)

    private val rows = javaClass.getResource("/semana-grades.txt")!!.readText().lineSequence()
        .filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split("|") }
        .map { Row(it[0], it[1], it[2], it[3].ifEmpty { null }, it[4].toInt(), it[5].split(" ").filter(String::isNotEmpty).map(String::toInt)) }.toList()

    private fun grade(type: String) = WeekPlan.CommonGrade { route, stop ->
        rows.filter { it.type == type && it.route == route && it.stop == stop }.associate { it.direction to it.times }
    }

    private val lines = rows.map { WeekPlan.Line(it.route, it.name) }.distinct()
    private fun line(name: String) = lines.first { it.name == name }
    private val sul = line("Linha Sul")
    private val cariri = line("VLT Cariri")

    private val interior = setOf("vlt sobral - linha norte", "vlt sobral - linha sul", "vlt cariri")
    private val scale = SpecialOperation("5x2", null, false, interior, othersAsUsual = true)
    private val closed = SpecialOperation("Ano-Novo", null, false, lines.map { it.name.lowercase() }.toSet())
    private val eve = special(
        "linha sul" to (330 to 1128), "linha oeste" to (330 to 1095), "linha nordeste" to (330 to 1120),
        "vlt cariri" to (360 to 1087), "vlt aeroporto" to (420 to 1005),
        "vlt sobral - linha norte" to (327 to 1077), "vlt sobral - linha sul" to (330 to 1054),
    )

    private fun special(vararg hours: Pair<String, Pair<Int, Int>>) = SpecialOperation("x", null, false, emptySet(), hours = hours.toMap())

    private val real = mapOf(
        "2026-12-25" to closed, "2026-12-26" to scale, "2026-12-31" to eve, "2027-01-01" to closed,
        "2027-01-02" to scale, "2027-01-09" to scale, "2027-01-16" to scale,
    )

    private fun plan(operations: Map<String, SpecialOperation> = real, common: Boolean = true) =
        WeekPlan(operations, if (common) grade("util") else null, if (common) grade("sabado") else null)

    private fun text(days: List<WeekPlan.Day>) = days.map { d ->
        WeekPlan.dayLabel(d.dates).let { "${it.first} ${it.second}: ${d.title}" } + if (d.detail.isEmpty()) "" else " (${d.detail})"
    }

    @Test
    fun `a semana do Ano-Novo na Linha Sul`() = assertEquals(
        listOf(
            "Seg a qua 28 a 30: Normal",
            "Quinta 31/12: Fecha mais cedo (última viagem por volta das 18:48)",
            "Sexta 1/1: Sem metrô (Ano-Novo)",
            "Sábado 2/1: Horário de sábado (diferente da semana a partir das 9h)",
            "Domingo 3/1: Sem metrô",
        ),
        text(plan().week(sul, "13", "2026-12-27")),
    )

    @Test
    fun `no Cariri o sabado para pelo aviso e, depois dele, vai so ate o comeco da tarde`() {
        assertEquals("Sábado 2/1: Sem VLT (aviso do Metrofor, até 16/1)", text(plan().week(cariri, "43", "2026-12-27"))[3])
        assertEquals(
            listOf("Seg a sex 18 a 22: Normal", "Sábado 23/1: Horário de sábado (só até 12:50)", "Domingo 24/1: Sem VLT"),
            text(plan().week(cariri, "43", "2027-01-17")),
        )
    }

    @Test
    fun `sabado igual a semana e linha que nao roda no sabado`() {
        assertEquals(WeekPlan.Kind.NORMAL, plan().lineDay(line("Linha Nordeste"), "2027-01-02").kind)
        assertEquals("não circula aos sábados", plan().lineDay(line("VLT Aeroporto"), "2027-01-02").detail)
        assertEquals(WeekPlan.Kind.NORMAL, plan().lineDay(line("VLT Aeroporto"), "2026-12-31").kind)
    }

    @Test
    fun `todas as linhas somadas`() = assertEquals(
        listOf(
            "Seg a qua 28 a 30: Normal", "Quinta 31/12: Fecha mais cedo", "Sexta 1/1: Sem metrô e VLT (Ano-Novo)",
            "Sábado 2/1: Horário de sábado (sem VLT Aeroporto, Sobral e Cariri)", "Domingo 3/1: Sem metrô e VLT",
        ),
        text(plan().week(lines, "2026-12-27")),
    )

    @Test
    fun `sem grade para comparar, nao inventa diferenca`() {
        val week = text(plan(common = false).week(sul, "13", "2026-12-27"))
        assertEquals("Quinta 31/12: Horário especial (das 05:30 às 18:48, aproximado)", week[1])
        assertEquals("Sábado 2/1: Horário de sábado", week[3])
    }

    @Test
    fun `um metro a cada, na semana e no sabado`() {
        assertEquals(
            listOf(
                WeekPlan.Interval("até umas 9h", "18 min", "18 min"),
                WeekPlan.Interval("das 9h às 14h", "22 min", "18 min"),
                WeekPlan.Interval("das 14h em diante", "18 a 22 min", "23 min"),
            ),
            plan().saturdayIntervals("1", "13"),
        )
        assertNull(plan().saturdayIntervals("6", "43"))
    }

    @Test
    fun `quando volta`() {
        fun back(line: WeekPlan.Line, stop: String?, today: String) = WeekPlan.returnText(line.name, plan().nextRun(line, stop, today))
        assertEquals("Voltam amanhã, segunda, a partir das 05:44.", back(sul, "13", "2026-12-27"))
        assertEquals("Voltam amanhã, sábado, a partir das 05:44.", back(sul, "13", "2027-01-01"))
        assertEquals("O VLT Cariri volta na segunda (4/1), a partir das 06:05. Até lá, não circula.", back(cariri, "43", "2027-01-01"))
        assertEquals("Voltam amanhã, sábado.", WeekPlan.returnText(null, plan().nextRun(lines, "2027-01-01")))
        val monday = plan(mapOf("2026-12-28" to special("linha sul" to (600 to 900)))).nextRun(sul, "13", "2026-12-27")
        assertEquals("Voltam amanhã, segunda, com horário especial, que só sai depois da meia-noite.", WeekPlan.returnText("Linha Sul", monday))
    }

    @Test
    fun `casos raros - Cinzas, ENEM no domingo, linha parada e aviso de que nada muda`() {
        val p = plan(
            mapOf(
                "2027-02-09" to special().copy(normal = true),
                "2027-02-10" to special("linha sul" to (660 to 1398)),
                "2027-02-11" to special(),
                "2027-02-12" to SpecialOperation("x", null, false, setOf("linha oeste"), othersAsUsual = true),
                "2027-02-14" to special("linha sul" to (630 to 1150)),
            ),
        )
        assertEquals(
            listOf(
                "Seg a ter 8 a 9: Normal", "Quarta 10/2: Começa mais tarde (primeira viagem por volta das 11:00)",
                "Quinta 11/2: Horário especial (veja o aviso do Metrofor)", "Sexta 12/2: Normal",
                "Sábado 13/2: Horário de sábado (diferente da semana a partir das 9h)",
                "Domingo 14/2: Tem metrô (das 10:30 às 19:10, aproximado)",
            ),
            text(p.week(sul, "13", "2027-02-07")),
        )
        assertEquals("Sexta 12/2: Algumas linhas não circulam (sem Linha Oeste)", text(p.week(lines, "2027-02-07"))[3])
    }

    @Test
    fun `a mensagem para o grupo`() {
        val text = plan().shareText(lines, "2026-12-27", sul)
        assertTrue(
            text, text.startsWith(
                """
                🚇 Metrô e VLT nesta semana (28/12 a 3/1)

                Seg a qua: normal
                Qui 31/12: fecha mais cedo. Última viagem por volta de: Linha Sul 18:48, Linha Oeste 18:15, Linha Nordeste 18:40
                Sex 1/1: sem metrô e VLT (Ano-Novo)
                Sáb 2/1: horário de sábado, sem VLT Aeroporto, Sobral e Cariri. Linha Sul com horários diferentes da semana
                Dom 3/1: sem metrô e VLT

                Fonte: horários e avisos do Metrofor.
                """.trimIndent(),
            ),
        )
        assertTrue(text, text.endsWith("/play/?de=app-semana"))
        assertTrue("VLT Cariri só até 13:30" in plan().shareText(lines, "2027-01-17", cariri))
    }

    @Test
    fun `avisos da semana e dias em que tudo para`() {
        assertTrue(plan().hasNews("2026-12-27"))
        assertFalse(plan().hasNews("2027-01-17"))
        assertTrue(plan().allStopped("2027-01-01", lines))
        assertFalse(plan().allStopped("2027-01-02", lines))
        assertEquals(WeekPlan.Holiday.CHRISTMAS, WeekPlan.holiday("2027-12-25"))
        assertNull(WeekPlan.holiday("2027-01-02"))
        assertEquals("minha segunda", WeekPlan.myDay("2026-12-28"))
        assertEquals("meu sábado", WeekPlan.myDay("2027-01-02"))
    }

    // ---------- feriado que o Metrofor ainda não avisou (27/12/2026)

    /** O mesmo calendário do regras.json que vai no APK (sem o leitor de JSON do Android, que não roda aqui). */
    private val calendar = java.io.File("src/main/assets/regras.json").readText().let { rules ->
        val block = Regex("\"calendario\": \\{(.*?)\\}", RegexOption.DOT_MATCHES_ALL).find(rules)!!.groupValues[1]
        Regex("\"([\\d-]+)\": \"(\\w+)\"").findAll(block).associate { it.groupValues[1] to it.groupValues[2] }
    }

    private fun unannounced(operations: Map<String, SpecialOperation> = emptyMap()) =
        WeekPlan(operations, grade("util"), grade("sabado"), calendar)

    @Test
    fun `o Natal sem aviso nunca e um dia normal`() {
        val week = listOf(
            "Seg a qua 21 a 23: Normal",
            "Quinta 24/12: Véspera de Natal (costuma fechar mais cedo, aguarde o aviso do Metrofor)",
            "Sexta 25/12: Natal (costuma não ter %s, aguarde o aviso do Metrofor)",
        )
        assertEquals(week.map { it.format("metrô") }, text(unannounced().week(sul, "13", "2026-12-20")).take(3))
        assertEquals(week.map { it.format("metrô e VLT") }, text(unannounced().week(lines, "2026-12-20")).take(3))
        val share = unannounced().shareText(lines, "2026-12-20", sul)
        assertTrue(share, "Sex 25/12: Natal, costuma não ter metrô e VLT, aguarde o aviso do Metrofor" in share)
        // Mesmo sem o calendário (regras antigas guardadas no celular).
        assertEquals(WeekPlan.Kind.HOLIDAY, plan(emptyMap()).lineDay(sul, "2026-12-25").kind)
        // Saiu o aviso, vale o aviso.
        assertEquals("Sexta 25/12: Sem metrô (Natal)", text(unannounced(real).week(sul, "13", "2026-12-20"))[2])
    }

    @Test
    fun `outros feriados sem aviso`() {
        // São José (sexta), feriado móvel (Corpus Christi, quinta) e 13/4, só na cidade de Fortaleza.
        assertEquals("Feriado", unannounced().lineDay(cariri, "2027-03-19").title)
        assertEquals("aguarde o aviso do Metrofor", unannounced().lineDay(sul, "2027-05-27").detail)
        assertEquals("Feriado em Fortaleza", unannounced().lineDay(sul, "2027-04-13").title)
        assertEquals(WeekPlan.Kind.NORMAL, unannounced().lineDay(cariri, "2027-04-13").kind)
        assertEquals("Feriado em Fortaleza", unannounced().allLinesDay(lines, "2027-04-13").title)
        // No sábado, a linha que nunca roda continua sem rodar; no domingo, nada muda.
        assertEquals("não circula aos sábados", unannounced().lineDay(line("VLT Aeroporto"), "2027-05-01").detail)
        assertEquals("Feriado", unannounced().lineDay(sul, "2027-05-01").title)
        assertEquals("Sem metrô", unannounced().lineDay(sul, "2027-03-21").title)
    }

    @Test
    fun `o Carnaval sem aviso`() {
        val week = listOf(
            "Segunda 8/2: Normal", "Terça 9/2: Carnaval (aguarde o aviso do Metrofor)",
            "Quarta 10/2: Quarta de Cinzas (aguarde o aviso do Metrofor)", "Qui a sex 11 a 12: Normal",
        )
        assertEquals(week, text(unannounced().week(sul, "13", "2027-02-07")).take(4))
        assertEquals(week, text(unannounced().week(lines, "2027-02-07")).take(4))
    }

    @Test
    fun `feriado movel vale mais que o feriado do mesmo dia so em Fortaleza`() {
        // Em 2063 a Sexta-feira Santa cai em 13/4: vale também para o Cariri.
        val p = WeekPlan(emptyMap(), grade("util"), grade("sabado"), calendar + ("2063-04-13" to "feriado"))
        assertEquals("Feriado", p.lineDay(cariri, "2063-04-13").title)
    }

    @Test
    fun `quando volta, com feriado sem aviso na frente`() {
        fun back(today: String, stop: String? = "13") = WeekPlan.returnText("Linha Sul", unannounced().nextRun(sul, stop, today))
        // 7/9/2026 é segunda; 12/10/2026 também.
        assertEquals("Amanhã, segunda, é feriado: aguarde o aviso do Metrofor para saber os horários.", back("2026-10-11"))
        assertTrue(unannounced().nextRun(lines, "2026-10-11")!!.awaiting)
        // 25/12/2028 é segunda: o costume é não circular, volta na terça.
        assertEquals("A Linha Sul volta na terça (26/12), a partir das 05:44. Até lá, não circula.", back("2028-12-24"))
        // A véspera começa na hora de sempre: 24/12/2029 é segunda.
        assertEquals("Voltam amanhã, segunda, a partir das 05:44.", back("2029-12-23"))
    }
}
