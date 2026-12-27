package io.github.giova.metroceara.data

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A tela inicial dos dias sem metrô (domingo comum, Natal, Ano-Novo) e "A semana": o que muda
 * em cada um dos próximos 7 dias (27/12/2026). Só contas e textos, sem desenhar nada; a mesma
 * regra da lite (docs/horarios/semana.js): mudou aqui, muda lá.
 *
 * [weekday] e [saturday]: as grades de um dia útil e de um sábado comuns; `null` sem grade
 * para comparar (sábado nunca baixado).
 */
class WeekPlan(
    private val operations: Map<String, SpecialOperation>,
    private val weekday: CommonGrade?,
    private val saturday: CommonGrade?,
    /** Os feriados do ano (regras.json "calendario"): "MM-DD" ou "AAAA-MM-DD" → "feriado", "vespera"… */
    private val calendar: Map<String, String> = emptyMap(),
) {
    /** As partidas de um dia comum, por sentido; sem [stopId], as do começo de cada sentido. */
    fun interface CommonGrade {
        fun departures(routeId: String, stopId: String?): Map<Int, List<Int>>
    }

    data class Line(val id: String, val name: String)

    enum class Kind {
        NORMAL, SATURDAY, STOPPED, EARLY, LATE, SPECIAL,
        /** Feriado (ou véspera) que o Metrofor ainda não avisou como vai ser. */
        HOLIDAY,
    }

    /** Como uma linha fica num dia. */
    data class LineDay(
        val kind: Kind,
        val title: String,
        val detail: String = "",
        /** Primeira e última viagem, da notícia. */
        val hours: Pair<Int, Int>? = null,
        /** Parada em vários dias seguidos (de 7 em 7): "16/1". */
        val until: String? = null,
        /** O sábado que acaba bem antes do dia útil (Cariri): a última partida. */
        val onlyUntil: Int? = null,
    )

    /** Um ou mais dias (os normais seguidos se juntam) e, somando todas as linhas, cada uma em [lines]. */
    data class Day(
        val dates: List<String>,
        val kind: Kind,
        val title: String,
        val detail: String,
        val lines: List<Pair<Line, LineDay>> = emptyList(),
    ) {
        val date: String get() = dates.first()
    }

    /** Uma linha da tabela "Um metrô a cada": "das 9h às 14h", "22 min", "18 min". */
    data class Interval(val period: String, val weekday: String, val saturday: String)

    /**
     * O próximo dia em que a linha circula; [first]: a primeira partida, se se sabe; [special]: grade
     * só daquele dia; [awaiting]: é feriado, e o Metrofor ainda não avisou como vai ser.
     */
    data class Return(val date: String, val ahead: Int, val special: Boolean, val first: Int?, val awaiting: Boolean = false)

    private data class SaturdayDiff(val runs: Boolean, val same: Boolean = false, val from: Int = 0, val last: Int = 0, val short: Boolean = false)

    // ---------- o sábado comparado ao dia útil

    private fun compareSaturday(routeId: String, stopId: String?): SaturdayDiff? {
        val week = (weekday ?: return null).departures(routeId, stopId)
        val sat = (saturday ?: return null).departures(routeId, stopId)
        val satAll = sat.values.flatten()
        if (satAll.isEmpty()) return SaturdayDiff(runs = false)
        // Até 2 minutos não é outro horário.
        fun new(a: List<Int>, b: List<Int>) = a.filter { m -> b.none { abs(it - m) <= 2 } }
        val changed = week.flatMap { (direction, times) ->
            val s = sat[direction].orEmpty()
            new(s, times) + new(times, s)
        }
        val last = satAll.max()
        return SaturdayDiff(
            runs = true, same = changed.isEmpty(), from = changed.minOrNull() ?: 0, last = last,
            short = (week.values.flatten().maxOrNull() ?: last) - last >= MUCH_EARLIER,
        )
    }

    /**
     * "Um metrô a cada", quando o sábado tem intervalos regulares (a Linha Sul); `null` nas
     * outras linhas, que não dão uma tabela curta.
     */
    fun saturdayIntervals(routeId: String, stopId: String?): List<Interval>? {
        val diff = compareSaturday(routeId, stopId)?.takeIf { it.runs && !it.same } ?: return null
        val week = weekday!!.departures(routeId, stopId).values
        val sat = saturday!!.departures(routeId, stopId).values
        val base = sat.firstOrNull { it.size > 8 } ?: return null
        // Onde o sábado troca de intervalo: sequências de 4 ou mais espaços iguais.
        val gaps = base.zipWithNext { a, b -> b - a }
        val changes = mutableListOf<Int>()
        var regular = 0
        var i = 0
        while (i < gaps.size) {
            var j = i
            while (j < gaps.size && gaps[j] == gaps[i]) j++
            if (j - i >= 4) {
                changes += base[i]
                regular += j - i
            }
            i = j
        }
        if (regular < gaps.size * 0.8) return null
        val cuts = (listOf(diff.from) + changes.filter { it > diff.from + 60 }).map { roundHour(it) * 60 }
        if (cuts.size > 3) return null
        // Os intervalos que se repetem no período (o de uma troca, sozinho, fica de fora).
        fun every(times: Collection<List<Int>>, start: Int, end: Int): String {
            val found = times.flatMap { it.zipWithNext() }.filter { (a, _) -> a in start until end }.map { (a, b) -> b - a }
            val common = found.distinct().filter { x -> found.count { it == x } >= found.size * 0.2 }.sorted()
            return when (common.size) {
                0 -> "–"
                1 -> "${common[0]} min"
                else -> "${common.first()} a ${common.last()} min"
            }
        }
        return (listOf(0) + cuts + (48 * 60)).zipWithNext().mapIndexed { n, (start, end) ->
            Interval(
                period = when {
                    n == 0 -> "até umas ${end / 60}h"
                    end > 24 * 60 -> "das ${start / 60}h em diante"
                    else -> "das ${start / 60}h às ${end / 60}h"
                },
                weekday = every(week, start, end), saturday = every(sat, start, end),
            )
        }
    }

    // ---------- um dia

    private fun stopped(date: String, line: String) = operations[date]?.stopped?.contains(key(line)) == true

    /** O Metrofor avisou que nenhuma linha circula neste dia? */
    fun allStopped(date: String, lines: List<Line>): Boolean = lines.isNotEmpty() && lines.all { stopped(date, it.name) }

    private fun stoppedUntil(date: String, line: String): String? {
        var end = date
        while (stopped(plusDays(end, 7), line)) end = plusDays(end, 7)
        return if (end == date) null else short(end)
    }

    /** Operação anunciada que muda o horário das linhas que rodam. */
    private fun ownGrade(date: String) = operations[date]?.let { !it.normal && !it.othersAsUsual } == true

    /** O tipo do feriado de [date] no calendário, enquanto o Metrofor não avisa; `null` nos outros dias. */
    private fun unannounced(date: String, line: String): String? {
        if (operations[date] != null) return null
        val type = calendar[date] ?: calendar[date.drop(5)] ?: CLOSED.takeIf { holiday(date) != null }
        // Feriado só da cidade de Fortaleza: Sobral e Cariri seguem normais.
        return type?.takeIf { it != CITY_HOLIDAY || region(line) == "fortaleza" }
    }

    /**
     * O feriado sem aviso: nunca "Normal" (em 20/12/2026 a semana dizia isso do Natal, que o
     * Metrofor só avisou no dia 21). Diz o que costuma acontecer, sem dar horário.
     */
    private fun holidayDay(type: String, date: String, vehicle: String): LineDay? = when (type) {
        CLOSED -> LineDay(Kind.HOLIDAY, holiday(date)?.label ?: "Feriado", "costuma não ter $vehicle, aguarde o aviso do Metrofor")
        EVE -> LineDay(
            Kind.HOLIDAY, "Véspera de ${holiday(plusDays(date, 1))?.label ?: "feriado"}",
            "costuma fechar mais cedo, aguarde o aviso do Metrofor",
        )
        HOLIDAY -> LineDay(Kind.HOLIDAY, "Feriado", "aguarde o aviso do Metrofor")
        CARNIVAL -> LineDay(Kind.HOLIDAY, "Carnaval", "aguarde o aviso do Metrofor")
        ASH_WEDNESDAY -> LineDay(Kind.HOLIDAY, "Quarta de Cinzas", "aguarde o aviso do Metrofor")
        CITY_HOLIDAY -> LineDay(Kind.HOLIDAY, "Feriado em Fortaleza", "aguarde o aviso do Metrofor")
        else -> null
    }

    fun lineDay(line: Line, date: String, stopId: String? = null): LineDay {
        val vehicle = vehicleName(line.name)
        val op = operations[date]
        val dow = dayOfWeek(date)
        fun off(detail: String = "", until: String? = null) = LineDay(Kind.STOPPED, "Sem $vehicle", detail, until = until)
        if (dow == 0 && op == null) return off()
        if (stopped(date, line.name)) {
            val until = stoppedUntil(date, line.name)
            return off(holiday(date)?.label ?: if (until != null) "aviso do Metrofor, até $until" else "aviso do Metrofor", until)
        }
        if (ownGrade(date)) {
            val hours = op!!.hours[key(line.name)] ?: return LineDay(Kind.SPECIAL, "Horário especial", "veja o aviso do Metrofor")
            val (first, last) = hours
            val range = "das ${formatTime(first)} às ${formatTime(last)}, aproximado"
            // Domingo comum não tem metrô: o que importa é que neste tem.
            if (dow == 0) return LineDay(Kind.SPECIAL, "Tem $vehicle", range, hours)
            val usual = gradeOf(dow)?.departures(line.id, null)?.values?.flatten().orEmpty()
            if (usual.isNotEmpty()) {
                val early = usual.max() - last >= CHANGES_AT
                val late = first - usual.min() >= CHANGES_AT
                when {
                    early && !late -> return LineDay(Kind.EARLY, "Fecha mais cedo", "última viagem por volta das ${formatTime(last)}", hours)
                    late && !early -> return LineDay(Kind.LATE, "Começa mais tarde", "primeira viagem por volta das ${formatTime(first)}", hours)
                    !early && !late -> return LineDay(Kind.NORMAL, "Normal", hours = hours)
                }
            }
            return LineDay(Kind.SPECIAL, "Horário especial", range, hours)
        }
        val diff = if (dow == 6) compareSaturday(line.id, stopId) else null
        if (diff?.runs == false) return off("não circula aos sábados")
        unannounced(date, line.name)?.let { holidayDay(it, date, vehicle) }?.let { return it }
        if (dow == 6) {
            if (diff == null) return LineDay(Kind.SATURDAY, SATURDAY_TITLE)
            if (!diff.same) {
                return LineDay(
                    Kind.SATURDAY, SATURDAY_TITLE,
                    if (diff.short) "só até ${formatTime(diff.last)}" else "diferente da semana a partir das ${roundHour(diff.from)}h",
                    onlyUntil = diff.last.takeIf { diff.short },
                )
            }
        }
        return LineDay(Kind.NORMAL, "Normal")
    }

    /** O dia somando todas as linhas. */
    fun allLinesDay(lines: List<Line>, date: String): Day {
        val each = lines.map { it to lineDay(it, date) }
        fun has(kind: Kind) = each.any { it.second.kind == kind }
        val off = each.filter { it.second.kind == Kind.STOPPED }.map { it.first.name }
        val without = if (off.isEmpty()) "" else "sem ${lineNames(off)}"
        fun day(kind: Kind, title: String, detail: String) = Day(listOf(date), kind, title, detail, each)
        val dow = dayOfWeek(date)
        return when {
            off.size == lines.size -> day(Kind.STOPPED, "Sem metrô e VLT", holiday(date)?.label.orEmpty())
            // Vale para todas; o que muda de uma linha para outra só o aviso vai dizer.
            has(Kind.HOLIDAY) -> each.first { it.second.kind == Kind.HOLIDAY }.first
                .let { holidayDay(unannounced(date, it.name)!!, date, "metrô e VLT")!! }.let { day(it.kind, it.title, it.detail) }
            has(Kind.EARLY) -> day(Kind.EARLY, "Fecha mais cedo", without)
            has(Kind.LATE) -> day(Kind.LATE, "Começa mais tarde", without)
            has(Kind.SPECIAL) -> day(Kind.SPECIAL, if (dow == 0) "Tem metrô e VLT" else "Horário especial", without.ifEmpty { "varia por linha" })
            dow == 6 -> day(Kind.SATURDAY, SATURDAY_TITLE, without)
            off.isNotEmpty() -> day(Kind.SPECIAL, "Algumas linhas não circulam", without)
            else -> day(Kind.NORMAL, "Normal", "")
        }
    }

    // ---------- a semana

    /** Os 7 dias depois de [today] na linha da pessoa, com os normais seguidos juntos. */
    fun week(line: Line, stopId: String?, today: String): List<Day> = nextDays(today) { date ->
        lineDay(line, date, stopId).let { Day(listOf(date), it.kind, it.title, it.detail) }
    }

    /** O mesmo, somando todas as linhas. */
    fun week(lines: List<Line>, today: String): List<Day> = nextDays(today) { allLinesDay(lines, it) }

    private fun nextDays(today: String, day: (String) -> Day): List<Day> = (1..7).map { day(plusDays(today, it)) }
        .fold(mutableListOf()) { list, d ->
            val last = list.lastOrNull()
            if (last != null && last.kind == Kind.NORMAL && d.kind == Kind.NORMAL) {
                list[list.lastIndex] = last.copy(dates = last.dates + d.date)
            } else {
                list += d
            }
            list
        }

    /** Algum aviso do Metrofor muda um dos próximos 7 dias? */
    fun hasNews(today: String): Boolean = (1..7).any { operations[plusDays(today, it)]?.normal == false }

    // ---------- quando volta

    /** O próximo dia em que [line] circula, em até 10; `null` se nenhum. */
    fun nextRun(line: Line, stopId: String?, today: String): Return? {
        for (ahead in 1..10) {
            val date = plusDays(today, ahead)
            val state = lineDay(line, date, stopId)
            // Natal e Ano-Novo sem aviso ainda: o costume é não circular.
            val holiday = if (state.kind == Kind.HOLIDAY) unannounced(date, line.name) else null
            if (state.kind == Kind.STOPPED || holiday == CLOSED) continue
            // A véspera começa na hora de sempre: só o fim costuma mudar.
            if (holiday != null && holiday != EVE) return Return(date, ahead, special = false, first = null, awaiting = true)
            if (ownGrade(date)) return Return(date, ahead, special = true, first = null)
            val first = gradeOf(dayOfWeek(date))?.departures(line.id, stopId)?.values?.flatten()?.minOrNull()
            return Return(date, ahead, special = false, first)
        }
        return null
    }

    /** Sem saber a estação da pessoa: o primeiro dia em que alguma linha volta, sem a hora. */
    fun nextRun(lines: List<Line>, today: String): Return? =
        lines.mapNotNull { nextRun(it, null, today) }.minByOrNull { it.ahead }?.copy(first = null)

    private fun gradeOf(dow: Int): CommonGrade? = when (dow) {
        6 -> saturday
        else -> weekday
    }

    /**
     * A semana em texto, para o grupo; no dia que fecha cedo e no sábado, também o que muda
     * nas linhas da região de quem manda ([mine]).
     */
    fun shareText(lines: List<Line>, today: String, mine: Line?): String {
        val region = region(mine?.name.orEmpty())
        val days = week(lines, today).map { d ->
            val label = dayLabel(d.dates)
            val name = if (d.dates.size > 1) label.first else "${SHORT[dayOfWeek(d.date)]} ${label.second}"
            // "Natal" é nome próprio; os outros títulos continuam a frase.
            val title = if (d.kind == Kind.HOLIDAY) d.title else d.title.replaceFirstChar { it.lowercase() }
            if (d.kind == Kind.STOPPED) return@map "$name: $title" + if (d.detail.isEmpty()) "" else " (${d.detail})"
            val near = d.lines.filter { (line, day) -> day.kind == d.kind && region(line.name) == region }
            val more = when {
                near.isEmpty() -> ""
                d.kind == Kind.EARLY -> ". Última viagem por volta de: " +
                    near.joinToString(", ") { (line, day) -> "${line.name} ${formatTime(day.hours!!.second)}" }
                d.kind == Kind.SATURDAY -> ". " + near.joinToString(", ") { (line, day) ->
                    line.name + " " + (day.onlyUntil?.let { "só até ${formatTime(it)}" } ?: "com horários diferentes da semana")
                }
                else -> ""
            }
            "$name: " + listOf(title, d.detail).filter { it.isNotEmpty() }.joinToString(", ") + more
        }
        return (listOf("🚇 Metrô e VLT nesta semana (${span(today)})", "") + days +
            listOf("", "Fonte: horários e avisos do Metrofor.", "", ShareArrival.footer("semana"))).joinToString("\n")
    }

    /** Os dois dias do ano em que nenhuma linha circula. */
    enum class Holiday(val label: String, val greeting: String) {
        CHRISTMAS("Natal", "Feliz Natal! 🎄"),
        NEW_YEAR("Ano-Novo", "Feliz Ano-Novo! 🎆"),
    }

    companion object {
        /** Fechar (ou abrir) com esta diferença do dia comum já é "mais cedo" ("mais tarde"). */
        private const val CHANGES_AT = 15

        /** O sábado que acaba tantos minutos antes do dia útil é "só até…". */
        private const val MUCH_EARLIER = 120
        private const val SATURDAY_TITLE = "Horário de sábado"

        // Os tipos do calendário (regras.json), os mesmos do gerador da grade; Carnaval e Cinzas, só daqui.
        private const val CLOSED = "sem_operacao"
        private const val EVE = "vespera"
        private const val HOLIDAY = "feriado"
        private const val CITY_HOLIDAY = "feriado_fortaleza"
        private const val CARNIVAL = "carnaval"
        private const val ASH_WEDNESDAY = "cinzas"

        private const val DAY_MILLIS = 86_400_000L
        private val UTC = TimeZone.getTimeZone("UTC")
        private val NAMES = listOf("domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado")
        private val SHORT = listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")
        private val VLT_ORDER = listOf("Aeroporto", "Sobral", "Cariri")

        fun holiday(date: String): Holiday? = when (date.drop(5)) {
            "12-25" -> Holiday.CHRISTMAS
            "01-01" -> Holiday.NEW_YEAR
            else -> null
        }

        private fun iso() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = UTC }
        private fun number(date: String): Long = (iso().parse(date)?.time ?: 0L) / DAY_MILLIS
        fun plusDays(date: String, days: Int): String = iso().format((number(date) + days) * DAY_MILLIS)

        /** 0 (domingo) a 6 (sábado). 1/1/1970 foi quinta-feira. */
        fun dayOfWeek(date: String): Int = Math.floorMod(number(date) + 4, 7L).toInt()

        /** "31/12". */
        fun short(date: String): String = date.split("-").let { (_, m, d) -> "${d.toInt()}/${m.toInt()}" }

        /** "28/12 a 3/1": os 7 dias depois de [today]. */
        fun span(today: String): String = "${short(plusDays(today, 1))} a ${short(plusDays(today, 7))}"

        /** "segunda", "sábado". */
        fun dayName(date: String): String = NAMES[dayOfWeek(date)]

        private fun masculine(date: String) = dayOfWeek(date).let { it == 0 || it == 6 }

        /** "minha segunda", "meu sábado". */
        fun myDay(date: String): String = "${if (masculine(date)) "meu" else "minha"} ${dayName(date)}"

        /** ("Seg a qua", "28 a 30") ou ("Quinta", "31/12"). */
        fun dayLabel(dates: List<String>): Pair<String, String> {
            val a = dates.first()
            val b = dates.last()
            if (dates.size == 1) return dayName(a).replaceFirstChar { it.uppercase() } to short(a)
            return "${SHORT[dayOfWeek(a)]} a ${SHORT[dayOfWeek(b)].lowercase()}" to
                if (a.take(7) == b.take(7)) "${a.takeLast(2).toInt()} a ${b.takeLast(2).toInt()}" else "${short(a)} a ${short(b)}"
        }

        /**
         * "Voltam amanhã, segunda, a partir das 05:44." ou, quando a linha demora mais, "O VLT
         * Cariri volta na segunda (4/1), a partir das 06:05. Até lá, não circula."
         */
        fun returnText(line: String?, back: Return?): String {
            if (back == null) return "Veja os avisos do Metrofor para saber quando voltam."
            val day = dayName(back.date)
            if (back.awaiting) {
                val date = if (back.ahead == 1) "Amanhã, $day," else
                    "${if (masculine(back.date)) "O próximo" else "A próxima"} $day (${short(back.date)})"
                return "$date é feriado: aguarde o aviso do Metrofor para saber os horários."
            }
            val time = when {
                back.special -> ", com horário especial, que só sai depois da meia-noite"
                back.first == null -> ""
                else -> ", a partir das ${formatTime(back.first)}"
            }
            if (back.ahead == 1) return "Voltam amanhã, $day$time."
            val on = "${if (masculine(back.date)) "no" else "na"} $day (${short(back.date)})"
            if (line == null) return "Voltam $on$time."
            return "${if (line.startsWith("Linha")) "A" else "O"} $line volta $on$time. Até lá, não circula."
        }

        /** O dia sem metrô para mandar a alguém; [where]: "São Benedito, Linha Sul". */
        fun noServiceText(today: String, back: String, where: String?): String = listOf(
            (holiday(today)?.greeting ?: "🚇") + " Hoje, ${dayName(today)} (${short(today)}), não tem metrô nem VLT em Fortaleza, em Sobral e no Cariri.",
            "", back + (where?.let { " ($it)" } ?: ""), "", "Fonte: aviso do Metrofor.", "", ShareArrival.footer("sem-metro"),
        ).joinToString("\n")

        private fun key(line: String) = line.trim().lowercase()
        private fun roundHour(minutes: Int) = (minutes / 60.0).roundToInt()

        private fun region(line: String) = when {
            "sobral" in line.lowercase() -> "sobral"
            "cariri" in line.lowercase() -> "cariri"
            else -> "fortaleza"
        }

        /** "Linha Oeste e VLT Aeroporto, Sobral e Cariri". */
        private fun lineNames(names: List<String>): String {
            val vlts = names.filter { it.startsWith("VLT ") }.map { it.removePrefix("VLT ").substringBefore(" - ") }
                .distinct().sortedBy { VLT_ORDER.indexOf(it) }
            return join(names.filterNot { it.startsWith("VLT ") } + if (vlts.isEmpty()) emptyList() else listOf("VLT ${join(vlts)}"))
        }

        private fun join(items: List<String>) =
            if (items.size <= 1) items.firstOrNull().orEmpty() else items.dropLast(1).joinToString(", ") + " e " + items.last()
    }
}
