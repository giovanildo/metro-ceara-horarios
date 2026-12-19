package io.github.giova.metroceara.data

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Os dias de um aviso do Metrofor, por extenso. O mesmo na lite (diasDoAviso, dados.js). */
object NoticeDays {

    private const val DAY_MILLIS = 86_400_000L
    private val UTC = TimeZone.getTimeZone("UTC")
    private val WEEKDAYS = listOf("domingo", "segunda-feira", "terça-feira", "quarta-feira", "quinta-feira", "sexta-feira", "sábado")
    private val WEEKLY = listOf("aos domingos", "às segundas", "às terças", "às quartas", "às quintas", "às sextas", "aos sábados")

    /**
     * "hoje", "amanhã", "sábado (14/11)". Três ou mais semanas seguidas no mesmo dia:
     * "hoje e aos sábados até 16/1"; mais de três dias corridos: "de hoje a sexta-feira (18/12)";
     * o resto, em lista. [days] ("AAAA-MM-DD") em ordem.
     */
    fun label(days: List<String>, today: String): String = runCatching {
        val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = UTC }
        fun number(day: String): Long = iso.parse(day)!!.time / DAY_MILLIS
        // 1/1/1970 foi quinta-feira.
        fun weekday(number: Long): Int = Math.floorMod(number + 4, 7L).toInt()
        fun short(day: String) = day.split("-").let { (_, m, d) -> "${d.toInt()}/${m.toInt()}" }
        val now = number(today)
        val numbers = days.map(::number)
        val labels = days.zip(numbers) { day, n ->
            when (n - now) {
                0L -> "hoje"
                1L -> "amanhã"
                else -> "${WEEKDAYS[weekday(n)]} (${short(day)})"
            }
        }
        val steps = numbers.zipWithNext { a, b -> b - a }
        when {
            days.size >= 3 && steps.all { it == 7L } -> {
                val weekly = WEEKLY[weekday(numbers[0])]
                val last = short(days.last())
                if (numbers[0] - now <= 1) "${labels[0]} e $weekly até $last" else "$weekly, de ${short(days[0])} a $last"
            }
            days.size > 3 && steps.all { it == 1L } -> "de ${labels.first()} a ${labels.last()}"
            days.size == 1 -> labels[0]
            else -> labels.dropLast(1).joinToString(", ") + " e " + labels.last()
        }
    }.getOrDefault(days.joinToString(", "))
}
