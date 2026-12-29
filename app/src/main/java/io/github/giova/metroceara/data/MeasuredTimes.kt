package io.github.giova.metroceara.data

import org.json.JSONObject

/**
 * Quanto antes de parar o metrô é percebido numa estação, para o atraso valer pela parada.
 * Só existe nas estações com tempo medido ([MeasuredTimes]).
 */
data class StopTiming(
    /** Segundos até parar quando o GPS vê o metrô a 300 m da estação. */
    val gpsLeadSeconds: Double,
    /** Segundos entre a 1ª leitura do Wi-Fi da estação e a parada; negativo = aparece depois dela. */
    val wifiLeadSeconds: Double,
) {
    /**
     * Minutos até parar com o metrô a [distanceMeters]. Freando por igual, o tempo cresce
     * com a raiz da distância; nas 26 corridas medidas isso bate de 20 a 300 m.
     */
    fun gpsLeadMinutes(distanceMeters: Double): Double =
        gpsLeadSeconds * kotlin.math.sqrt((distanceMeters / REFERENCE_METERS).coerceIn(0.0, 1.0)) / 60

    val wifiLeadMinutes: Double get() = wifiLeadSeconds / 60

    private companion object {
        const val REFERENCE_METERS = 300.0
    }
}

/**
 * Tempos reais entre as estações (regras.json "tempos_medidos", 29/12/2026), para o modo
 * viagem prever a chegada. A grade é em minutos inteiros e erra sempre nos mesmos trechos:
 * Alto Alegre → Raquel de Queiroz tem 4 min nela e o metrô leva 1,9.
 *
 * Só a Linha Sul, de Carlito Benevides a Padre Cícero: o túnel tem poucas viagens medidas
 * e o VLT, nenhuma. Trecho sem medida segue pela grade, e linha fora da tabela fica
 * exatamente como antes. Os horários mostrados nas estações não mudam: corrigir a grade por
 * estação piorou a previsão de quem espera (26/12/2026).
 *
 * Tirar "tempos_medidos" do regras.json desliga tudo, sem versão nova.
 */
class MeasuredTimes(private val lines: Map<String, Line>) {

    class Line(
        /** "De > Para" (nomes das estações na tela) → minutos, de parada a parada. */
        val segments: Map<String, Double>,
        val gpsLeadSeconds: Double,
        val wifiLeadSeconds: Double,
        /** Estações cujo Wi-Fi aparece em outra hora naquele sentido: "De > Para" → segundos. */
        val wifiExceptions: Map<String, Double> = emptyMap(),
    )

    /** O mesmo plano com a hora esperada de cada estação ([TripStop.expected]) pelos tempos medidos. */
    fun applyTo(plan: TripPlan): TripPlan {
        val line = lines[plan.routeName.trim().lowercase()]
        // A simulação mostra a tabela de horários, e é isso que ela promete.
        if (line == null || plan.simulated) return plan
        fun key(i: Int): String? {
            val from = plan.stops.getOrNull(i - 1) ?: return null
            val to = plan.stops.getOrNull(i) ?: return null
            fun name(stop: TripStop) = StationNames.official(JourneyPlanner.plainName(stop.name))
            return "${name(from)} > ${name(to)}"
        }
        if (plan.stops.indices.none { line.segments[key(it)] != null }) return plan

        val stops = mutableListOf<TripStop>()
        plan.stops.forEachIndexed { i, stop ->
            val previous = stops.lastOrNull()
            val expected = when {
                previous == null -> stop.scheduled.toDouble()
                // O terminal, na volta: o metrô espera o horário de saída.
                previous.stopId == stop.stopId -> stop.scheduled.toDouble()
                else -> previous.expected +
                    (line.segments[key(i)] ?: (stop.scheduled - previous.scheduled).toDouble())
            }
            val measured = line.segments[key(i)] != null || line.segments[key(i + 1)] != null
            stops += stop.copy(
                expected = expected,
                timing = if (!measured) null else {
                    StopTiming(line.gpsLeadSeconds, line.wifiExceptions[key(i)] ?: line.wifiLeadSeconds)
                },
            )
        }
        return plan.copy(stops = stops)
    }

    companion object {
        /** Fora destes limites é erro de digitação no regras.json: a linha fica pela grade. */
        private val SEGMENT_MINUTES = 0.5..10.0
        private val LEAD_SECONDS = -90.0..90.0

        fun parse(o: JSONObject): MeasuredTimes? {
            val lines = o.optJSONObject("linhas") ?: return null
            val parsed = lines.keys().asSequence().mapNotNull { name ->
                val line = lines.getJSONObject(name)
                val segments = numbers(line.getJSONObject("trechos_min"))
                val gps = line.getDouble("gps_antes_s")
                val wifi = line.getDouble("wifi_antes_s")
                val exceptions = line.optJSONObject("wifi_antes_excecoes_s")?.let(::numbers).orEmpty()
                Line(segments, gps, wifi, exceptions).takeIf(::valid)?.let { name.trim().lowercase() to it }
            }.toMap()
            return if (parsed.isEmpty()) null else MeasuredTimes(parsed)
        }

        fun valid(line: Line): Boolean =
            line.segments.isNotEmpty() && line.segments.values.all { it in SEGMENT_MINUTES } &&
                (line.wifiExceptions.values + line.gpsLeadSeconds + line.wifiLeadSeconds).all { it in LEAD_SECONDS }

        private fun numbers(o: JSONObject): Map<String, Double> =
            o.keys().asSequence().associateWith { o.getDouble(it) }
    }
}
