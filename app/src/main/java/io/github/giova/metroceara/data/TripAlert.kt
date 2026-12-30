package io.github.giova.metroceara.data

import kotlin.math.min

/** Quando avisar que está na hora de descer. Sem Android: dá para testar. */
object TripAlert {

    /**
     * A estação em que o aviso toca: [stations] antes da de descer ou [minutes]
     * antes dela pela tabela, o que vier primeiro (o mais cedo). Margem em minutos
     * porque as estações não têm o mesmo espaçamento (no túnel são coladas; uma
     * via expressa ou veículos mais rápidos mudariam tudo). Nunca a partida.
     */
    fun alertIndex(stops: List<TripStop>, stations: Int, minutes: Int): Int {
        val last = stops.lastIndex
        if (last <= 1) return last
        val byStations = last - stations
        val limit = stops[last].scheduled - minutes
        val byMinutes = stops.indexOfLast { it.scheduled <= limit }
        return min(byStations, byMinutes).coerceIn(1, last)
    }

    /** O [plan] com a estação do aviso escolhida; indo sentado pelo terminal, só depois de voltar dele. */
    fun applyTo(plan: TripPlan, stations: Int, minutes: Int): TripPlan {
        val last = plan.stops.lastIndex
        val first = if (plan.viaTerminal) (plan.turnaroundIndex + 1).coerceAtMost(last) else 0
        return plan.copy(alertStationsBefore = last - alertIndex(plan.stops, stations, minutes).coerceAtLeast(first))
    }

    /**
     * A hora do aviso (minutos desde a meia-noite), com o atraso de agora. Descendo já na
     * próxima estação não há outra no caminho para avisar: vale a metade do trecho.
     */
    fun dueAt(plan: TripPlan, delayMinutes: Double): Double {
        val last = plan.stops.lastIndex
        val at = plan.stops[plan.alertIndex].expected + delayMinutes
        return if (last == 1) at - (plan.stops[1].expected - plan.stops[0].expected) / 2 else at
    }

    /** O metrô chegou à estação do aviso (ou, com uma estação só, passou da metade do trecho). */
    fun due(plan: TripPlan, progress: TripProgress, nowMinutes: Double): Boolean =
        progress.index >= plan.alertIndex ||
            (plan.stops.lastIndex == 1 && progress.index == 0 && nowMinutes >= dueAt(plan, progress.delayMinutes))

    /** O GPS vê a estação uns 30 s antes de o metrô parar, e o Wi-Fi às vezes só depois: espera os dois. */
    const val STOP_MINUTES = 1.0
    /** Em silêncio, passada a chegada prevista na hora do aviso, desiste de ver o metrô chegar. */
    const val UNSEEN_MINUTES = 15.0

    /** O metrô foi visto (e não só presumido pela tabela) na estação de descer. */
    fun seenArriving(plan: TripPlan, progress: TripProgress): Boolean =
        progress.index >= plan.stops.lastIndex && progress.fix != TripFix.SCHEDULE
}
