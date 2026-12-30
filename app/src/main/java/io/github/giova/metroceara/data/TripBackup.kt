package io.github.giova.metroceara.data

import android.content.Context
import org.json.JSONObject

/**
 * A viagem em andamento, guardada no celular. Se o Android fechar o app no caminho, o
 * relógio do sistema ainda toca o aviso ([io.github.giova.metroceara.trip.TripAlarmReceiver])
 * com o que está aqui, e ao abrir o app de novo a viagem continua de onde parou.
 */
data class SavedTrip(
    val plan: TripPlan,
    /** A última estação alcançada e o atraso, para o estimador ([TripEstimator.resumeFrom]). */
    val index: Int,
    val delayMinutes: Double,
    /** O aviso de descer deste trecho já tocou. */
    val alerted: Boolean,
    /** Quando o relógio do sistema toca; `null` = nada marcado. */
    val fireAt: Long?,
    /** Chegada prevista na estação de descer deste trecho. */
    val arrivalAt: Long,
) {
    /** Ainda vale: a chegada prevista não passou há mais de [giveUpMinutes]. */
    fun isRunning(now: Long, giveUpMinutes: Int): Boolean = now < arrivalAt + giveUpMinutes * 60_000L

    /** Mudou o bastante para gravar e marcar o relógio de novo. */
    fun differsFrom(old: SavedTrip?): Boolean = old == null || plan != old.plan || index != old.index ||
        alerted != old.alerted || (fireAt == null) != (old.fireAt == null) ||
        kotlin.math.abs((fireAt ?: 0L) - (old.fireAt ?: 0L)) >= STEP_MILLIS ||
        kotlin.math.abs(arrivalAt - old.arrivalAt) >= STEP_MILLIS

    fun toJson(): String = JSONObject()
        .put("plan", plan.toJson()).put("index", index).put("delay", delayMinutes).put("alerted", alerted)
        .put("fireAt", fireAt ?: JSONObject.NULL).put("arrivalAt", arrivalAt).toString()

    companion object {
        /** Mudança menor que isto não mexe no relógio já marcado. */
        const val STEP_MILLIS = 20_000L

        fun fromJson(json: String): SavedTrip? = runCatching {
            val o = JSONObject(json)
            SavedTrip(
                plan = TripPlan.fromJson(o.getString("plan"))!!,
                index = o.getInt("index"), delayMinutes = o.getDouble("delay"), alerted = o.getBoolean("alerted"),
                fireAt = if (o.isNull("fireAt")) null else o.getLong("fireAt"), arrivalAt = o.getLong("arrivalAt"),
            )
        }.getOrNull()
    }
}

object TripBackup {
    private const val KEY = "trip"
    private var last: SavedTrip? = null

    fun load(context: Context): SavedTrip? = prefs(context).getString(KEY, null)?.let(SavedTrip::fromJson)

    /** Grava se mudou; diz se gravou. */
    fun save(context: Context, trip: SavedTrip): Boolean {
        if (!trip.differsFrom(last)) return false
        last = trip
        prefs(context).edit().putString(KEY, trip.toJson()).apply()
        return true
    }

    /** A próxima gravação vale mesmo sem mudança (o relógio disparou e precisa ser marcado de novo). */
    fun forget() {
        last = null
    }

    fun clear(context: Context) {
        last = null
        prefs(context).edit().remove(KEY).apply()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("metrofor_trip", Context.MODE_PRIVATE)
}
