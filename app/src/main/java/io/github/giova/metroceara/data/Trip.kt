package io.github.giova.metroceara.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.min
import kotlin.math.roundToInt

/** Uma estação no caminho da viagem, com o horário programado nela. */
data class TripStop(
    val stopId: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    /** Minutos desde a meia-noite, pela grade do dia. */
    val scheduled: Int,
    /** Debaixo da terra (regras.json "subterranea"): ali o GPS some. */
    val underground: Boolean = false,
    /**
     * A hora em que o metrô deve parar aqui se sair da origem no horário: a grade, ou os
     * tempos medidos ([MeasuredTimes]). O modo viagem mede o atraso e prevê a chegada por ela.
     */
    val expected: Double = scheduled.toDouble(),
    /** Quanto antes da parada o metrô é percebido; `null` = estação sem tempo medido. */
    val timing: StopTiming? = null,
)

/**
 * A integração no fim de um trecho de roteiro: na chegada, a pessoa desce e vai
 * a pé ([walkMinutes]) para [nextRoute], que sai às [nextDeparture] rumo a
 * [nextHeadsign]; o roteiro termina em [finalDestination].
 */
data class TripTransfer(
    val nextRoute: String,
    val nextHeadsign: String,
    val nextDeparture: Int,
    val walkMinutes: Int,
    val finalDestination: String,
    /** `true` grátis, `false` paga, `null` não informada. */
    val free: Boolean? = null,
)

/** Uma estação de um trecho do roteiro, para o trilho da viagem. */
data class LegStation(val name: String, val scheduled: Int)

/** Um trecho do roteiro, para o trilho da viagem. */
data class JourneyLeg(
    val routeName: String,
    val colorHex: String,
    val headsign: String,
    val fromName: String,
    val toName: String,
    val departure: Int,
    val arrival: Int,
    /** As estações do trecho; vazio numa viagem salva antes de existir o trilho. */
    val stations: List<LegStation> = emptyList(),
    /** Linha e estações pelos códigos da grade (para o link "Acompanhe a viagem"); vazio numa viagem salva antes. */
    val routeId: String = "",
    val fromStop: String = "",
    val toStop: String = "",
)

/**
 * O roteiro com integração inteiro: o destino final, os trechos (os feitos e
 * os que faltam) e qual está em andamento ([current]). O serviço do modo
 * viagem segue de um trecho para o outro sozinho.
 */
data class TripJourney(
    val destRouteId: String,
    val destStopId: String,
    val finalName: String,
    val legs: List<JourneyLeg>,
    val current: Int,
) {
    val originName get() = legs.first().fromName
    val arrival get() = legs.last().arrival
}

/**
 * A partir de que hora procurar o "sentado pelo terminal". Com o próximo metrô
 * ([chosen] nulo ou até [next]), desde [earliest], como sempre; com um horário
 * mais à frente, desde ele: a pessoa só chega à estação para aquele metrô.
 */
fun seatedSearchFrom(earliest: Int, next: Int?, chosen: Int?): Int =
    if (chosen == null || next == null || chosen <= next) earliest else chosen

/**
 * O que a pessoa escolheu: uma viagem de [stops].first() até [stops].last(),
 * na linha [routeName] rumo a [headsign].
 */
data class TripPlan(
    val routeId: String,
    val routeName: String,
    val headsign: String,
    val stops: List<TripStop>,
    /** Quantas estações antes do destino vem o aviso de descida. */
    val alertStationsBefore: Int = 2,
    /**
     * Viagem "sentado pelo terminal": índice da chegada ao terminal, onde o
     * trem volta (a próxima parada é o mesmo terminal, já como partida).
     * -1 = viagem direta.
     */
    val turnaroundIndex: Int = -1,
    /** Trecho de um roteiro com integração: o destino é a estação de integração. */
    val transfer: TripTransfer? = null,
    /**
     * Simulação: a pessoa está longe da estação e quis ver a viagem mesmo assim.
     * Segue só a tabela de horários, sem GPS, e tudo aparece marcado "Simulação".
     */
    val simulated: Boolean = false,
    /** Num roteiro com integração, o roteiro inteiro; este plano é o trecho [TripJourney.current]. */
    val journey: TripJourney? = null,
    /** O lugar que a pessoa buscou ("Buscar lugares"), quando o destino veio dele. */
    val placeName: String? = null,
) {
    val viaTerminal get() = turnaroundIndex in 0 until stops.lastIndex
    val terminal get() = stops.getOrNull(turnaroundIndex)

    val origin get() = stops.first()
    val destination get() = stops.last()

    /** A estação em que o aviso dispara: N antes do destino, ou a origem se a viagem é curta. */
    val alertIndex get() = (stops.lastIndex - alertStationsBefore).coerceAtLeast(0)

    fun toJson(): String = JSONObject()
        .put("routeId", routeId)
        .put("routeName", routeName)
        .put("headsign", headsign)
        .put("alert", alertStationsBefore)
        .put("turn", turnaroundIndex)
        .put("sim", simulated)
        .put("place", placeName ?: JSONObject.NULL)
        .apply {
            journey?.let { j ->
                put("journey", JSONObject().put("route", j.destRouteId).put("stop", j.destStopId)
                    .put("final", j.finalName).put("current", j.current)
                    .put("legs", JSONArray().apply {
                        j.legs.forEach {
                            put(JSONObject().put("route", it.routeName).put("color", it.colorHex).put("headsign", it.headsign)
                                .put("from", it.fromName).put("to", it.toName).put("dep", it.departure).put("arr", it.arrival)
                                .put("rid", it.routeId).put("fid", it.fromStop).put("tid", it.toStop)
                                .put("st", JSONArray().apply {
                                    it.stations.forEach { s -> put(JSONObject().put("n", s.name).put("t", s.scheduled)) }
                                }))
                        }
                    }))
            }
        }
        .apply {
            transfer?.let {
                put("transfer", JSONObject().put("route", it.nextRoute).put("headsign", it.nextHeadsign)
                    .put("t", it.nextDeparture).put("walk", it.walkMinutes).put("final", it.finalDestination)
                    .put("free", it.free ?: JSONObject.NULL))
            }
        }
        .put("stops", JSONArray().apply {
            stops.forEach {
                put(JSONObject().put("id", it.stopId).put("name", it.name)
                    .put("lat", it.lat).put("lon", it.lon).put("t", it.scheduled).put("under", it.underground))
            }
        })
        .toString()

    companion object {
        fun fromJson(json: String): TripPlan? = runCatching {
            val o = JSONObject(json)
            val array = o.getJSONArray("stops")
            TripPlan(
                routeId = o.getString("routeId"),
                routeName = o.getString("routeName"),
                headsign = o.getString("headsign"),
                stops = (0 until array.length()).map { i ->
                    val s = array.getJSONObject(i)
                    TripStop(
                        s.getString("id"), s.getString("name"), s.getDouble("lat"), s.getDouble("lon"), s.getInt("t"),
                        underground = s.optBoolean("under"),
                    )
                },
                alertStationsBefore = o.optInt("alert", 2),
                turnaroundIndex = o.optInt("turn", -1),
                simulated = o.optBoolean("sim"),
                placeName = if (o.isNull("place")) null else o.getString("place"),
                journey = o.optJSONObject("journey")?.let { j ->
                    val legs = j.getJSONArray("legs")
                    TripJourney(
                        destRouteId = j.getString("route"),
                        destStopId = j.getString("stop"),
                        finalName = j.getString("final"),
                        current = j.getInt("current"),
                        legs = (0 until legs.length()).map { i ->
                            val l = legs.getJSONObject(i)
                            val st = l.optJSONArray("st")
                            JourneyLeg(l.getString("route"), l.getString("color"), l.getString("headsign"),
                                l.getString("from"), l.getString("to"), l.getInt("dep"), l.getInt("arr"),
                                stations = (0 until (st?.length() ?: 0)).map { k ->
                                    st!!.getJSONObject(k).let { LegStation(it.getString("n"), it.getInt("t")) }
                                },
                                routeId = l.optString("rid"), fromStop = l.optString("fid"), toStop = l.optString("tid"))
                        },
                    )
                },
                transfer = o.optJSONObject("transfer")?.let {
                    TripTransfer(
                        nextRoute = it.getString("route"),
                        nextHeadsign = it.getString("headsign"),
                        nextDeparture = it.getInt("t"),
                        walkMinutes = it.getInt("walk"),
                        finalDestination = it.getString("final"),
                        free = if (it.isNull("free")) null else it.getBoolean("free"),
                    )
                },
            )
        }.getOrNull()
    }
}

/**
 * Como a posição atual foi descoberta. [SIMULATED]: viagem de simulação, só pela tabela.
 * [WIFI]: a rede Wi-Fi do Metrofor na plataforma ([StationWifi]).
 */
enum class TripFix { GPS, SCHEDULE, SIMULATED, WIFI }

/** Onde a viagem está agora. */
data class TripProgress(
    /** Índice em [TripPlan.stops] da última estação alcançada (-1 = ainda não partiu). */
    val index: Int,
    val fix: TripFix,
    /** Atraso em relação à hora esperada ([TripStop.expected]), em minutos (positivo = atrasado). */
    val delayMinutes: Double,
    /** Previsão de chegada ao destino, em minutos desde a meia-noite. */
    val arrivalMinutes: Double,
    /**
     * Há quantos minutos não chega posição de GPS boa, quando passou de
     * [TripEstimator.GPS_LOST_MINUTES]; `null` = GPS respondendo.
     */
    val gpsSilentMinutes: Double? = null,
    /**
     * Quando o metrô saiu da origem, em minutos desde a meia-noite: o horário da
     * grade corrigido pelo atraso medido na primeira estação depois dela. `null`
     * = ainda não saiu.
     */
    val departureMinutes: Double? = null,
) {
    /** A posição é presumida pela tabela de horários, não vista pelo GPS. */
    val presumed: Boolean get() = fix == TripFix.SCHEDULE

    /**
     * Ainda esperando o metrô: antes de chegar à origem, ou já nela (o GPS ou o
     * Wi-Fi a viu ali) enquanto o metrô não sai. Campo 02/12/2026: na integração em
     * Parangaba o GPS achou a pessoa 6 min antes do metrô das 19:04 e o horário
     * dele sumiu da tela.
     */
    fun waiting(plan: TripPlan, nowMinutes: Double): Boolean =
        index < 0 || (index == 0 && departureMinutes == null &&
            nowMinutes < plan.origin.scheduled + delayMinutes + BOARDING_GRACE_MINUTES)
    fun stationsLeft(plan: TripPlan): Int = (plan.stops.lastIndex - index.coerceAtLeast(0)).coerceAtLeast(0)

    /**
     * A próxima parada, já no metrô. `null` antes de embarcar e quando a próxima
     * é o destino: "destino em 1 estação" já diz isso.
     */
    fun nextStop(plan: TripPlan): TripStop? =
        plan.stops.getOrNull(index + 1)?.takeIf { index >= 0 && stationsLeft(plan) >= 2 }

    companion object {
        /** Passado o horário de saída (com o atraso), o metrô é dado como saído depois disto. */
        const val BOARDING_GRACE_MINUTES = 0.5
    }
}

/**
 * Acompanha a viagem. O GPS manda quando é confiável e está perto de uma
 * estação; quando ele some (dentro do trem, no trecho subterrâneo), a posição
 * sai da grade de horários, corrigida pelo atraso que o GPS mediu da última vez.
 * Onde a estação tem rede Wi-Fi do Metrofor ([onWifiStation]), é o Wi-Fi que diz
 * em que estação o metrô está: a grade não passa dela, a posição pela rede de
 * celular não a contradiz e, se a grade tiver passado à frente, o Wi-Fi traz a
 * viagem de volta. O GPS de satélite continua andando para a frente (ele vê a
 * estação uns 15 s antes, e o aviso tem de vir cedo).
 *
 * Lições do campo (04/11, Jereissati → Chico da Silva):
 * - com o satélite respondendo, a grade não anda sozinha: o metrô passou da
 *   origem, ficou 6 min parado em Carlito (fora da viagem) e a grade já o punha
 *   em Maracanaú e Virgílio Távora;
 * - o atraso vale pela chegada à estação, não pela saída: o tempo parado na
 *   plataforma não é atraso;
 * - no túnel o metrô recupera tempo (a grade folga entre Padre Cícero e Chico
 *   da Silva) e a estimativa ficava duas estações atrás; sem satélite, a
 *   chegada às estações subterrâneas adianta [TUNNEL_EARLY_MINUTES]: o aviso de
 *   descida tem de vir cedo, nunca tarde;
 * - no túnel, a rede de celular com até [LOOSE_ACCURACY_METERS] já serve para
 *   andar para a frente (só para estação subterrânea);
 * - uma posição de satélite solta, depois de um tempo sem sinal, pode ser velha
 *   (veio uma de Padre Cícero com o metrô já perto de Chico): só conta a partir
 *   da segunda seguida.
 *
 * Lições do campo (10/11, Carlito → José de Alencar):
 * - desta vez o metrô NÃO recuperou tempo no túnel: o adiantamento de
 *   [TUNNEL_EARLY_MINUTES] vale para as estações do caminho (o aviso de descida
 *   continua cedo), mas não para a chegada ao destino, que saiu 1,5 min antes
 *   de a pessoa chegar;
 * - saindo de Padre Cícero, o satélite sumiu e a tela ficou mais de 1 min com
 *   "pelo GPS" com a pessoa já em Benfica: quando a próxima estação é
 *   subterrânea, o GPS é dado como perdido em [TUNNEL_LOST_MINUTES].
 */
class TripEstimator(
    private val plan: TripPlan,
    /** Sem posição boa por este tempo, o GPS é dado como perdido (configurável). */
    private val gpsLostMinutes: Double = GPS_LOST_MINUTES,
) {

    private var index = -1
    private var delay = 0.0
    private var lastFix = if (plan.simulated) TripFix.SIMULATED else TripFix.SCHEDULE
    private var startedAt: Double? = null
    private var lastGoodGps: Double? = null
    private var lastSatellite: Double? = null
    /** Posições de satélite seguidas, sem um buraco de [gpsLostMinutes]. */
    private var satelliteRun = 0
    /** O GPS já pôs a pessoa numa estação da viagem pelo menos uma vez. */
    private var seenAtStation = false
    /** A última estação em que o GPS viu a pessoa, e quando. */
    private var lastStationFix: Pair<Int, Double>? = null
    /** Quando o metrô saiu da origem ([TripProgress.departureMinutes]). */
    private var departedAt: Double? = null
    /** A última vez que a rede Wi-Fi de uma estação da viagem apareceu ([onWifiStation]). */
    private var lastWifi: Double? = null
    /** A estação (índice) dessa última rede. */
    private var wifiIndex: Int? = null
    /**
     * Por que a estimativa mudou ou ignorou uma leitura (registro de testes, 10/12/2026):
     * recebe o tipo (`station`, `delay`, `ignored`) e os campos. Nulo = não anota.
     */
    var onDecision: ((String, List<Pair<String, Any?>>) -> Unit)? = null
    /**
     * O metrô parou numa estação (índice), a que horas (minutos) e quem viu: só a primeira
     * leitura do satélite ou do Wi-Fi em cada uma, já corrigida para a parada
     * ([PassageCollector]). A primeira estação vista não conta: a pessoa podia já estar nela.
     */
    var onPassage: ((Int, Double, TripFix) -> Unit)? = null
    private var firstStation: Int? = null

    private fun notePassage(i: Int, atMinutes: Double, fix: TripFix) {
        val first = firstStation ?: i.also { firstStation = it }
        if (i > first && kotlin.math.abs(atMinutes - plan.stops[i].expected) <= MAX_DELAY_MINUTES) onPassage?.invoke(i, atMinutes, fix)
    }

    /** Estação e atraso da última anotação, para anotar só quando mudam. */
    private var notedIndex = -1
    private var notedDelay = 0.0
    /** O último motivo de leitura ignorada: a mesma em sequência sai uma vez. */
    private var notedIgnore: String? = null

    /** O que cada fonte dizia agora: Wi-Fi (estação, idade), satélite (idade), grade. */
    private fun others(nowMinutes: Double): List<Pair<String, Any?>> {
        fun ageS(t: Double?) = t?.let { ((nowMinutes - it) * 60).roundToInt() }
        val grade = plan.stops.indices.lastOrNull { plan.stops[it].expected + delay <= nowMinutes }
        return listOf(
            "wifi" to wifiIndex?.let { plan.stops[it].name }, "wifi_age_s" to ageS(lastWifi),
            "sat_age_s" to ageS(lastSatellite), "grade" to grade?.let { plan.stops[it].name },
        )
    }

    /** Anota a mudança de estação ou de atraso feita por [source], se houve. */
    private fun noteChange(source: String, nowMinutes: Double, vararg extra: Pair<String, Any?>) {
        val listener = onDecision ?: return
        val moved = index != notedIndex
        if (!moved && kotlin.math.abs(delay - notedDelay) < DECISION_DELAY_STEP) return
        val fields = listOf(
            "source" to source, "from" to plan.stops.getOrNull(notedIndex)?.name,
            "to" to plan.stops.getOrNull(index)?.name, "delay_min" to "%.1f".format(java.util.Locale.US, delay),
        ) + extra + others(nowMinutes)
        notedIndex = index
        notedDelay = delay
        notedIgnore = null
        listener(if (moved) "station" else "delay", fields)
    }

    /** Anota uma leitura que não mudou nada, e por quê (uma vez por sequência). */
    private fun noteIgnored(reason: String, nowMinutes: Double, vararg extra: Pair<String, Any?>) {
        val listener = onDecision ?: return
        if (reason == notedIgnore) return
        notedIgnore = reason
        listener("ignored", listOf("reason" to reason, "at" to plan.stops.getOrNull(index)?.name) + extra + others(nowMinutes))
    }

    /** A estação (índice) cujo atraso já foi medido pela 1ª leitura do Wi-Fi nela. */
    private var wifiMeasured: Int? = null
    /** Uma estação para trás vista pelo Wi-Fi uma vez, e quando: espera a 2ª leitura. */
    private var pendingBack: Pair<Int, Double>? = null

    /** O Wi-Fi viu uma estação da viagem há menos de [minutes]. */
    private fun wifiWithin(nowMinutes: Double, minutes: Double) =
        lastWifi?.let { nowMinutes - it < minutes } == true

    /**
     * Sem posição boa por este tempo, o GPS está perdido. Indo para uma estação
     * subterrânea, o sinal some de vez ao entrar no túnel: não esperar o tempo todo.
     */
    private fun lostAfter(): Double {
        val next = plan.stops.getOrNull(index + 1)
        return if (seenAtStation && next?.underground == true) min(gpsLostMinutes, TUNNEL_LOST_MINUTES) else gpsLostMinutes
    }

    /** Satélite respondendo agora, com pelo menos duas posições seguidas. */
    private fun satelliteAlive(nowMinutes: Double): Boolean {
        val last = lastSatellite ?: return false
        return satelliteRun >= 2 && nowMinutes - last < lostAfter()
    }

    /**
     * Uma posição. Só conta se for precisa e estiver perto de uma estação da
     * viagem. [fromNetwork]: veio da rede de celular/Wi-Fi, não do satélite.
     */
    fun onLocation(lat: Double, lon: Double, accuracyMeters: Float, nowMinutes: Double, fromNetwork: Boolean = false) {
        if (plan.simulated) return
        val src = if (fromNetwork) "network" else "gps"
        if (accuracyMeters > MAX_ACCURACY_METERS) {
            // Sem satélite (túnel), a rede de celular imprecisa ainda serve para
            // andar para a frente: em Benfica ela acertou a estação com 200 m.
            if (fromNetwork && accuracyMeters <= LOOSE_ACCURACY_METERS) {
                onLooseNetwork(lat, lon, nowMinutes)
            } else {
                noteIgnored("${src}_imprecise", nowMinutes, "acc" to accuracyMeters.roundToInt())
            }
            return
        }
        // A posição pela rede erra até ~150 m e já pôs a pessoa na estação
        // errada; com satélite recente, ela é descartada. Sem satélite (túnel),
        // ainda serve.
        if (fromNetwork) {
            val satellite = lastSatellite
            if (satellite != null && nowMinutes - satellite <= PREFER_SATELLITE_MINUTES) return
            lastGoodGps = nowMinutes
            // A rede de celular erra ~150 m; com o Wi-Fi da estação recente, não muda nada.
            if (wifiWithin(nowMinutes, WIFI_FRESH_MINUTES)) return noteIgnored("network_wifi", nowMinutes)
        } else {
            val previous = lastSatellite
            satelliteRun = if (previous != null && nowMinutes - previous < gpsLostMinutes) satelliteRun + 1 else 1
            lastSatellite = nowMinutes
            // Posição boa, mesmo longe de estação: o GPS está alcançável. Uma
            // posição solta depois de um buraco ainda não prova isso.
            if (satelliteRun >= 2 || seenAtStation.not()) lastGoodGps = nowMinutes
        }
        // Numa viagem pelo terminal a mesma estação aparece duas vezes (ida e
        // volta): das que estão no raio, vale a próxima à frente; só sem
        // nenhuma à frente olhamos para trás.
        val inRange = plan.stops.withIndex()
            .map { (i, stop) -> i to distanceMeters(lat, lon, stop.lat, stop.lon) }
            .filter { it.second <= STATION_RADIUS_METERS }
        if (inRange.isEmpty()) return
        val (nearest, distance) = inRange.filter { it.first >= index }.minByOrNull { it.first }
            ?: inRange.maxBy { it.first }
        // Voltar só com GPS muito bom e firme: é o caso de quem ainda espera na
        // estação um trem atrasado, enquanto a grade já "andou" sozinha.
        val confident = accuracyMeters <= CONFIDENT_ACCURACY_METERS && distance <= CONFIDENT_RADIUS_METERS &&
            (fromNetwork || satelliteRun >= 2)
        val seenAt = "seen" to plan.stops[nearest].name
        if (nearest < index && !confident) return noteIgnored("${src}_back_unsure", nowMinutes, seenAt)
        // Satélite só anda para a frente de uma estação que o Wi-Fi acabou de ver.
        if (nearest < index && wifiWithin(nowMinutes, WIFI_FRESH_MINUTES)) return noteIgnored("${src}_back_wifi", nowMinutes, seenAt)
        // Wi-Fi antes do GPS (10/12/2026): com a rede de uma estação à vista agora, o
        // metrô está nela; o GPS não troca de estação (o raio de 300 m dele pega a
        // próxima antes da hora). Some a rede (o metrô saiu), o GPS volta a valer.
        val held = wifiIndex
        if (held != null && nearest != held && wifiWithin(nowMinutes, WIFI_HOLD_MINUTES)) {
            return noteIgnored("${src}_wifi_hold", nowMinutes, seenAt)
        }
        val arriving = nearest != lastStationFix?.first
        index = nearest
        lastFix = TripFix.GPS
        seenAtStation = true
        lastStationFix = nearest to nowMinutes
        // Estar na estação i agora quer dizer atraso de (agora − horário em i).
        // Vale a chegada: o tempo parado na plataforma não é atraso. Na origem é
        // o contrário: chegar cedo não é adiantamento (o trem ainda vai passar) e
        // continuar lá depois do horário é atraso da partida.
        if (firstStation == null) firstStation = nearest
        if (nearest == 0) {
            updateDelay((nowMinutes - plan.stops[0].scheduled).coerceAtLeast(0.0))
        } else if (arriving) {
            // Com tempo medido, vale a hora da parada: o satélite vê o metrô uns 30 s antes dela.
            val stop = plan.stops[nearest]
            val lead = if (fromNetwork) 0.0 else stop.timing?.gpsLeadMinutes(distance) ?: 0.0
            updateDelay(nowMinutes + lead - stop.expected)
            if (!fromNetwork) notePassage(nearest, nowMinutes + lead, TripFix.GPS)
        }
        noteChange(src, nowMinutes, "dist_m" to distance.roundToInt(), "acc" to accuracyMeters.roundToInt())
    }

    private fun onLooseNetwork(lat: Double, lon: Double, nowMinutes: Double) {
        if (!seenAtStation || wifiWithin(nowMinutes, WIFI_FRESH_MINUTES)) return
        val satellite = lastSatellite
        if (satellite != null && nowMinutes - satellite < lostAfter()) return
        val ahead = plan.stops.withIndex()
            .filter { (i, stop) ->
                // Só debaixo da terra: na superfície a antena perto da estação já
                // a deu 1 min antes do metrô chegar (Conjunto Esperança, 04/11).
                i > index && stop.underground && distanceMeters(lat, lon, stop.lat, stop.lon) <= STATION_RADIUS_METERS
            }
            .minByOrNull { it.index } ?: return
        index = ahead.index
        lastFix = TripFix.SCHEDULE
        lastStationFix = ahead.index to nowMinutes
        updateDelay(nowMinutes - ahead.value.expected)
        noteChange("network_tunnel", nowMinutes)
    }

    /**
     * A rede Wi-Fi do Metrofor de uma estação, vista na plataforma. Para a frente,
     * vale como o GPS numa estação, no máximo [WIFI_MAX_AHEAD] estações adiante
     * (Juscelino Kubitscheck e Padre Cícero não têm rede). Funciona no túnel e sem
     * GPS: em 02/12/2026 a volta Couto Fernandes → Carlito, sem nenhuma posição,
     * saiu inteira pelo Wi-Fi.
     *
     * Para trás (a grade passou à frente do metrô, parado fora do horário), só com
     * duas leituras seguidas da mesma estação, a menos de [WIFI_BACK_CONFIRM_MINUTES]
     * uma da outra. Em 8 viagens (27/11, 02/12 e 04/12/2026; 651 leituras) o Wi-Fi
     * nunca mostrou uma estação já deixada para trás: a rede some com a saída.
     */
    fun onWifiStation(name: String, nowMinutes: Double) {
        if (plan.simulated) return
        fun named(i: Int) = JourneyPlanner.plainName(plan.stops[i].name) == name
        val ahead = plan.stops.indices.firstOrNull { it >= index && named(it) }
        if (ahead == null) {
            val back = plan.stops.indices.lastOrNull { it < index && named(it) } ?: return
            val pending = pendingBack
            if (pending == null || pending.first != back || nowMinutes - pending.second > WIFI_BACK_CONFIRM_MINUTES) {
                pendingBack = back to nowMinutes
                noteIgnored("wifi_back_wait", nowMinutes, "seen" to plan.stops[back].name)
                return
            }
            pendingBack = null
            goBack(back, nowMinutes)
            noteChange("wifi_back", nowMinutes)
            return
        }
        pendingBack = null
        val i = ahead
        if (index >= 0 && i - index > WIFI_MAX_AHEAD) return noteIgnored("wifi_too_far", nowMinutes, "seen" to plan.stops[i].name)
        // Wi-Fi antes do GPS (10/12/2026): a 1ª leitura da rede numa estação mede o
        // atraso, mesmo que o GPS já tenha posto a pessoa nela pelo raio de 300 m.
        val arriving = i != wifiMeasured
        wifiMeasured = i
        index = i
        lastFix = TripFix.WIFI
        seenAtStation = true
        lastStationFix = i to nowMinutes
        lastWifi = nowMinutes
        wifiIndex = i
        val stop = plan.stops[i]
        if (firstStation == null) firstStation = i
        if (i == 0) {
            updateDelay((nowMinutes - WIFI_LAG_MINUTES - stop.scheduled).coerceAtLeast(0.0))
        } else if (arriving) {
            val at = nowMinutes + (stop.timing?.wifiLeadMinutes ?: -WIFI_LAG_MINUTES)
            updateDelay(at - stop.expected)
            notePassage(i, at, TripFix.WIFI)
        }
        noteChange("wifi", nowMinutes)
    }

    /**
     * O Wi-Fi confirmou que o metrô ainda está na estação [i], atrás de onde a grade
     * o pôs. A chegada a ela não foi vista: o atraso passa a ser ao menos o que já
     * passou do horário dela (menos o tempo normal parado na plataforma).
     */
    private fun goBack(i: Int, nowMinutes: Double) {
        index = i
        lastFix = TripFix.WIFI
        seenAtStation = true
        lastStationFix = i to nowMinutes
        lastWifi = nowMinutes
        wifiIndex = i
        wifiMeasured = i
        if (i == 0) {
            departedAt = null
            updateDelay((nowMinutes - plan.stops[0].scheduled).coerceAtLeast(0.0))
        } else {
            val late = nowMinutes - plan.stops[i].expected - WIFI_STALL_MINUTES
            if (late > delay) updateDelay(late)
        }
    }

    /** Volta de onde parou, quando o Android fechou o app no meio da viagem ([TripBackup]). */
    fun resumeFrom(savedIndex: Int, savedDelay: Double) {
        index = savedIndex.coerceIn(-1, plan.stops.lastIndex)
        seenAtStation = index >= 0
        updateDelay(savedDelay)
        if (index >= 1) departedAt = plan.stops[0].scheduled + delay
    }

    private fun updateDelay(measured: Double) {
        if (kotlin.math.abs(measured) <= MAX_DELAY_MINUTES) delay = measured
    }

    /**
     * O GPS ainda vê a pessoa na estação de partida (há no máximo 1 minuto),
     * quando o trem já devia ter saído há [afterMinutes]: ela perdeu o trem.
     */
    fun missedDeparture(nowMinutes: Double, afterMinutes: Double): Boolean {
        val (station, at) = lastStationFix ?: return false
        return !plan.simulated && station == 0 && nowMinutes - at <= 1.0 &&
            nowMinutes >= plan.origin.scheduled + afterMinutes
    }

    /** O estado agora, avançando pela grade quando o GPS não diz nada novo. */
    fun progress(nowMinutes: Double): TripProgress {
        // No terminal o trem espera o horário de saída: passado dele, um
        // adiantamento medido na ida não vale mais.
        if (plan.viaTerminal && index >= plan.turnaroundIndex && delay < 0) delay = 0.0
        val started = startedAt ?: nowMinutes.also { startedAt = it }
        val since = lastGoodGps ?: started
        // Antes do primeiro sinal numa estação da viagem, a grade não sabe se a
        // pessoa já embarcou: não passa da partida. Com o GPS respondendo longe
        // da linha (ela ainda vai até a estação), espera; só se o GPS sumir
        // (começou já no túnel) a grade volta a andar. Na simulação não há GPS.
        val lostLimit = lostAfter()
        val gpsAlive = nowMinutes - since < lostLimit
        val waitingFirstFix = !plan.simulated && !seenAtStation && gpsAlive
        // Já embarcado e com o satélite respondendo, só o GPS faz a viagem andar:
        // cada estação aparece no raio dele. Enquanto o metrô não chega à
        // próxima, o atraso é no mínimo o que já passou do horário dela.
        val holding = !plan.simulated && seenAtStation && satelliteAlive(nowMinutes)
        // Com o Wi-Fi da estação aparecendo agora, o metrô está nela: a grade não
        // passa. Parado além do normal, o atraso cresce (pela última leitura, não
        // pelo relógio: depois dela o metrô pode já ter saído).
        val wifiHold = if (!plan.simulated && wifiWithin(nowMinutes, WIFI_HOLD_MINUTES)) wifiIndex else null
        val seen = lastWifi
        if (wifiHold != null && wifiHold > 0 && seen != null) {
            val late = seen - plan.stops[wifiHold].expected - WIFI_STALL_MINUTES
            if (late > delay && late <= MAX_DELAY_MINUTES) delay = late
        }
        if (holding) {
            plan.stops.getOrNull(index + 1)?.let { next ->
                val late = nowMinutes - next.expected
                if (late > delay && late <= MAX_DELAY_MINUTES) delay = late
            }
        }
        // No túnel, sem satélite, depois de o GPS ter visto o metrô andando (já
        // fora da origem), adianta: o aviso tem de vir cedo, nunca tarde. Na
        // superfície o GPS falha pouco e o metrô não recupera tempo assim. O
        // destino não adianta (10/11: "Você chegou" com a pessoa ainda no metrô),
        // a não ser que o aviso de descida seja nele mesmo.
        val moving = (lastStationFix?.first ?: 0) >= 1
        // Com o Wi-Fi das estações medindo o atraso no próprio túnel, não adianta.
        val wifiRecent = lastWifi?.let { nowMinutes - it < WIFI_TRUST_MINUTES } == true
        val early = if (!plan.simulated && moving && !holding && !wifiRecent) TUNNEL_EARLY_MINUTES else 0.0
        val lastIndex = plan.stops.lastIndex
        fun earlyAt(i: Int) = if (plan.stops[i].underground && (i < lastIndex || plan.alertIndex >= lastIndex)) early else 0.0
        val bySchedule = when {
            waitingFirstFix || holding -> -1
            else -> plan.stops.indices.lastOrNull { plan.stops[it].expected + delay - earlyAt(it) <= nowMinutes } ?: -1
        }
        val capped = if (wifiHold != null) min(bySchedule, wifiHold) else bySchedule
        if (capped > index) {
            index = capped
            lastFix = if (plan.simulated) TripFix.SIMULATED else TripFix.SCHEDULE
        }
        // Mudou aqui: a grade andou (com o atraso), ou o atraso cresceu parado (Wi-Fi ou GPS).
        noteChange(
            when {
                wifiHold != null -> "wifi_stall"
                holding -> "gps_hold"
                else -> "schedule"
            },
            nowMinutes,
            "capped_by_wifi" to (wifiHold != null && bySchedule > wifiHold), "tunnel_early" to (early > 0),
        )
        if (departedAt == null && index >= 1) departedAt = plan.stops[0].scheduled + delay
        val silent = if (plan.simulated) 0.0 else nowMinutes - since
        val lost = silent >= lostLimit
        // A estação vista pelo Wi-Fi há pouco vale como posição: não está "sem GPS".
        val wifiFresh = lastWifi?.let { nowMinutes - it < WIFI_FRESH_MINUTES } == true
        return TripProgress(
            index = index,
            // Sem GPS, a posição é presumida, mesmo que a estação tenha vindo dele.
            fix = when {
                lastFix == TripFix.WIFI && !wifiFresh -> TripFix.SCHEDULE
                lost && lastFix == TripFix.GPS -> TripFix.SCHEDULE
                else -> lastFix
            },
            delayMinutes = delay,
            arrivalMinutes = plan.destination.expected + delay,
            gpsSilentMinutes = silent.takeIf { lost && !wifiFresh },
            departureMinutes = departedAt,
        )
    }

    companion object {
        /**
         * Padrão: sem posição boa por 1 minuto (12 tentativas, uma a cada 5 s),
         * o GPS é dado como inalcançável. Ajustável nas configurações. É menos que o tempo entre duas estações
         * (~2 min), então o aviso aparece antes de a estimativa errar de estação.
         */
        const val GPS_LOST_MINUTES = 1.0

        private const val MAX_ACCURACY_METERS = 150f
        /** Rede de celular no túnel: até isto ainda serve para andar para a frente. */
        const val LOOSE_ACCURACY_METERS = 300f
        /** Sem satélite, a estimativa adianta isto (no túnel o metrô recupera tempo). */
        const val TUNNEL_EARLY_MINUTES = 1.5
        /** Indo para estação subterrânea, sem posição boa por isto o GPS está perdido. */
        const val TUNNEL_LOST_MINUTES = 0.5
        private const val STATION_RADIUS_METERS = 300.0
        private const val CONFIDENT_ACCURACY_METERS = 40f
        private const val CONFIDENT_RADIUS_METERS = 150.0
        private const val MAX_DELAY_MINUTES = 30.0
        /** Wi-Fi: no máximo tantas estações à frente da atual (JK e Padre Cícero não têm rede). */
        const val WIFI_MAX_AHEAD = 3
        /**
         * Wi-Fi: a rede aparece uns 10–25 s depois de o metrô parar (02/12/2026). As medidas de
         * 29/12/2026 dizem 8 s ANTES; onde há tempo medido vale [StopTiming.wifiLeadSeconds].
         * As outras linhas ficam com este até terem medida: corrigir só isto piora a previsão.
         */
        const val WIFI_LAG_MINUTES = 0.25
        /** Wi-Fi: a estação vista vale como posição por este tempo. */
        const val WIFI_FRESH_MINUTES = 1.0
        /**
         * Wi-Fi visto há menos que isto: o metrô está na estação dele e a grade não
         * passa. As buscas chegam a cada ~6 s (99% em até 13 s, 02/12/2026); a rede
         * some com a saída do metrô.
         */
        const val WIFI_HOLD_MINUTES = 0.25
        /** Estação para trás pelo Wi-Fi: a 2ª leitura dela tem de vir até este tempo depois da 1ª. */
        const val WIFI_BACK_CONFIRM_MINUTES = 0.5
        /**
         * Tempo normal com a rede da estação à vista (chegada + plataforma); passado
         * disso, é atraso. No túnel ela fica à vista de 1 a 1,7 min (04/12/2026).
         */
        const val WIFI_STALL_MINUTES = 1.5
        /** Wi-Fi visto há menos que isto: o túnel não adianta ([TUNNEL_EARLY_MINUTES]). */
        const val WIFI_TRUST_MINUTES = 5.0
        /** Registro de testes: o atraso tem de mudar ao menos isto para ser anotado sozinho. */
        const val DECISION_DELAY_STEP = 0.3
        /** Posição de satélite com menos que isso faz a da rede ser ignorada. */
        private const val PREFER_SATELLITE_MINUTES = 0.25
    }
}
