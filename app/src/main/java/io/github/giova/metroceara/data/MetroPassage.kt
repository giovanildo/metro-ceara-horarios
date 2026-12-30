package io.github.giova.metroceara.data

import java.security.SecureRandom

/**
 * O metrô parou em [station] às [atMillis], medido por este celular.
 * Fala do metrô, não da pessoa: [trip] é um código sorteado que só vale neste trecho.
 */
data class MetroPassage(
    val trip: String,
    val route: String,
    /** A estação final do sentido ("Carlito Benevides"). */
    val headsign: String,
    val station: String,
    val atMillis: Long,
    /** "gps", "wifi" ou "abertura" ([OpenChain]). A mesma estação pode vir por mais de um, para comparar. */
    val source: String,
    /** O horário dele na tabela (minutos do dia), para a média de atraso; `null` = não se sabe qual metrô é. */
    val scheduled: Int? = null,
)

/**
 * Escolhe quais medidas de uma viagem viram passagem do metrô (modo cooperativo,
 * 29/12/2026): só a Linha Sul, só o que o GPS de satélite ou o Wi-Fi da estação mediu, uma
 * vez por estação e fonte. O que veio da tabela de horários nunca vira passagem.
 */
class PassageCollector(private val plan: TripPlan, private val trip: String = newCode()) {

    private val seen = mutableSetOf<Pair<Int, String>>()

    fun collect(index: Int, atMillis: Long, fix: TripFix): MetroPassage? {
        val source = when (fix) {
            TripFix.GPS -> "gps"
            TripFix.WIFI -> "wifi"
            else -> return null
        }
        if (plan.simulated || plan.routeName !in LINES) return null
        // Indo sentado pelo terminal, até ele o sentido é o contrário do que o plano diz.
        if (plan.viaTerminal && index <= plan.turnaroundIndex) return null
        val stop = plan.stops.getOrNull(index)?.takeIf { index > 0 } ?: return null
        if (!seen.add(index to source)) return null
        return MetroPassage(trip, plan.routeName, plan.headsign, JourneyPlanner.plainName(stop.name), atMillis, source, stop.scheduled)
    }

    companion object {
        val LINES = setOf("Linha Sul")

        /** 16 letras e números sorteados, sem relação com o celular nem com outra viagem. */
        fun newCode(): String = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    }
}
