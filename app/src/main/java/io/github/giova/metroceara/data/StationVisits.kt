package io.github.giova.metroceara.data

import android.content.Context
import androidx.core.content.edit

/** A última vez que o app, aberto, viu a pessoa numa estação (nome da tela, sem acento trocado). */
data class StationVisit(val station: String, val at: Long)

/**
 * A segunda olhada (ideia de 29/12/2026): quem abre o app de novo na mesma estação em menos
 * de 20 min está esperando o metrô. É a hora de oferecer o modo alarme.
 */
object SecondLook {
    /** Antes disto é a mesma olhada (trocou de app um instante, girou a tela). */
    const val MIN_GAP_MILLIS = 60_000L
    const val MAX_GAP_MILLIS = 20 * 60_000L

    /** [dismissedDay]: o dia em que a pessoa tocou em "Agora não"; naquele dia não volta. */
    fun asks(previous: StationVisit?, station: String, now: Long, dismissedDay: String?, today: String): Boolean =
        previous != null && previous.station == station && dismissedDay != today &&
            now - previous.at in MIN_GAP_MILLIS..MAX_GAP_MILLIS
}

/**
 * Modo cooperativo sem modo viagem nem alarme: o app aberto viu o Wi-Fi de uma estação e, pouco
 * depois, o de outra da mesma linha, num tempo que o metrô faz. A pessoa está no metrô, e as duas
 * dizem o sentido. Uma estação só não diz nada (pode ser alguém esperando) e não é enviada.
 */
data class OpenChain(
    val last: StationVisit,
    /** Código sorteado da viagem e o sentido (+1/-1 na ordem da linha), depois da 2ª estação. */
    val trip: String? = null,
    val step: Int = 0,
    /** Quando a estação de [last] apareceu pela primeira vez: a chegada, e não a última leitura da rede. */
    val since: Long = last.at,
) {
    /** [line]: as estações na ordem; quem chama já juntou os nomes do mesmo jeito. */
    fun next(station: String, now: Long, line: List<String>, newCode: () -> String): Pair<OpenChain, Int?> {
        if (station == last.station) return copy(last = StationVisit(station, now)) to null
        val fresh = OpenChain(StationVisit(station, now)) to null
        val from = line.indexOf(last.station)
        val to = line.indexOf(station)
        if (from < 0 || to < 0) return fresh
        val stations = kotlin.math.abs(to - from)
        // O mínimo conta da chegada: a rede ainda é lida uns segundos depois da saída, e a da próxima
        // aparece antes da parada (na simulação de 29/12/2026 perdia uma estação sim, outra não).
        if (now - since < stations * MIN_PER_STATION_MILLIS || now - last.at > stations * MAX_PER_STATION_MILLIS + MAX_WAIT_MILLIS) return fresh
        val direction = if (to > from) 1 else -1
        val code = trip?.takeIf { step == direction } ?: newCode()
        return OpenChain(StationVisit(station, now), code, direction) to direction
    }

    companion object {
        /** O trecho mais curto da Linha Sul leva 1,4 min de parada a parada. */
        const val MIN_PER_STATION_MILLIS = 45_000L
        const val MAX_PER_STATION_MILLIS = 4 * 60_000L
        /** Quanto a pessoa pode ter esperado na primeira estação depois da última olhada. */
        const val MAX_WAIT_MILLIS = 20 * 60_000L
    }
}

/** O que os dois acima guardam: só no celular, só a última estação, e nada com mais de 2 h. */
object StationVisits {
    const val KEEP_MILLIS = 2 * 60 * 60_000L

    fun last(context: Context, now: Long): StationVisit? = read(context, "visit", now)

    fun record(context: Context, visit: StationVisit) = prefs(context).edit {
        putString("visit", visit.station).putLong("visit_at", visit.at)
    }

    fun dismissedDay(context: Context): String? = prefs(context).getString("dismissed", null)

    fun dismiss(context: Context, day: String) = prefs(context).edit { putString("dismissed", day) }

    fun chain(context: Context, now: Long): OpenChain? = read(context, "chain", now)?.let {
        OpenChain(it, prefs(context).getString("chain_trip", null), prefs(context).getInt("chain_step", 0), prefs(context).getLong("chain_since", it.at))
    }

    fun saveChain(context: Context, chain: OpenChain?) = prefs(context).edit {
        if (chain == null) {
            remove("chain").remove("chain_at").remove("chain_trip").remove("chain_step").remove("chain_since")
        } else {
            putString("chain", chain.last.station).putLong("chain_at", chain.last.at)
                .putString("chain_trip", chain.trip).putInt("chain_step", chain.step)
                .putLong("chain_since", chain.since)
        }
    }

    /** Vencido, apaga na leitura. */
    private fun read(context: Context, key: String, now: Long): StationVisit? {
        val p = prefs(context)
        val station = p.getString(key, null) ?: return null
        val at = p.getLong("${key}_at", 0)
        if (now - at in 0..KEEP_MILLIS) return StationVisit(station, at)
        p.edit { remove(key).remove("${key}_at") }
        return null
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("metrofor_visits", Context.MODE_PRIVATE)
}
