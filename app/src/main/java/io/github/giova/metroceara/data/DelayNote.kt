package io.github.giova.metroceara.data

import org.json.JSONObject
import java.text.Normalizer
import kotlin.math.abs

/** Uma estação por onde um metrô passou há pouco, medida pelo celular de um passageiro. */
data class LivePassage(
    val line: String,
    val headsign: String,
    val station: String,
    val atMillis: Long,
    /** O horário dele nesta estação, na tabela (minutos do dia). */
    val scheduled: Int,
    /** GPS e Wi-Fi concordam, ou mediu o único que funciona ali. */
    val sure: Boolean,
)

/**
 * O que dá para dizer do metrô ao lado do horário do Metrofor, que nunca muda (30/12/2026).
 * Sempre um fato medido ("Passou em Raquel de Queiroz às 07:14"), nunca uma hora prevista.
 */
data class DelayNote(
    val kind: Kind,
    /** Minutos depois (+) ou antes (−) da tabela, na última estação medida. */
    val delay: Int,
    val station: String,
    val passedAt: Int,
    val scheduledThere: Int,
    /** O horário deste metrô, na tabela, na estação da pessoa. */
    val scheduledHere: Int,
    val here: Boolean = false,
    /** Adiantado, e pela conta já teria chegado aqui: ninguém viu, mas "saia antes" seria enganar. */
    val maybeGone: Boolean = false,
) {
    enum class Kind {
        LATE, EARLY, ON_TIME,
        /** A hora da tabela já passou, mas o metrô ainda não chegou. */
        STILL_COMING,
        /** Adiantado: já passou pela estação da pessoa, e a tabela ainda o anuncia. */
        PASSED,
    }

    /** Parou na estação da pessoa neste minuto: chegou, mas pode ainda não ter saído. */
    val stoppedHere: Boolean get() = here && kind != Kind.PASSED

    /** Adiantado ou já passou: "sai em 15 min" seria mentira. Fica o horário da tabela, sem contagem. */
    val hidesCountdown: Boolean get() = kind == Kind.EARLY || kind == Kind.PASSED
}

/**
 * As regras de credibilidade (KB 15, 30/12/2026). Na dúvida devolve `null`, e a tela
 * fica só com a tabela: medida velha, não conferida, atraso grande de um celular só,
 * celulares que discordam ou metrô que a grade de hoje não tem.
 */
object DelayNotes {

    /** Menos que isto não é atraso: é "no horário". */
    private const val MIN_DELAY = 2
    private const val MAX_AGE_MILLIS = 10 * 60_000L
    /** Atrasado pede medida mais nova: o metrô recupera tempo, e a pessoa pode sair tarde de casa. */
    private const val MAX_AGE_LATE_MILLIS = 6 * 60_000L
    /** Mais que isto (quase meio intervalo) pode ser outro metrô: só com dois celulares. */
    private const val MAX_ALONE = 8
    private const val MAX_TOGETHER = 15
    /** Celulares no mesmo metrô, em estações diferentes, não podem divergir mais que isto. */
    private const val MAX_SPREAD = 3
    /** Depois da hora calculada, quanto ainda se diz "ainda deve vir". */
    private const val COMING_SLACK = 1
    /** Relógio do celular longe do relógio do servidor: nenhuma conta serve. */
    private const val MAX_CLOCK_SKEW_MILLIS = 90_000L

    fun parse(body: String, nowMillis: Long): List<LivePassage> {
        val root = JSONObject(body)
        if (!sameClock(root.getLong("agora"), nowMillis)) return emptyList()
        val list = root.getJSONArray("viagens")
        return (0 until list.length()).map { i ->
            val o = list.getJSONObject(i)
            LivePassage(o.getString("linha"), o.getString("sentido"), o.getString("estacao"), o.getLong("em"), o.getInt("grade"), o.getBoolean("certa"))
        }
    }

    fun sameClock(serverMillis: Long, nowMillis: Long): Boolean = abs(serverMillis - nowMillis) <= MAX_CLOCK_SKEW_MILLIS

    /** "Francisco Alves Marinho (Jereissati)" e "Jereissati" → "francisco alves marinho", como o servidor. */
    fun key(name: String): String = Normalizer.normalize(StationNames.official(name), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").replace(Regex("\\(.*?\\)"), "").replace(Regex("\\s+"), " ").trim().lowercase()

    /**
     * O que dizer do metrô deste sentido na estação [here]. [next]: o horário da tabela que a
     * tela mostra agora (`null` = acabaram os de hoje). [trips]: as viagens da grade entre
     * duas estações, para achar qual metrô foi medido.
     */
    fun of(
        passages: List<LivePassage>,
        line: String,
        headsign: String,
        stops: List<Stop>,
        here: String,
        next: Int?,
        nowMillis: Long,
        trips: (from: String, to: String) -> List<LegTrip>,
    ): DelayNote? {
        val mine = stops.indexOfFirst { it.id == here }
        if (mine < 0) return null
        val now = minuteOf(nowMillis)
        val found = passages
            .filter { key(it.line) == key(line) && key(it.headsign) == key(headsign) && nowMillis - it.atMillis <= MAX_AGE_MILLIS }
            .mapNotNull { passage ->
                val at = stops.indexOfFirst { key(it.name) == key(passage.station) }
                val scheduledHere = when {
                    at < 0 -> null
                    at == mine -> passage.scheduled
                    at < mine -> trips(stops[at].id, here).firstOrNull { it.departure == passage.scheduled }?.arrival
                    else -> trips(here, stops[at].id).firstOrNull { it.arrival == passage.scheduled }?.departure
                }
                scheduledHere?.let { Seen(passage, at, it, minuteOf(passage.atMillis)) }
            }
            .groupBy { it.scheduledHere }
        // Primeiro o que se atrasou e ainda não chegou: é o que passa antes. Depois, o da tabela.
        return found.filterKeys { it < now && (next == null || it < next) }.toSortedMap().values
            .firstNotNullOfOrNull { note(it, stops, mine, now, nowMillis) }
            ?: next?.let { found[it] }?.let { note(it, stops, mine, now, nowMillis) }
    }

    private class Seen(val passage: LivePassage, val at: Int, val scheduledHere: Int, val minute: Int) {
        // As duas horas que a pessoa lê na tela, sem segundos: a conta dela tem de fechar.
        val delay = minute - passage.scheduled
    }

    private fun note(seen: List<Seen>, stops: List<Stop>, mine: Int, now: Int, nowMillis: Long): DelayNote? {
        val last = seen.maxWith(compareBy({ it.at }, { it.passage.sure }, { it.passage.atMillis }))
        if (seen.size == 1 && !last.passage.sure) return null
        if (seen.maxOf { it.delay } - seen.minOf { it.delay } > MAX_SPREAD) return null
        val delay = last.delay
        val travel = last.scheduledHere - last.passage.scheduled
        if (abs(delay) > if (seen.size > 1) MAX_TOGETHER else MAX_ALONE) return null
        val kind = when {
            // Parado aqui neste minuto ainda não é "já passou".
            last.at > mine || (last.at == mine && now > last.minute) ->
                if (last.scheduledHere >= now) DelayNote.Kind.PASSED else return null
            delay >= MIN_DELAY && nowMillis - last.passage.atMillis > MAX_AGE_LATE_MILLIS -> return null
            last.scheduledHere < now ->
                if (delay >= MIN_DELAY && now <= last.minute + travel + COMING_SLACK) DelayNote.Kind.STILL_COMING else return null
            delay >= MIN_DELAY -> DelayNote.Kind.LATE
            delay <= -MIN_DELAY -> DelayNote.Kind.EARLY
            else -> DelayNote.Kind.ON_TIME
        }
        return DelayNote(
            kind, delay, JourneyPlanner.plainName(stops[last.at].name), last.minute,
            last.passage.scheduled, last.scheduledHere, here = last.at == mine,
            maybeGone = kind == DelayNote.Kind.EARLY && now >= last.minute + travel,
        )
    }

    /** Minutos do dia em Fortaleza (UTC−3 o ano todo). */
    private fun minuteOf(millis: Long): Int = Math.floorMod(millis / 60_000 - 3 * 60, 24 * 60L).toInt()
}
