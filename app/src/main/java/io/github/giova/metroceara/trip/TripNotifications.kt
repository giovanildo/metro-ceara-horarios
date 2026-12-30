package io.github.giova.metroceara.trip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import io.github.giova.metroceara.MainActivity
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.AppSettings
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.SavedTrip
import io.github.giova.metroceara.data.SettingsStore
import io.github.giova.metroceara.data.TripFix
import io.github.giova.metroceara.data.TripJourney
import io.github.giova.metroceara.data.TripPlan
import io.github.giova.metroceara.data.TripTransfer
import io.github.giova.metroceara.data.formatTime
import io.github.giova.metroceara.data.lineWithArticle
import io.github.giova.metroceara.data.vehicleName
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Canais e notificações da viagem.
 *
 * O som de um canal não pode ser mudado depois de criado, então o aviso de descer tem
 * três canais: som curto e vibração leve (o padrão), só vibração e o toque de alarme.
 * Quem escolhe é Configurações › Avisos ([AppSettings.alarmSound]).
 */
internal object TripNotifications {

    /** O aviso de cada estação diz quantas faltam só nesta (veja [stationDetail]). */
    private const val COUNT_AT_STATIONS_LEFT = 3
    const val ONGOING_ID = 1001
    private const val ALERT_ID = 1002
    private const val STATION_ID = 1003
    private const val MISSED_ID = 1004
    private const val MOTION_GOAL_ID = 1006

    private const val CHANNEL_ONGOING = "trip_ongoing"
    /** Com o toque de alarme: o canal de sempre, para quem já mexeu nele no Android. */
    private const val CHANNEL_ALERT = "arrival_alarm"
    /** Som curto de notificação e vibração leve (05/12/2026, o padrão). */
    private const val CHANNEL_ALERT_SOFT = "arrival_alarm_soft"
    /** Só vibração, sem som. */
    private const val CHANNEL_ALERT_VIBRATE = "arrival_alarm_vibrate"
    private const val CHANNEL_STATION = "trip_station"
    /** Canais que não existem mais: apagados ao criar os de agora. */
    private val OLD_CHANNELS = listOf(
        "trip_alert_sound", "trip_alert_soft", "trip_alert_silent", "trip_review", "arrival_alarm_status",
    )

    private val VIBRATION = longArrayOf(0, 600, 300, 600, 300, 900)
    private val VIBRATION_SOFT = longArrayOf(0, 180, 120, 180)
    /** Sem som, a vibração é o aviso todo: três toques médios, para não passar batido. */
    private val VIBRATION_ONLY = longArrayOf(0, 400, 250, 400, 250, 400)
    private const val STATION_TIMEOUT_MILLIS = 60_000L

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ONGOING,
                context.getString(R.string.trip_channel_ongoing),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        fun alertChannel(id: String, name: Int, sound: Uri?, usage: Int, vibration: LongArray) = manager.createNotificationChannel(
            NotificationChannel(id, context.getString(name), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(sound, sound?.let {
                    AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                })
                enableVibration(true)
                vibrationPattern = vibration
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        alertChannel(CHANNEL_ALERT, R.string.alarm_channel, alarmUri(), AudioAttributes.USAGE_ALARM, VIBRATION)
        alertChannel(CHANNEL_ALERT_SOFT, R.string.alarm_channel_soft, softUri(), AudioAttributes.USAGE_NOTIFICATION_EVENT, VIBRATION_SOFT)
        alertChannel(CHANNEL_ALERT_VIBRATE, R.string.alarm_channel_vibrate, null, 0, VIBRATION_ONLY)
        // Com a voz ligada, cada estação: som curto de notificação, não o de alarme.
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_STATION,
                context.getString(R.string.trip_channel_station),
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        OLD_CHANNELS.forEach(manager::deleteNotificationChannel)
    }

    /** O aviso no canal que a pessoa escolheu; antes do Android 8 o som vai na própria notificação. */
    private fun alertBuilder(context: Context): NotificationCompat.Builder {
        val (channel, vibration) = when (SettingsStore.get(context).alarmSound) {
            AppSettings.ALARM_SOUND_ALARM -> CHANNEL_ALERT to VIBRATION
            AppSettings.ALARM_SOUND_VIBRATE -> CHANNEL_ALERT_VIBRATE to VIBRATION_ONLY
            else -> CHANNEL_ALERT_SOFT to VIBRATION_SOFT
        }
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setVibrate(vibration)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .apply {
                when (channel) {
                    CHANNEL_ALERT -> setSound(alarmUri(), AudioManager.STREAM_ALARM)
                    CHANNEL_ALERT_SOFT -> setSound(softUri(), AudioManager.STREAM_NOTIFICATION)
                }
            }
    }

    /**
     * O que vem depois do nome da estação no aviso de cada estação: a chegada, ou
     * "Faltam 3 estações para X." só quando faltam [COUNT_AT_STATIONS_LEFT] — em
     * toda estação ficava repetitivo, e com 2 já vem o aviso de descida.
     */
    fun stationDetail(context: Context, trip: ActiveTrip): String? {
        val plan = trip.plan
        val index = trip.progress.index.coerceIn(0, plan.stops.lastIndex)
        val left = trip.progress.stationsLeft(plan)
        return when {
            index == plan.stops.lastIndex -> context.getString(R.string.trip_arrived, plan.destination.name)
            left == COUNT_AT_STATIONS_LEFT -> context.getString(
                R.string.trip_station_text,
                context.resources.getQuantityString(R.plurals.trip_left, left, left),
                plan.destination.name,
            )
            else -> null
        }
    }

    /** Aviso curto ao alcançar cada estação, quando a pessoa ligou essa opção. */
    fun station(context: Context, trip: ActiveTrip) {
        val plan = trip.plan
        val index = trip.progress.index.coerceIn(0, plan.stops.lastIndex)
        val text = stationDetail(context, trip)
        val notification = NotificationCompat.Builder(context, CHANNEL_STATION)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(
                if (trip.progress.presumed) {
                    context.getString(R.string.trip_station_presumed, plan.stops[index].name)
                } else {
                    plan.stops[index].name
                },
            )
            .apply { if (text != null) setContentText(text) }
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND)
            .setTimeoutAfter(STATION_TIMEOUT_MILLIS)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java).notifyLogged(STATION_ID, notification, "station")
        }
    }

    /**
     * No terminal de uma viagem "sentado pelo terminal": ficar no trem, que volta. [quiet]: sem som.
     * Devolve o texto, para a voz falar o mesmo.
     */
    fun turnaround(context: Context, trip: ActiveTrip, quiet: Boolean): String {
        val plan = trip.plan
        val terminal = plan.terminal ?: return ""
        // O trem não sai do terminal antes do horário: adiantamento não conta.
        val backAt = plan.stops[plan.turnaroundIndex + 1].scheduled + trip.progress.delayMinutes.coerceAtLeast(0.0)
        val title = context.getString(R.string.trip_turnaround_title, terminal.name, vehicleName(plan.routeName))
        val text = context.getString(R.string.trip_turnaround_text, formatTime(backAt.roundToInt()), plan.headsign)
        val notification = NotificationCompat.Builder(context, if (quiet) CHANNEL_ONGOING else CHANNEL_STATION)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .apply { if (!quiet) setDefaults(NotificationCompat.DEFAULT_SOUND) }
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java).notifyLogged(STATION_ID, notification, "turnaround")
        }
        return "$title. $text"
    }

    /**
     * Na chegada: "Você chegou a X." (com o lembrete dos pertences, se ligado).
     * Fica na barra depois que a viagem encerra. Devolve o texto, para a voz.
     */
    fun arrived(context: Context, trip: ActiveTrip, belongings: Boolean): String {
        val text = simulated(context, trip.plan, trip.plan.transfer?.let { transferArrived(context, trip.plan.destination.name, it) }
            ?: context.getString(
                if (belongings) R.string.trip_arrived_belongings else R.string.trip_arrived,
                trip.plan.destination.name,
            ))
        val notification = NotificationCompat.Builder(context, CHANNEL_STATION)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(trip.plan.destination.name)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java).notifyLogged(STATION_ID, notification, "arrived")
        }
        return text
    }

    /**
     * Na simulação, "(simulação)" no fim, para ninguém confundir com uma viagem de
     * verdade. No fim e não na frente: o relógio só mostra o começo do texto.
     */
    fun simulated(context: Context, plan: TripPlan, text: String): String =
        if (plan.simulated) text + " (" + context.getString(R.string.trip_sim).lowercase() + ")" else text

    /** "Desça em Parangaba e vá para a Linha Nordeste, 2 min a pé. VLT às 08:10, sentido Iate. Passagem grátis." */
    fun transferArrived(context: Context, station: String, t: TripTransfer): String =
        context.getString(
            R.string.trip_transfer_arrived, station, lineWithArticle(t.nextRoute), t.walkMinutes,
            vehicleName(t.nextRoute).replaceFirstChar { it.uppercase() }, formatTime(t.nextDeparture), t.nextHeadsign,
        ) + when (t.free) {
            true -> " " + context.getString(R.string.trip_transfer_free)
            false -> " " + context.getString(R.string.trip_transfer_paid)
            null -> ""
        }

    /** "Faltam 2 estações para Parangaba. Depois, Linha Nordeste às 08:10." */
    fun transferAlert(context: Context, trip: ActiveTrip): String {
        val left = trip.progress.stationsLeft(trip.plan)
        val t = trip.plan.transfer ?: return ""
        return context.getString(
            R.string.trip_transfer_alert_text,
            context.resources.getQuantityString(R.plurals.trip_left, left, left),
            trip.plan.destination.name, t.nextRoute, formatTime(t.nextDeparture),
        )
    }

    /**
     * "Você perdeu o VLT das 08:10. Próximo às 08:50, sentido Iate. Chega ao
     * Papicu às 09:20." Com o mesmo som e vibração do aviso de descida, ou sem som ([quiet]).
     */
    fun missed(context: Context, missed: TripPlan, next: TripPlan, quiet: Boolean): String {
        val vehicle = vehicleName(missed.routeName)
        val title = simulated(context, next, context.getString(R.string.trip_missed_title, vehicle, formatTime(missed.origin.scheduled)))
        val text = context.getString(
            R.string.trip_missed_text, formatTime(next.origin.scheduled), next.headsign,
            next.journey?.finalName ?: next.destination.name, formatTime(next.journey?.arrival ?: next.destination.scheduled),
        )
        val builder = if (quiet) {
            NotificationCompat.Builder(context, CHANNEL_ONGOING).setSmallIcon(R.drawable.ic_notification)
                .setAutoCancel(true).setContentIntent(openApp(context))
        } else {
            alertBuilder(context).setCategory(NotificationCompat.CATEGORY_NAVIGATION)
        }
        val notification = builder
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .build()
        // Espaço próprio: o aviso de descida do trecho novo (logo em seguida, num trecho curto) não o apaga.
        runCatching { context.getSystemService(NotificationManager::class.java).notifyLogged(MISSED_ID, notification, "missed") }
        return "$title. $text"
    }

    /**
     * O que acontece agora num roteiro com integração: "Agora: Linha Sul, em Couto
     * Fernandes · Integração em Parangaba às 08:01 · Linha Nordeste às 08:10", ou,
     * esperando o trem depois de uma integração, "Indo para a Linha Nordeste ·
     * VLT às 08:10, sentido Iate · em 8 min".
     */
    fun journeyLine(context: Context, trip: ActiveTrip, journey: TripJourney): String? {
        val plan = trip.plan
        val progress = trip.progress
        if (trip.arrived && plan.transfer == null) return null
        if (progress.waiting(plan, nowOfDay())) {
            if (journey.current == 0) return null
            val wait = (plan.origin.scheduled + progress.delayMinutes - nowOfDay()).roundToInt().coerceAtLeast(0)
            return context.getString(
                R.string.trip_journey_walking, lineWithArticle(plan.routeName),
                vehicleName(plan.routeName).replaceFirstChar { it.uppercase() },
                formatTime(plan.origin.scheduled), plan.headsign, wait,
            )
        }
        val now = context.getString(R.string.trip_journey_now, plan.routeName, plan.stops[progress.index].name)
        return listOfNotNull(now, journeyThen(context, plan)).joinToString(" · ")
    }

    /** A integração que vem depois deste trecho, ou `null` no último. */
    private fun journeyThen(context: Context, plan: TripPlan): String? = plan.transfer?.let {
        context.getString(R.string.trip_journey_then, plan.destination.name, formatTime(plan.destination.scheduled),
            it.nextRoute, formatTime(it.nextDeparture))
    }

    /** Minutos desde a meia-noite, no fuso de Fortaleza. */
    private fun nowOfDay(): Double {
        val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("America/Fortaleza"))
        return c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE) + c.get(java.util.Calendar.SECOND) / 60.0
    }

    /**
     * Com o trajeto recolhido, o que muda na viagem em uma frase, ou `null` se vai tudo como
     * previsto: esperando o metrô, localização desligada, a integração, o atraso.
     */
    fun quietState(context: Context, trip: ActiveTrip): String? {
        val plan = trip.plan
        val vehicle = vehicleName(plan.routeName)
        val delay = trip.progress.delayMinutes.roundToInt()
        return when {
            trip.locationOff -> context.getString(R.string.trip_quiet_location_off)
            trip.progress.waiting(plan, nowOfDay()) -> context.getString(
                R.string.trip_quiet_wait, vehicle.replaceFirstChar { it.uppercase() },
                formatTime((plan.origin.scheduled + trip.progress.delayMinutes).roundToInt()), plan.origin.name, plan.headsign,
            )
            plan.transfer != null -> context.getString(
                R.string.trip_quiet_transfer, plan.destination.name, formatTime(trip.progress.arrivalMinutes.roundToInt()),
            )
            delay >= QUIET_DELAY_MINUTES -> context.getString(R.string.trip_quiet_late, vehicle, delay)
            delay <= -QUIET_DELAY_MINUTES -> context.getString(R.string.trip_quiet_early, vehicle, -delay)
            else -> null
        }
    }

    /** Menos que isto de atraso ou adiantamento se confunde com o erro da medida. */
    private const val QUIET_DELAY_MINUTES = 2

    /** Recolhido: só o destino, a chegada e a promessa do aviso, com "Ver o trajeto". */
    private fun quiet(context: Context, trip: ActiveTrip): Notification {
        val plan = trip.plan
        val name = plan.journey?.finalName ?: plan.destination.name
        val arrival = formatTime(
            if (plan.transfer != null) plan.journey?.arrival ?: plan.destination.scheduled else trip.progress.arrivalMinutes.roundToInt(),
        )
        val last = trip.alerted && plan.transfer == null
        val title = context.getString(if (last) R.string.alarm_arriving_title else R.string.trip_quiet_title, name, arrival)
        val text = when {
            trip.arrived && plan.transfer == null -> context.getString(R.string.trip_arrived, name)
            last -> context.getString(R.string.alarm_arriving_text, arrival)
            else -> listOfNotNull(quietState(context, trip), context.getString(R.string.trip_quiet_promise)).joinToString(" ")
        }
        return ongoingNotification(context, trip, simulated(context, plan, title), text)
    }

    /** A notificação fixa enquanto a viagem dura, sem som. */
    fun ongoing(context: Context, trip: ActiveTrip): Notification {
        if (!TripTracker.isExpanded(context)) return quiet(context, trip)
        val plan = trip.plan
        val progress = trip.progress
        val left = progress.stationsLeft(plan)
        val journey = plan.journey
        val route = when {
            journey != null -> context.getString(
                R.string.trip_journey_title, journey.originName, journey.finalName,
                formatTime((if (plan.transfer == null) progress.arrivalMinutes.roundToInt() else journey.arrival)),
            )
            plan.transfer != null -> context.getString(R.string.trip_notification_title_transfer, plan.transfer.finalDestination, plan.destination.name)
            else -> context.getString(R.string.trip_notification_title, plan.destination.name, formatTime(progress.arrivalMinutes.roundToInt()))
        }
        // No trem: a estação atual no título, porque o relógio mostra o título
        // primeiro e corta o resto; o destino e a chegada vêm no texto.
        val here = plan.stops.getOrNull(progress.index)?.takeIf { !trip.arrived }
        if (here != null) {
            // A próxima parada primeiro: o relógio corta o fim do texto.
            val next = progress.nextStop(plan)?.let { context.getString(R.string.trip_next_prefix, it.name) }
            val text = if (journey != null) {
                listOfNotNull(next, route, journeyThen(context, plan)).joinToString(" · ")
            } else {
                val line = context.getString(
                    R.string.trip_progress_line_to,
                    plan.destination.name,
                    context.resources.getQuantityString(R.plurals.trip_stations_left, left, left),
                    formatTime(progress.arrivalMinutes.roundToInt()),
                ) + (io.github.giova.metroceara.ui.fixLabel(progress.fix, DevLog.showSource.value)?.let { " (${context.getString(it)})" } ?: "") + (progress.gpsSilentMinutes?.let {
                    " · " + context.getString(R.string.trip_gps_lost_short, it.toInt().coerceAtLeast(1))
                } ?: "")
                listOfNotNull(next, line).joinToString(" · ")
            }
            return ongoingNotification(context, trip, simulated(context, plan, context.getString(R.string.trip_now_title, here.name)), text)
        }
        // Antes de embarcar, ou já chegou: o destino no título.
        val text = journey?.let { journeyLine(context, trip, it) } ?: if (trip.arrived) {
            context.getString(R.string.trip_arrived, plan.destination.name)
        } else {
            context.getString(
                R.string.trip_waiting, plan.origin.name, formatTime((plan.origin.scheduled + progress.delayMinutes).roundToInt()),
                vehicleName(plan.routeName),
            )
        }
        return ongoingNotification(context, trip, simulated(context, plan, route), text)
    }

    private fun ongoingNotification(context: Context, trip: ActiveTrip, title: String, text: String?): Notification {
        val journey = trip.plan.journey
        return NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(context))
            .apply {
                if (!TripTracker.isExpanded(context)) addAction(0, context.getString(R.string.trip_see_route), openRoute(context))
            }
            .addAction(0, context.getString(R.string.trip_stop_short), stopIntent(context))
            .apply {
                journey?.let { j ->
                    val total = (j.arrival - j.legs.first().departure).coerceAtLeast(1)
                    val done = (nowOfDay() - j.legs.first().departure).roundToInt().coerceIn(0, total)
                    setProgress(total, done, false)
                }
            }
            .build()
    }

    /**
     * O aviso de que está na hora de descer: "Benfica: prepare-se para descer" / "Faltam 2
     * estações · chega ~07:41.". A estação vem primeiro e "simulação" e "pela tabela" vão
     * para o fim, porque o relógio mostra só o começo. [again]: já deve estar chegando.
     */
    fun alert(context: Context, trip: ActiveTrip, again: Boolean) = alert(
        context, trip.plan, again, formatTime(trip.progress.arrivalMinutes.roundToInt()),
        left = trip.progress.stationsLeft(trip.plan), presumed = trip.progress.presumed,
    )

    /** O mesmo aviso pelo relógio do sistema, com a viagem guardada: o Android fechou o app no caminho. */
    fun alertSaved(context: Context, saved: SavedTrip, again: Boolean) = alert(
        context, saved.plan, again, clock(saved.arrivalAt),
        left = saved.plan.stops.lastIndex - saved.plan.alertIndex, presumed = true,
    )

    private fun alert(context: Context, plan: TripPlan, again: Boolean, arrival: String, left: Int, presumed: Boolean) {
        val transfer = plan.transfer
        val text = when {
            again -> context.getString(R.string.alarm_fire_again, plan.destination.name)
            transfer != null -> context.getString(
                R.string.trip_transfer_alert_notification_text, arrival, transfer.nextRoute, formatTime(transfer.nextDeparture),
                transfer.nextHeadsign, plan.journey?.finalName ?: transfer.finalDestination,
            )
            else -> listOfNotNull(
                context.resources.getQuantityString(R.plurals.trip_left, left, left) + " · " + context.getString(R.string.alarm_arrives, arrival) +
                    (if (presumed) " " + context.getString(R.string.trip_presumed_suffix) else "") + ".",
                context.getString(R.string.trip_belongings).takeIf { SettingsStore.get(context).remindBelongings },
            ).joinToString(" ")
        }
        val title = simulated(context, plan, context.getString(
            if (transfer != null) R.string.trip_transfer_alert_notification_title else R.string.trip_alert_notification_title,
            plan.destination.name,
        ))
        val notification = alertBuilder(context)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .addAction(0, context.getString(R.string.alarm_not_yet), TripAlarmReceiver.pending(context, TripAlarmReceiver.ACTION_SNOOZE))
            .addAction(0, context.getString(R.string.alarm_ok), TripAlarmReceiver.pending(context, TripAlarmReceiver.ACTION_OK))
            .setDeleteIntent(TripAlarmReceiver.pending(context, TripAlarmReceiver.ACTION_OK))
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java).notifyLogged(ALERT_ID, notification, "alert")
        }
    }

    fun cancelAlert(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(ALERT_ID)
    }

    /** O som de notificação do celular: curto, toca uma vez e respeita o modo vibrar. */
    private fun softUri(): Uri? = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    private fun alarmUri(): Uri? = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: softUri()

    /** Opção de desenvolvedor: já há viagens pelo túnel suficientes com o movimento gravado. */
    fun motionGoal(context: Context) {
        val text = context.getString(R.string.dev_motion_goal_text, DevLog.MOTION_GOAL)
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERT_VIBRATE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.dev_motion_goal_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java).notifyLogged(MOTION_GOAL_ID, notification, "motion_goal")
        }
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** "Ver o trajeto": abre o app já com o trilho, e fica lembrado para a próxima viagem. */
    private fun openRoute(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        2,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_TRIP_ROUTE, true),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun stopIntent(context: Context): PendingIntent = PendingIntent.getService(
        context,
        1,
        Intent(context, TripService::class.java).setAction(TripService.ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** HH:MM de um instante, em Fortaleza. */
internal fun clock(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("America/Fortaleza") }.format(Date(millis))
