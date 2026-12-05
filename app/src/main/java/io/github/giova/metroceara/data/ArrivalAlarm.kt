package io.github.giova.metroceara.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * Modo alarme (ideia de 03/12/2026): para o dia a dia, sem acompanhar a viagem.
 * Ao apertar o botão, os sensores ligam só até perceber a partida do metrô; com a
 * hora real da partida, o app soma o tempo de percurso da tabela e marca um aviso
 * antes da estação de descer. O modo viagem é outra coisa: acessibilidade, estação
 * por estação, com a maior precisão possível.
 *
 * Um alarme cobre um trecho sem integração: numa viagem com integração ele avisa
 * antes da estação de troca (descer em Parangaba), e a pessoa aperta de novo no
 * trecho seguinte.
 *
 * Conferência (05/12/2026): o deslocamento medido na partida deriva 3–4 min numa
 * viagem longa (campo de 02/12). Uns minutos antes do aviso, os sensores ligam de
 * novo por pouco tempo, veem onde o metrô está e acertam a hora do aviso. A pessoa
 * também pode pedir isso ("Conferir agora").
 */
data class ArrivalAlarm(
    val id: String,
    /** Dia da viagem, `yyyy-MM-dd` em Fortaleza. */
    val date: String,
    val routeId: String,
    val routeName: String,
    val headsign: String,
    /** Da estação de partida até a de descer, com os horários do metrô escolhido. */
    val stops: List<TripStop>,
    /** A estação de descer é de integração (o roteiro continua em outra linha). */
    val transfer: Boolean,
    /** A estação em [stops] em que o aviso toca. */
    val alertIndex: Int,
    val pressedAt: Long,
    /** Até quando os sensores procuram a partida; depois disso vale a tabela. */
    val measureUntil: Long,
    /** A medida: hora real ([anchorAt]) em que o metrô estava no ponto [anchorScheduled] da tabela. */
    val anchorScheduled: Double? = null,
    val anchorAt: Long? = null,
    /** Como a partida foi percebida ("gps+motion", "wifi", "tabela"…), para o registro. */
    val method: String? = null,
    /** Hora em que o aviso toca (ou tocou); `null` enquanto mede. */
    val fireAt: Long? = null,
    /** Quantas vezes a pessoa disse "Ainda não cheguei". */
    val snoozes: Int = 0,
    /** Hora da conferência automática; `null` sem conferência marcada (ou já feita). */
    val checkAt: Long? = null,
    /** Conferindo agora, com os sensores ligados, até esta hora. */
    val checkUntil: Long? = null,
    /** A última conferência que achou o metrô: quando e como ("gps", "wifi"). */
    val checkedAt: Long? = null,
    val checkMethod: String? = null,
) {
    val target: TripStop get() = stops.last()
    val measuring: Boolean get() = fireAt == null
    val checking: Boolean get() = checkUntil != null

    /** Dá para conferir: o aviso está marcado, ainda não tocou e não houve "Ainda não cheguei". */
    fun canCheck(now: Long): Boolean = fireAt != null && fireAt > now && snoozes == 0

    /** Minutos de atraso (positivo) ou de adiantamento (negativo) medidos sobre a tabela. */
    fun delayMinutes(): Double? {
        val scheduled = anchorScheduled ?: return null
        val at = anchorAt ?: return null
        return (at - millisAt(date, 0)) / 60_000.0 - scheduled
    }

    /** Chegada prevista na estação de descer, já com o atraso medido. */
    fun expectedArrival(): Long? {
        val scheduled = anchorScheduled ?: return null
        val at = anchorAt ?: return null
        return ArrivalAlarmMath.timeAt(at, scheduled, target.scheduled.toDouble())
    }

    fun toJson(): String = JSONObject()
        .put("id", id).put("date", date).put("routeId", routeId).put("routeName", routeName)
        .put("headsign", headsign).put("transfer", transfer).put("alertIndex", alertIndex)
        .put("pressedAt", pressedAt).put("measureUntil", measureUntil)
        .put("anchorScheduled", anchorScheduled ?: JSONObject.NULL)
        .put("anchorAt", anchorAt ?: JSONObject.NULL)
        .put("method", method ?: JSONObject.NULL)
        .put("fireAt", fireAt ?: JSONObject.NULL)
        .put("snoozes", snoozes)
        .put("checkAt", checkAt ?: JSONObject.NULL)
        .put("checkUntil", checkUntil ?: JSONObject.NULL)
        .put("checkedAt", checkedAt ?: JSONObject.NULL)
        .put("checkMethod", checkMethod ?: JSONObject.NULL)
        .put("stops", JSONArray().apply {
            stops.forEach {
                put(JSONObject().put("id", it.stopId).put("name", it.name).put("lat", it.lat)
                    .put("lon", it.lon).put("t", it.scheduled).put("under", it.underground))
            }
        })
        .toString()

    companion object {
        fun fromJson(json: String): ArrivalAlarm? = runCatching {
            val o = JSONObject(json)
            val array = o.getJSONArray("stops")
            ArrivalAlarm(
                id = o.getString("id"),
                date = o.getString("date"),
                routeId = o.getString("routeId"),
                routeName = o.getString("routeName"),
                headsign = o.getString("headsign"),
                stops = (0 until array.length()).map { i ->
                    val s = array.getJSONObject(i)
                    TripStop(s.getString("id"), s.getString("name"), s.getDouble("lat"), s.getDouble("lon"),
                        s.getInt("t"), s.optBoolean("under", false))
                },
                transfer = o.optBoolean("transfer", false),
                alertIndex = o.getInt("alertIndex"),
                pressedAt = o.getLong("pressedAt"),
                measureUntil = o.getLong("measureUntil"),
                anchorScheduled = if (o.isNull("anchorScheduled")) null else o.getDouble("anchorScheduled"),
                anchorAt = if (o.isNull("anchorAt")) null else o.getLong("anchorAt"),
                method = if (o.isNull("method")) null else o.getString("method"),
                fireAt = if (o.isNull("fireAt")) null else o.getLong("fireAt"),
                snoozes = o.optInt("snoozes", 0),
                checkAt = o.optLongOrNull("checkAt"),
                checkUntil = o.optLongOrNull("checkUntil"),
                checkedAt = o.optLongOrNull("checkedAt"),
                checkMethod = if (o.isNull("checkMethod")) null else o.getString("checkMethod"),
            )
        }.getOrNull()

        private fun JSONObject.optLongOrNull(key: String): Long? = if (!has(key) || isNull(key)) null else getLong(key)
    }
}

/** As contas do modo alarme, sem Android: dá para testar. */
object ArrivalAlarmMath {

    /**
     * A conferência olha primeiro o Wi-Fi: alguma estação do caminho depois da
     * partida tem rede ([wifiStations]). Sem nenhuma (VLT Nordeste), o GPS liga
     * logo.
     */
    fun wifiFirst(stops: List<TripStop>, wifiStations: Set<String>): Boolean =
        stops.drop(1).any { JourneyPlanner.plainName(it.name) in wifiStations }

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

    /** A hora real em que o metrô passa pelo ponto [scheduled] da tabela, sabendo que passou por [anchorScheduled] em [anchorAt]. */
    fun timeAt(anchorAt: Long, anchorScheduled: Double, scheduled: Double): Long =
        anchorAt + ((scheduled - anchorScheduled) * 60_000.0).toLong()

    /**
     * Quando conferir: [beforeMinutes] antes do aviso marcado ([fireAt]). Sem
     * conferência (`null`) se ela estiver desligada (0) ou se cairia perto demais
     * de agora: aí a medida da partida ainda vale.
     */
    fun checkAt(fireAt: Long, now: Long, beforeMinutes: Int): Long? {
        if (beforeMinutes <= 0) return null
        return (fireAt - beforeMinutes * 60_000L).takeIf { it - now >= MIN_CHECK_AHEAD_MS }
    }

    /**
     * O aviso depois da conferência: se o metrô está mais adiantado, o aviso vem
     * antes, sempre; se está mais atrasado, só atrasa o aviso passando de
     * [LATER_TOLERANCE_MS]. Avisar cedo incomoda menos que passar da estação.
     */
    fun recheckedFire(oldFire: Long, newFire: Long): Long =
        if (newFire < oldFire || newFire - oldFire > LATER_TOLERANCE_MS) newFire else oldFire

    /** Uma conferência marcada a menos que isto de agora não vale a pena. */
    const val MIN_CHECK_AHEAD_MS = 3 * 60_000L
    /** Atraso a mais que a conferência ignora (o aviso não fica mais tarde por tão pouco). */
    const val LATER_TOLERANCE_MS = 2 * 60_000L

    /** Duração do trecho pela tabela, em minutos: o botão só aparece em viagens longas. */
    fun durationMinutes(stops: List<TripStop>): Int =
        if (stops.size < 2) 0 else stops.last().scheduled - stops.first().scheduled

    /**
     * O ponto da tabela (minutos, com fração) mais perto da posição, se ela fica
     * em cima da linha (ir de uma estação à outra passando por ela custa no máximo
     * [maxDetourMeters] a mais): entre duas estações, a proporção da distância.
     * `null` longe da linha.
     */
    fun scheduledAt(stops: List<TripStop>, lat: Double, lon: Double, maxDetourMeters: Double = 300.0): Double? {
        var best: Pair<Double, Double>? = null // desvio, minutos
        for (i in 0 until stops.lastIndex) {
            val a = stops[i]
            val b = stops[i + 1]
            val da = distanceMeters(a.lat, a.lon, lat, lon)
            val db = distanceMeters(lat, lon, b.lat, b.lon)
            val ab = distanceMeters(a.lat, a.lon, b.lat, b.lon)
            val detour = da + db - ab
            if (best == null || detour < best.first) {
                val f = if (da + db == 0.0) 0.0 else da / (da + db)
                best = detour to (a.scheduled + f * (b.scheduled - a.scheduled))
            }
        }
        return best?.takeIf { it.first <= maxDetourMeters }?.second
    }
}

/**
 * Percebe a partida do metrô com mais de um sensor, para não tomar a pessoa
 * andando na plataforma (ou desistindo e saindo da estação) pela arrancada:
 * - **GPS**: depois de visto na estação, mais de [LEAVE_METERS] dela, em cima da
 *   linha e rápido (mais que a pé);
 * - **movimento**: o acelerômetro balançando por [MOTION_SECONDS] seguidos;
 * - **Wi-Fi do Metrofor**: a rede da estação some.
 * Dois deles juntos = partiu, na hora do primeiro. Sozinhos e certos: o Wi-Fi de
 * outra estação do caminho, ou o GPS já longe, rápido e em cima da linha (a
 * pessoa apertou dentro do metrô).
 */
class DepartureDetector(private val stops: List<TripStop>) {

    data class Anchor(val scheduled: Double, val at: Long, val method: String)

    private val origin = stops.first()
    private var atOriginUntil: Long? = null
    private var lastFix: Triple<Double, Double, Long>? = null
    private var gpsVote: Long? = null
    private var movingSince: Long? = null
    private var motionVote: Long? = null
    private var originWifiSeen: Long? = null
    private var wifiVote: Long? = null

    /** Uma posição. [speed] em m/s, se o GPS souber. */
    fun gps(lat: Double, lon: Double, accuracy: Float, speed: Float?, at: Long): Anchor? {
        if (accuracy > MAX_ACCURACY) return null
        val previous = lastFix
        lastFix = Triple(lat, lon, at)
        val fromOrigin = distanceMeters(origin.lat, origin.lon, lat, lon)
        if (fromOrigin <= AT_STATION_METERS) {
            atOriginUntil = at
            gpsVote = null
            return null
        }
        // A velocidade do GPS pode vir zerada ou atrasada: vale a maior entre ela e a
        // calculada entre esta posição e a anterior.
        val measured = previous?.let { (pLat, pLon, pAt) ->
            val seconds = (at - pAt) / 1000.0
            if (seconds <= 0) null else distanceMeters(pLat, pLon, lat, lon) / seconds
        }
        if (speed == null && measured == null) return null
        val pace = maxOf(speed?.toDouble() ?: 0.0, measured ?: 0.0)
        if (pace < MIN_TRAIN_SPEED) return null
        val scheduled = ArrivalAlarmMath.scheduledAt(stops, lat, lon) ?: return null
        // Já longe e rápido em cima da linha: está no metrô (apertou dentro dele).
        if (fromOrigin >= SURE_METERS) return Anchor(scheduled, at, "gps")
        if (fromOrigin >= LEAVE_METERS) {
            val left = atOriginUntil ?: return null // nunca esteve na estação: pode estar chegando a ela
            if (gpsVote == null) gpsVote = left
        }
        return decide()
    }

    /** O acelerômetro: [moving] = balançando como metrô andando nos últimos segundos. */
    fun motion(moving: Boolean, at: Long): Anchor? {
        if (!moving) {
            movingSince = null
            motionVote = null
            return null
        }
        val since = movingSince ?: at.also { movingSince = it }
        if (at - since >= MOTION_SECONDS * 1000L && motionVote == null) motionVote = since
        return decide()
    }

    /** Uma estação reconhecida pelo Wi-Fi do Metrofor (ou nenhuma, [station] `null`). */
    fun wifi(station: String?, at: Long): Anchor? {
        val name = station?.let(JourneyPlanner::plainName)
        if (name != null) {
            val index = stops.indexOfFirst { JourneyPlanner.plainName(it.name) == name }
            if (index == 0) {
                originWifiSeen = at
                wifiVote = null
                return null
            }
            // Outra estação do caminho: já está no metrô, e ali é a medida.
            if (index > 0) return Anchor(stops[index].scheduled.toDouble(), at, "wifi")
        }
        val seen = originWifiSeen
        if (seen != null && at - seen >= WIFI_GONE_SECONDS * 1000L && wifiVote == null) wifiVote = seen
        return decide()
    }

    private fun decide(): Anchor? {
        val votes = listOfNotNull(gpsVote?.let { "gps" to it }, motionVote?.let { "motion" to it }, wifiVote?.let { "wifi" to it })
        if (votes.size < 2) return null
        return Anchor(origin.scheduled.toDouble(), votes.minOf { it.second }, votes.joinToString("+") { it.first })
    }

    companion object {
        const val MAX_ACCURACY = 60f
        const val AT_STATION_METERS = 120.0
        const val LEAVE_METERS = 200.0
        const val SURE_METERS = 500.0
        /** Mais que isto (m/s, ~18 km/h) não é a pé. */
        const val MIN_TRAIN_SPEED = 5.0
        const val MOTION_SECONDS = 20
        const val WIFI_GONE_SECONDS = 60
    }
}

/**
 * A conferência no meio da viagem: onde o metrô está agora. Diferente da partida,
 * aqui uma leitura boa basta, e o metrô pode estar parado numa estação (ali a
 * medida é ainda melhor). O acelerômetro não diz onde, então não entra.
 */
class PositionCheck(private val stops: List<TripStop>) {

    /** Uma posição recente e boa, em cima da linha: o ponto da tabela em que o metrô está. */
    fun gps(lat: Double, lon: Double, accuracy: Float, at: Long): DepartureDetector.Anchor? {
        if (accuracy > DepartureDetector.MAX_ACCURACY) return null
        val scheduled = ArrivalAlarmMath.scheduledAt(stops, lat, lon) ?: return null
        return DepartureDetector.Anchor(scheduled, at, "gps")
    }

    /** O Wi-Fi de uma estação do caminho (a rede aparece com o metrô parado nela). */
    fun wifi(station: String?, at: Long): DepartureDetector.Anchor? {
        val name = station?.let(JourneyPlanner::plainName) ?: return null
        val index = stops.indexOfFirst { JourneyPlanner.plainName(it.name) == name }
        if (index < 0) return null
        return DepartureDetector.Anchor(stops[index].scheduled.toDouble(), at, "wifi")
    }
}

/** O alarme marcado (um só por vez), guardado no aparelho. */
object ArrivalAlarmStore {
    private val state = MutableStateFlow<ArrivalAlarm?>(null)
    private var loaded = false

    fun flow(context: Context): StateFlow<ArrivalAlarm?> {
        if (!loaded) {
            loaded = true
            state.value = prefs(context).getString(KEY, null)?.let(ArrivalAlarm::fromJson)
        }
        return state.asStateFlow()
    }

    fun get(context: Context): ArrivalAlarm? = flow(context).value

    fun put(context: Context, alarm: ArrivalAlarm) {
        prefs(context).edit().putString(KEY, alarm.toJson()).apply()
        state.value = alarm
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY).apply()
        state.value = null
    }

    private const val KEY = "alarm"
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("metrofor_arrival_alarm", Context.MODE_PRIVATE)
}

/** Para a margem do aviso: nunca antes da partida, nunca depois da chegada. */
internal fun clampFire(fireAt: Long, now: Long, arrival: Long): Long = max(now + 1_000L, min(fireAt, arrival))
