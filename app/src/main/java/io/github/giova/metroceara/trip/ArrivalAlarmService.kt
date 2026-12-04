package io.github.giova.metroceara.trip

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.giova.metroceara.MainActivity
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.ArrivalAlarm
import io.github.giova.metroceara.data.ArrivalAlarmMath
import io.github.giova.metroceara.data.ArrivalAlarmStore
import io.github.giova.metroceara.data.DepartureDetector
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.LeaveScheduler
import io.github.giova.metroceara.data.LocationSource
import io.github.giova.metroceara.data.SettingsStore
import io.github.giova.metroceara.data.StationWifi
import io.github.giova.metroceara.data.clampFire
import io.github.giova.metroceara.data.millisAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Modo alarme: mede a partida do metrô com os sensores (GPS, acelerômetro e o
 * Wi-Fi do Metrofor) e desliga tudo assim que percebe. Com a
 * partida, marca o aviso no relógio do sistema ([ArrivalAlarmReceiver]) e o
 * serviço termina: o resto da viagem não gasta nada. Sem perceber a partida até
 * [ArrivalAlarm.measureUntil], o aviso fica pela tabela.
 */
class ArrivalAlarmService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var detector: DepartureDetector? = null
    private var sensorManager: SensorManager? = null
    private var motion: MotionWindow? = null
    private var radio: RadioRecorder? = null
    private var done = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Chamado com startForegroundService: o Android exige o primeiro plano já, mesmo para sair.
        ArrivalAlarmNotifications.createChannels(this)
        val alarm = ArrivalAlarmStore.get(this)?.takeIf { it.measuring }
        val started = runCatching {
            ServiceCompat.startForeground(
                this, ArrivalAlarmNotifications.STATUS_ID,
                alarm?.let { ArrivalAlarmNotifications.measuring(this, it) } ?: ArrivalAlarmNotifications.idle(this),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0,
            )
        }
        when {
            alarm == null -> {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                finish()
            }
            // Sem permissão o Android recusa: o aviso fica pela tabela.
            started.isFailure -> settle(alarm, null)
            else -> startSensors(alarm)
        }
        return START_NOT_STICKY
    }

    private fun startSensors(alarm: ArrivalAlarm) {
        if (detector != null) return
        val found = DepartureDetector(alarm.stops)
        detector = found
        val settings = SettingsStore.get(this)
        DevLog.log(
            "alarm_measure", "from" to alarm.stops.first().name, "to" to alarm.target.name,
            "line" to alarm.routeName, "alert_at" to alarm.stops[alarm.alertIndex].name,
            "use_wifi" to settings.useStationWifi, "use_motion" to settings.useMotion,
        )
        // GPS (e rede), uma posição por segundo.
        val source = LocationSource(this)
        scope.launch {
            source.updates(1_000L, 0f).collect { loc ->
                val anchor = found.gps(loc.latitude, loc.longitude, loc.accuracy, if (loc.hasSpeed()) loc.speed else null, System.currentTimeMillis())
                anchor?.let { settle(alarm, it) }
            }
        }
        // Acelerômetro: o celular balançando como metrô andando (Configurações › Sensores).
        val sm = getSystemService(SensorManager::class.java)
        sensorManager = sm
        sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.takeIf { settings.useMotion }?.let { sensor ->
            val window = MotionWindow { moving ->
                scope.launch { found.motion(moving, System.currentTimeMillis())?.let { settle(alarm, it) } }
            }
            motion = window
            sm.registerListener(window, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        // Wi-Fi do Metrofor: a rede da estação de partida some quando o metrô sai.
        StationWifi.load(this)?.takeIf { settings.useStationWifi }?.let { table ->
            radio = RadioRecorder(this, record = false, stations = table) { station ->
                scope.launch { found.wifi(station, System.currentTimeMillis())?.let { settle(alarm, it) } }
            }.also { it.start() }
            scope.launch {
                // Sem rede reconhecida, o tempo passa: a da estação pode ter sumido.
                while (isActive) {
                    delay(10_000L)
                    found.wifi(null, System.currentTimeMillis())?.let { settle(alarm, it) }
                }
            }
        }
        // Não percebeu a partida a tempo: vale a tabela.
        scope.launch {
            delay((alarm.measureUntil - System.currentTimeMillis()).coerceAtLeast(0L))
            settle(alarm, null)
        }
    }

    /** A partida medida ([anchor]) ou, sem ela, a tabela: marca o aviso e desliga os sensores. */
    private fun settle(alarm: ArrivalAlarm, anchor: DepartureDetector.Anchor?) {
        if (done) return
        done = true
        val now = System.currentTimeMillis()
        val scheduled = anchor?.scheduled ?: alarm.stops.first().scheduled.toDouble()
        val at = anchor?.at ?: millisAt(alarm.date, alarm.stops.first().scheduled)
        val arrival = ArrivalAlarmMath.timeAt(at, scheduled, alarm.target.scheduled.toDouble())
        val fire = clampFire(
            ArrivalAlarmMath.timeAt(at, scheduled, alarm.stops[alarm.alertIndex].scheduled.toDouble()), now, arrival,
        )
        val settled = alarm.copy(anchorScheduled = scheduled, anchorAt = at, method = anchor?.method ?: "tabela", fireAt = fire)
        ArrivalAlarmStore.put(this, settled)
        ArrivalAlarmScheduler.schedule(this, fire)
        DevLog.log(
            "alarm_departed", "method" to settled.method, "delay_min" to settled.delayMinutes()?.let { (it * 10).roundToInt() / 10.0 },
            "fire" to clock(fire), "arrival" to clock(arrival), "after_s" to (now - alarm.pressedAt) / 1000,
        )
        NotificationManagerCompat.from(this).let { nm ->
            if (nm.areNotificationsEnabled()) runCatching { nm.notify(ArrivalAlarmNotifications.STATUS_ID, ArrivalAlarmNotifications.set(this, settled)) }
        }
        finish()
    }

    private fun finish() {
        motion?.let { sensorManager?.unregisterListener(it) }
        motion = null
        radio?.stop()
        radio = null
        scope.cancel()
        // Sai do primeiro plano sem apagar a notificação de "aviso marcado".
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onDestroy() {
        motion?.let { sensorManager?.unregisterListener(it) }
        radio?.stop()
        scope.cancel()
        super.onDestroy()
    }

    /**
     * Janelas de 2 s do acelerômetro: balançando (desvio da força acima de
     * [MOVING_SD]) = andando. Campo 25/11 e 02/12: parado 0,03–0,15, metrô andando
     * 0,4–0,9 com o celular quieto.
     */
    private class MotionWindow(private val onWindow: (Boolean) -> Unit) : SensorEventListener {
        private var start = 0L
        private var n = 0
        private var sum = 0.0
        private var sumSq = 0.0

        override fun onSensorChanged(event: SensorEvent) {
            val (x, y, z) = Triple(event.values[0], event.values[1], event.values[2])
            val mag = sqrt((x * x + y * y + z * z).toDouble())
            val now = System.currentTimeMillis()
            if (start == 0L) start = now
            n++
            sum += mag
            sumSq += mag * mag
            if (now - start >= 2_000L && n > 5) {
                val mean = sum / n
                val sd = sqrt(abs(sumSq / n - mean * mean))
                onWindow(sd >= MOVING_SD)
                start = now
                n = 0
                sum = 0.0
                sumSq = 0.0
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    companion object {
        private const val MOVING_SD = 0.3

        /** Começa a medir a partida do [alarm] (já guardado). */
        fun start(context: Context, alarm: ArrivalAlarm) {
            ArrivalAlarmStore.put(context, alarm)
            ContextCompat.startForegroundService(context, Intent(context, ArrivalAlarmService::class.java))
        }

        /** Para de medir (se estiver medindo): onDestroy desliga os sensores. */
        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ArrivalAlarmService::class.java)) }
        }
    }
}

/** O aviso no relógio do sistema, e o que a pessoa responde a ele. */
class ArrivalAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val alarm = ArrivalAlarmStore.get(app)
        when (intent.action) {
            ACTION_FIRE -> alarm?.let { fire(app, it) }
            ACTION_SNOOZE -> alarm?.let { snooze(app, it) }
            ACTION_DONE, ACTION_CANCEL -> {
                alarm?.let { DevLog.log(if (intent.action == ACTION_DONE) "alarm_done" else "alarm_cancel", "snoozes" to it.snoozes) }
                cancel(app)
            }
            // Celular reiniciado ou app atualizado: o aviso volta a ser marcado.
            else -> alarm?.fireAt?.let { if (it > System.currentTimeMillis()) ArrivalAlarmScheduler.schedule(app, it) }
        }
    }

    private fun fire(context: Context, alarm: ArrivalAlarm) {
        ArrivalAlarmNotifications.createChannels(context)
        DevLog.log("alarm_fire", "at" to alarm.stops[alarm.alertIndex].name, "snoozes" to alarm.snoozes)
        val nm = NotificationManagerCompat.from(context)
        nm.cancel(ArrivalAlarmNotifications.STATUS_ID)
        if (nm.areNotificationsEnabled()) runCatching { nm.notify(ArrivalAlarmNotifications.ALERT_ID, ArrivalAlarmNotifications.alert(context, alarm)) }
    }

    private fun snooze(context: Context, alarm: ArrivalAlarm) {
        NotificationManagerCompat.from(context).cancel(ArrivalAlarmNotifications.ALERT_ID)
        val settings = SettingsStore.get(context)
        val now = System.currentTimeMillis()
        // Passou muito da chegada prevista: a pessoa já desceu (ou o metrô parou de vez).
        val arrival = alarm.expectedArrival() ?: now
        if (now > arrival + settings.tripGiveUpMinutes * 60_000L) {
            cancel(context)
            return
        }
        val next = now + settings.alarmSnoozeMinutes * 60_000L
        ArrivalAlarmStore.put(context, alarm.copy(fireAt = next, snoozes = alarm.snoozes + 1))
        ArrivalAlarmScheduler.schedule(context, next)
        DevLog.log("alarm_snooze", "n" to alarm.snoozes + 1)
    }

    companion object {
        const val ACTION_FIRE = "io.github.giova.metroceara.ALARM_FIRE"
        const val ACTION_SNOOZE = "io.github.giova.metroceara.ALARM_SNOOZE"
        const val ACTION_DONE = "io.github.giova.metroceara.ALARM_DONE"
        const val ACTION_CANCEL = "io.github.giova.metroceara.ALARM_CANCEL"

        /** Desmarca tudo: sensores, relógio, notificações e o alarme guardado. */
        fun cancel(context: Context) {
            ArrivalAlarmService.stop(context)
            ArrivalAlarmScheduler.unschedule(context)
            NotificationManagerCompat.from(context).apply {
                cancel(ArrivalAlarmNotifications.STATUS_ID)
                cancel(ArrivalAlarmNotifications.ALERT_ID)
            }
            ArrivalAlarmStore.clear(context)
        }

        fun pending(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context, action.hashCode(),
            Intent(context, ArrivalAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

object ArrivalAlarmScheduler {
    fun schedule(context: Context, at: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = ArrivalAlarmReceiver.pending(context, ArrivalAlarmReceiver.ACTION_FIRE)
        val time = maxOf(at, System.currentTimeMillis() + 1_000L)
        if (LeaveScheduler.canExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        }
    }

    fun unschedule(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(ArrivalAlarmReceiver.pending(context, ArrivalAlarmReceiver.ACTION_FIRE))
    }
}

object ArrivalAlarmNotifications {
    const val STATUS_ID = 3101
    const val ALERT_ID = 3102
    private const val CHANNEL_STATUS = "arrival_alarm_status"
    private const val CHANNEL_ALERT = "arrival_alarm"
    private val VIBRATION = longArrayOf(0, 600, 300, 600, 300, 900)

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, context.getString(R.string.alarm_status_channel), NotificationManager.IMPORTANCE_LOW),
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, context.getString(R.string.alarm_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                setSound(uri, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                enableVibration(true)
                vibrationPattern = VIBRATION
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
    }

    fun measuring(context: Context, alarm: ArrivalAlarm) = NotificationCompat.Builder(context, CHANNEL_STATUS)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(context.getString(R.string.alarm_measuring_title, alarm.target.name))
        .setContentText(context.getString(R.string.alarm_measuring_text))
        .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.alarm_measuring_text)))
        .setOngoing(true)
        .setContentIntent(openApp(context))
        .addAction(0, context.getString(R.string.alarm_cancel), ArrivalAlarmReceiver.pending(context, ArrivalAlarmReceiver.ACTION_CANCEL))
        .build()

    /** Só para cumprir o primeiro plano quando não há o que medir (sai em seguida). */
    fun idle(context: Context) = NotificationCompat.Builder(context, CHANNEL_STATUS)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(context.getString(R.string.alarm_status_channel))
        .build()

    fun set(context: Context, alarm: ArrivalAlarm): android.app.Notification {
        val fire = alarm.fireAt ?: System.currentTimeMillis()
        val arrival = alarm.expectedArrival()?.let(::clock).orEmpty()
        val text = if (alarm.method == "tabela") {
            context.getString(R.string.alarm_set_text_table, alarm.target.name, arrival)
        } else {
            context.getString(R.string.alarm_set_text, alarm.target.name, delayText(context, alarm.delayMinutes()), arrival)
        }
        return NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.alarm_set_title, clock(fire)))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context))
            .addAction(0, context.getString(R.string.alarm_cancel), ArrivalAlarmReceiver.pending(context, ArrivalAlarmReceiver.ACTION_CANCEL))
            .build()
    }

    fun alert(context: Context, alarm: ArrivalAlarm): android.app.Notification {
        val name = alarm.target.name
        val title = context.getString(if (alarm.transfer) R.string.alarm_fire_title_transfer else R.string.alarm_fire_title, name)
        val arrival = alarm.expectedArrival()?.let(::clock).orEmpty()
        val left = alarm.stops.lastIndex - alarm.alertIndex
        val first = if (alarm.snoozes == 0) {
            context.resources.getQuantityString(R.plurals.trip_left, left, left) + " · " + context.getString(R.string.alarm_arrives, arrival)
        } else {
            context.getString(R.string.alarm_fire_again, name)
        }
        val text = first + if (SettingsStore.get(context).remindBelongings) " " + context.getString(R.string.alarm_belongings) else ""
        return NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setVibrate(VIBRATION)
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.alarm_not_yet), ArrivalAlarmReceiver.pending(context, ArrivalAlarmReceiver.ACTION_SNOOZE))
            .addAction(0, context.getString(R.string.alarm_ok), ArrivalAlarmReceiver.pending(context, ArrivalAlarmReceiver.ACTION_DONE))
            .setDeleteIntent(ArrivalAlarmReceiver.pending(context, ArrivalAlarmReceiver.ACTION_DONE))
            .build()
    }

    private fun delayText(context: Context, minutes: Double?): String {
        val m = minutes?.roundToInt() ?: 0
        return when {
            m > 0 -> context.resources.getQuantityString(R.plurals.alarm_late, m, m)
            m < 0 -> context.resources.getQuantityString(R.plurals.alarm_early, -m, -m)
            else -> context.getString(R.string.alarm_on_time)
        }
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 3100, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** HH:MM de um instante, em Fortaleza. */
internal fun clock(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("America/Fortaleza") }.format(Date(millis))
