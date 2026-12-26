package io.github.giova.metroceara.data

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * "Feriados e dias especiais": os dias que o Metrofor anunciou, de hoje em diante, um item
 * por dia (regras.json "operacoes"). Dias seguidos na lista com o mesmo funcionamento viram
 * um item só ("Sábados 2, 9 e 16/1"); hoje fica sempre separado. O mesmo na lite
 * (diasEspeciais, dados.js).
 */
object SpecialDays {

    enum class Kind { NORMAL, CHANGED, STOPPED }

    /** Uma linha do dia aberto: "Linha Sul" · "05:30 às 18:48". */
    data class LineRow(val name: String, val text: String)

    data class Item(
        /** "hoje", "amanhã" ou "qui". */
        val weekday: String,
        /** "31/12". */
        val date: String,
        /** "até 16/1", quando o item junta mais de um dia. */
        val until: String?,
        val kind: Kind,
        val title: String,
        val text: String,
        val rows: List<LineRow>,
        /** O título do aviso, como publicado. */
        val notice: String,
        val link: String?,
        /** "Site do Metrofor, 21/12/2026". */
        val source: String?,
        val isToday: Boolean,
        val days: List<String>,
    )

    private const val DAY_MILLIS = 86_400_000L
    private val UTC = TimeZone.getTimeZone("UTC")
    private val SHORT = listOf("dom", "seg", "ter", "qua", "qui", "sex", "sáb")
    private val PLURAL = listOf("Domingos", "Segundas", "Terças", "Quartas", "Quintas", "Sextas", "Sábados")
    private val INTERIOR = setOf("vlt sobral - linha norte", "vlt sobral - linha sul", "vlt cariri")

    /** [lines]: os nomes das linhas do app, na ordem em que aparecem. */
    fun items(operations: Map<String, SpecialOperation>, today: String, lines: List<String>): List<Item> {
        val groups = mutableListOf<MutableList<String>>()
        operations.keys.filter { it >= today }.sorted().forEach { day ->
            val last = groups.lastOrNull()
            if (last != null && last.last() != today && same(operations.getValue(last.last()), operations.getValue(day))) {
                last += day
            } else {
                groups += mutableListOf(day)
            }
        }
        return groups.map { item(it, operations.getValue(it.first()), today, lines) }
    }

    private fun same(a: SpecialOperation, b: SpecialOperation) =
        a.title == b.title && a.link == b.link && a.normal == b.normal && a.stopped == b.stopped &&
            a.hours == b.hours && a.othersAsUsual == b.othersAsUsual

    private fun item(days: List<String>, op: SpecialOperation, today: String, lines: List<String>): Item {
        val weekday = weekday(days.first())
        val known = lines.map { key(it) }.toSet()
        val allStopped = known.isNotEmpty() && op.stopped.containsAll(known)
        val span = op.hours.values.takeIf { it.isNotEmpty() }
            ?.let { h -> "${formatTime(h.minOf { it.first })} às ${formatTime(h.maxOf { it.second })}" }
        val saturday = days.all { weekday(it) == 6 }
        val kind = when {
            allStopped -> Kind.STOPPED
            op.normal && op.stopped.isEmpty() -> Kind.NORMAL
            else -> Kind.CHANGED
        }
        val title = when {
            allStopped -> "Sem metrô e VLT"
            kind == Kind.NORMAL -> "Funcionamento normal"
            op.stopped.isNotEmpty() -> stoppedTitle(op.stopped, lines)
            // Domingo comum não tem metrô: o que importa é que neste tem.
            span != null && weekday == 0 -> "Tem metrô e VLT"
            span != null -> "Horário especial"
            else -> "Operação especial"
        }
        val text = when {
            allStopped -> "Nenhuma linha circula."
            kind == Kind.NORMAL -> "O Metrofor avisou que o horário não muda."
            op.stopped.isNotEmpty() && span != null -> "As outras, das $span; varia por linha."
            op.stopped.isNotEmpty() && op.othersAsUsual ->
                (if (INTERIOR.containsAll(op.stopped)) "Em Fortaleza, funcionamento normal" else "As outras, funcionamento normal") +
                    if (saturday) " de sábado." else "."
            op.stopped.isNotEmpty() -> "Veja na notícia como ficam as outras linhas."
            span != null -> "Das $span; varia por linha."
            else -> op.title
        }
        return Item(
            weekday = when (days.first()) {
                today -> "hoje"
                plusOne(today) -> "amanhã"
                else -> SHORT[weekday]
            },
            date = short(days.first()),
            until = if (days.size > 1) "até ${short(days.last())}" else null,
            kind = kind,
            title = title,
            text = if (days.size > 1) "${datesOf(days)}. $text" else text,
            rows = if (allStopped || kind == Kind.NORMAL) emptyList() else rows(op, lines),
            notice = op.title,
            link = op.link,
            source = source(op),
            isToday = days.first() == today,
            days = days,
        )
    }

    /** Como fica cada linha; vazio quando a notícia não diz nada por linha. */
    private fun rows(op: SpecialOperation, lines: List<String>): List<LineRow> {
        if (op.stopped.isEmpty() && op.hours.isEmpty()) return emptyList()
        return lines.map { line ->
            val hours = op.hours[key(line)]
            LineRow(
                line,
                when {
                    key(line) in op.stopped -> "não circula"
                    hours != null -> "${formatTime(hours.first)} às ${formatTime(hours.second)}"
                    op.othersAsUsual -> "normal"
                    else -> "veja a notícia"
                },
            )
        }
    }

    private fun stoppedTitle(stopped: Set<String>, lines: List<String>): String {
        val cariri = "vlt cariri" in stopped
        val sobral = INTERIOR.minus("vlt cariri").all { it in stopped }
        if (INTERIOR.containsAll(stopped)) {
            if (sobral && cariri) return "Sem VLT em Sobral e no Cariri"
            if (sobral) return "Sem VLT em Sobral"
            if (cariri && stopped.size == 1) return "Sem VLT no Cariri"
        }
        val names = lines.filter { key(it) in stopped }
        return when (names.size) {
            0 -> "Operação especial"
            1 -> "${names[0]} não circula"
            2 -> "${names[0]} e ${names[1]} não circulam"
            else -> "${names.size} linhas não circulam"
        }
    }

    /** "Sábados 2, 9 e 16/1"; "Dias 24 e 26/12"; muitos: "De 14/2 a 20/2". */
    private fun datesOf(days: List<String>): String {
        val sameWeekday = days.map { weekday(it) }.distinct().size == 1
        val head = if (sameWeekday) PLURAL[weekday(days.first())] else "Dias"
        if (days.size > 5) return if (sameWeekday) "$head, de ${short(days.first())} a ${short(days.last())}" else "De ${short(days.first())} a ${short(days.last())}"
        val sameMonth = days.map { it.take(7) }.distinct().size == 1
        val first = days.dropLast(1).joinToString(", ") { if (sameMonth) it.takeLast(2).toInt().toString() else short(it) }
        return "$head $first e ${short(days.last())}"
    }

    private fun source(op: SpecialOperation): String? {
        val link = op.link ?: return null
        val place = when {
            "instagram.com/" in link -> "Instagram do Metrofor"
            "ce.gov.br/" in link -> "Site do Metrofor"
            else -> "Notícia"
        }
        return listOfNotNull(place, op.published?.split("-")?.reversed()?.joinToString("/")).joinToString(", ")
    }

    private fun key(line: String) = line.trim().lowercase()
    private fun iso() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = UTC }
    private fun number(day: String): Long = (iso().parse(day)?.time ?: 0L) / DAY_MILLIS
    // 1/1/1970 foi quinta-feira.
    private fun weekday(day: String): Int = Math.floorMod(number(day) + 4, 7L).toInt()
    private fun plusOne(day: String): String = iso().format((number(day) + 1) * DAY_MILLIS)
    private fun short(day: String) = day.split("-").let { (_, m, d) -> "${d.toInt()}/${m.toInt()}" }
}
