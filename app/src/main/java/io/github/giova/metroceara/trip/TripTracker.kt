package io.github.giova.metroceara.trip

import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import io.github.giova.metroceara.data.AppSettings
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.JourneyPlanner
import io.github.giova.metroceara.data.SettingsStore
import io.github.giova.metroceara.data.TripBackup
import io.github.giova.metroceara.data.TripRail
import io.github.giova.metroceara.data.TripPlan
import io.github.giova.metroceara.data.TripProgress
import io.github.giova.metroceara.data.nowMinutes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Uma viagem em andamento, como a tela e a notificação a mostram. */
data class ActiveTrip(
    val plan: TripPlan,
    val progress: TripProgress,
    val alerted: Boolean,
    val arrived: Boolean,
    /**
     * Quando o metrô saiu da origem da viagem (do primeiro trecho, num roteiro
     * com integração), corrigido pelo GPS; `null` = ainda não saiu.
     */
    val departedMinutes: Double? = null,
    /**
     * A localização do celular está desligada: sem ela o Android não dá GPS nem mostra
     * o Wi-Fi ao app, e a viagem segue só pela tabela (10/12/2026).
     */
    val locationOff: Boolean = false,
)

/** A viagem que acabou de chegar ao destino, para a tela de chegada. */
data class TripArrival(
    val routeId: String,
    val origin: String,
    val destination: String,
    val departure: Int,
    val arrival: Int,
    val stations: Int,
    val simulated: Boolean,
    val atMillis: Long,
) {
    val durationMinutes: Int get() = (arrival - departure + 24 * 60) % (24 * 60)

    /** Quem abre o app horas depois de chegar não precisa do resumo. */
    fun isRecent(nowMillis: Long): Boolean = nowMillis - atMillis < SHOWN_MILLIS

    companion object {
        private const val SHOWN_MILLIS = 30 * 60_000L

        fun from(trip: ActiveTrip, now: Int, nowMillis: Long): TripArrival {
            val plan = trip.plan
            return TripArrival(
                routeId = plan.routeId,
                origin = plan.journey?.originName ?: JourneyPlanner.plainName(plan.origin.name),
                destination = JourneyPlanner.plainName(plan.destination.name),
                // A saída de verdade (10/11: o resumo dizia o metrô planejado das
                // 13:24, mas ele pegou o anterior, e a viagem "durou" 14 min).
                departure = trip.departedMinutes?.let { kotlin.math.round(it).toInt() }
                    ?: plan.journey?.legs?.first()?.departure ?: plan.origin.scheduled,
                arrival = now,
                stations = TripRail.build(plan, trip.progress, lineHex = "").stationsRidden,
                simulated = plan.simulated,
                atMillis = nowMillis,
            )
        }
    }
}

/**
 * Ponte entre o [TripService] e a interface: o serviço publica o estado aqui,
 * as telas observam. Também guarda como a pessoa deixou a viagem da última vez: com o
 * trajeto aberto ou recolhido, e com a voz ligada ou não.
 */
object TripTracker {

    private val _active = MutableStateFlow<ActiveTrip?>(null)
    val active: StateFlow<ActiveTrip?> = _active.asStateFlow()

    private val _arrival = MutableStateFlow<TripArrival?>(null)
    /** A última chegada, até a pessoa sair da tela de chegada ou começar outra viagem. */
    val arrival: StateFlow<TripArrival?> = _arrival.asStateFlow()

    private val _voice = MutableStateFlow<Boolean?>(null)
    private val _expanded = MutableStateFlow<Boolean?>(null)

    internal fun publish(trip: ActiveTrip?) {
        // Só na passagem para "chegou": depois disso o serviço ainda publica por alguns segundos.
        if (trip?.arrived == true && _active.value?.arrived != true) {
            _arrival.value = TripArrival.from(trip, nowMinutes(), System.currentTimeMillis())
        }
        // A tabela disse que chegou e o Wi-Fi viu o metrô ainda na estação de antes.
        if (trip?.arrived == false) _arrival.value = null
        _active.value = trip
    }

    fun dismissArrival() {
        _arrival.value = null
    }

    fun start(context: Context, plan: TripPlan) {
        _arrival.value = null
        val intent = Intent(context, TripService::class.java)
            .setAction(TripService.ACTION_START)
            .putExtra(TripService.EXTRA_PLAN, plan.toJson())
        ContextCompat.startForegroundService(context, intent)
    }

    /** Havia uma viagem quando o Android fechou o app: continua de onde parou. */
    fun resume(context: Context, giveUpMinutes: Int) {
        if (_active.value != null) return
        val saved = TripBackup.load(context) ?: return
        if (!saved.isRunning(System.currentTimeMillis(), giveUpMinutes)) {
            TripBackup.clear(context)
            TripAlarmScheduler.schedule(context, null)
            return
        }
        DevLog.log("trip_resume", "to" to saved.plan.destination.name, "index" to saved.index)
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, TripService::class.java).setAction(TripService.ACTION_RESUME))
        }
    }

    fun stop(context: Context) {
        context.startService(Intent(context, TripService::class.java).setAction(TripService.ACTION_STOP))
    }

    /** A voz: fala cada estação, o aviso e a chegada (desligada até a pessoa ligar). */
    fun voice(context: Context): StateFlow<Boolean?> {
        if (_voice.value == null) _voice.value = prefs(context).getBoolean(KEY_VOICE, false)
        return _voice
    }

    fun isVoiceEnabled(context: Context): Boolean = voice(context).value ?: false

    fun setVoice(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_VOICE, enabled) }
        _voice.value = enabled
        DevLog.log("trip_option", "option" to "voice", "on" to enabled)
    }

    /**
     * O trajeto aberto (o trilho) ou recolhido (o app livre). Começa recolhido e lembra a
     * última escolha; quem já usava a voz de cada estação começa com ele aberto.
     */
    fun expanded(context: Context): StateFlow<Boolean?> {
        if (_expanded.value == null) _expanded.value = prefs(context).getBoolean(KEY_EXPANDED, isVoiceEnabled(context))
        return _expanded
    }

    fun isExpanded(context: Context): Boolean = expanded(context).value ?: false

    fun setExpanded(context: Context, open: Boolean) {
        prefs(context).edit { putBoolean(KEY_EXPANDED, open) }
        _expanded.value = open
        DevLog.log("trip_option", "option" to "expanded", "on" to open)
    }

    /**
     * Uma vez, ao atualizar para a versão com um modo só (30/12/2026): quem tinha o som do
     * modo viagem desligado fica com "Só vibrar", e o aviso marcado no modo alarme antigo,
     * que não existe mais, sai da tela e do celular.
     */
    fun migrate(context: Context) {
        val prefs = prefs(context)
        if (prefs.contains(KEY_OLD_SOUND)) {
            if (!prefs.getBoolean(KEY_OLD_SOUND, true)) {
                SettingsStore.save(context, SettingsStore.get(context).copy(alarmSound = AppSettings.ALARM_SOUND_VIBRATE))
            }
            prefs.edit { remove(KEY_OLD_SOUND) }
        }
        val old = context.getSharedPreferences("metrofor_arrival_alarm", Context.MODE_PRIVATE)
        if (old.all.isNotEmpty()) {
            old.edit { clear() }
            NotificationManagerCompat.from(context).apply {
                cancel(3101)
                cancel(3102)
            }
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("metrofor_prefs", Context.MODE_PRIVATE)

    private const val KEY_OLD_SOUND = "trip_alert_sound"
    /** A opção de antes, "Avisar cada estação (voz)": quem a ligou continua com a voz. */
    private const val KEY_VOICE = "trip_station_alerts"
    private const val KEY_EXPANDED = "trip_expanded"
}
