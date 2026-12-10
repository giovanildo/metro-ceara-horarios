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
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.giova.metroceara.MainActivity
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.AppSettings
import io.github.giova.metroceara.data.ArrivalAlarm
import io.github.giova.metroceara.data.ArrivalAlarmMath
import io.github.giova.metroceara.data.ArrivalAlarmStore
import io.github.giova.metroceara.data.DepartureDetector
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.DeviceStateLog
import io.github.giova.metroceara.data.LeaveScheduler
import io.github.giova.metroceara.data.LocationSource
import io.github.giova.metroceara.data.PositionCheck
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
 *
 * Com [ACTION_CHECK] (relógio do sistema uns minutos antes do aviso, ou "Conferir
 * agora"), o serviço confere onde o metrô está e acerta o aviso ([endCheck]):
 * primeiro o Wi-Fi do Metrofor (as redes que o Android já buscou, de graça, e depois
 * as buscas), e o GPS só se nenhuma estação aparecer em [WIFI_FIRST_MS].
 */
class ArrivalAlarmService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var detector: DepartureDetector? = null
    private var checker: PositionCheck? = null
    private var sensorManager: SensorManager? = null
    private var motion: MotionWindow? = null
    private var radio: RadioRecorder? = null
    private var done = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Chamado com startForegroundService: o Android exige o primeiro plano já, mesmo para sair.
        ArrivalAlarmNotifications.createChannels(this)
        val check = intent?.action == ACTION_CHECK
        val trigger = intent?.getStringExtra(EXTRA_TRIGGER) ?: "auto"
        val now = System.currentTimeMillis()
        val stored = ArrivalAlarmStore.get(this)
        // Já medindo ou conferindo: o pedido novo não muda nada (mas o Android exige o primeiro plano de novo).
        if (detector != null || checker != null) {
            runCatching {
                ServiceCompat.startForeground(
                    this, ArrivalAlarmNotifications.STATUS_ID,
                    when {
                        stored == null -> ArrivalAlarmNotifications.idle(this)
                        checker != null -> ArrivalAlarmNotifications.checking(this, stored)
                        else -> ArrivalAlarmNotifications.measuring(this, stored)
                    },
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0,
                )
            }
            return START_NOT_STICKY
        }
        val alarm = stored?.takeIf { if (check) it.canCheck(now) else it.measuring }
        val started = runCatching {
            ServiceCompat.startForeground(
                this, ArrivalAlarmNotifications.STATUS_ID,
                when {
                    alarm == null -> ArrivalAlarmNotifications.idle(this)
                    check -> ArrivalAlarmNotifications.checking(this, alarm)
                    else -> ArrivalAlarmNotifications.measuring(this, alarm)
                },
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0,
            )
        }
        when {
            alarm == null -> {
                if (check) DevLog.log("alarm_check", "trigger" to trigger, "skipped" to (stored?.let { "fired_or_snoozed" } ?: "no_alarm"))
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                finish()
            }
            // Conferência recusada (com o app fechado o Android pode negar a localização): o aviso fica.
            check && started.isFailure -> {
                DevLog.log("alarm_check", "trigger" to trigger, "blocked" to started.exceptionOrNull()?.javaClass?.simpleName)
                done = true
                notifySet(alarm)
                finish()
            }
            check -> startCheck(alarm, trigger)
            // Sem permissão o Android recusa: o aviso fica pela tabela.
            started.isFailure -> settle(alarm, null)
            else -> startSensors(alarm)
        }
        return START_NOT_STICKY
    }

    /**
     * Vê onde o metrô está: primeiro pelo Wi-Fi das estações; o GPS só liga se
     * nenhuma rede de estação do caminho aparecer em [WIFI_FIRST_MS] (ou logo, se o
     * caminho não tem Wi-Fi ou ele está desligado).
     */
    private fun startCheck(alarm: ArrivalAlarm, trigger: String) {
        val found = PositionCheck(alarm.stops)
        checker = found
        val settings = SettingsStore.get(this)
        val startedAt = System.currentTimeMillis()
        val until = startedAt + settings.alarmCheckWindowMinutes * 60_000L
        ArrivalAlarmStore.put(this, alarm.copy(checkAt = null, checkUntil = until))
        DevLog.log(
            "alarm_check_start", "trigger" to trigger, "to" to alarm.target.name,
            "fire" to alarm.fireAt?.let(::clock), "use_wifi" to settings.useStationWifi,
        )
        val table = StationWifi.load(this)?.takeIf { settings.useStationWifi }
        if (table != null) {
            // De graça: as redes que o Android já buscou há pouco.
            val cached = WifiHere(this).stations(table, CACHED_WIFI_SECONDS)
                .mapNotNull { found.wifi(it, startedAt) }
                .maxByOrNull { it.scheduled }
            if (cached != null) {
                endCheck(cached, trigger, startedAt)
                return
            }
            radio = RadioRecorder(this, record = false, stations = table) { station ->
                scope.launch { found.wifi(station, System.currentTimeMillis())?.let { endCheck(it, trigger, startedAt) } }
            }.also { it.start() }
        }
        val wifiFirst = table != null && ArrivalAlarmMath.wifiFirst(alarm.stops, table.stations)
        val source = LocationSource(this)
        scope.launch {
            if (wifiFirst) {
                delay(WIFI_FIRST_MS)
                if (done) return@launch
                DevLog.log("alarm_check_gps", "after_s" to WIFI_FIRST_MS / 1000)
            }
            source.updates(1_000L, 0f).collect { loc ->
                // Uma posição guardada de antes não diz onde o metrô está agora.
                val ageMs = (SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000L
                if (ageMs > FRESH_FIX_MS) return@collect
                found.gps(loc.latitude, loc.longitude, loc.accuracy, System.currentTimeMillis() - ageMs)
                    ?.let { endCheck(it, trigger, startedAt) }
            }
        }
        scope.launch {
            delay((until - System.currentTimeMillis()).coerceAtLeast(0L))
            endCheck(null, trigger, startedAt)
        }
    }

    /** Fim da conferência: com o metrô achado ([anchor]), acerta o aviso; sem ele, fica como estava. */
    private fun endCheck(anchor: DepartureDetector.Anchor?, trigger: String, startedAt: Long) {
        if (done) return
        done = true
        val now = System.currentTimeMillis()
        // Relê: o aviso pode ter tocado (ou sido cancelado) durante a conferência.
        val current = ArrivalAlarmStore.get(this)
        if (current == null) {
            finish()
            return
        }
        var updated = current.copy(checkUntil = null)
        val oldFire = current.fireAt
        if (anchor != null && oldFire != null && current.canCheck(now)) {
            val arrival = ArrivalAlarmMath.timeAt(anchor.at, anchor.scheduled, current.target.scheduled.toDouble())
            val proposed = ArrivalAlarmMath.timeAt(anchor.at, anchor.scheduled, current.stops[current.alertIndex].scheduled.toDouble())
            val fire = clampFire(ArrivalAlarmMath.recheckedFire(oldFire, proposed), now, arrival)
            val before = current.delayMinutes()
            updated = updated.copy(
                anchorScheduled = anchor.scheduled, anchorAt = anchor.at, fireAt = fire,
                checkedAt = now, checkMethod = anchor.method,
            )
            ArrivalAlarmStore.put(this, updated)
            if (fire != oldFire) ArrivalAlarmScheduler.schedule(this, fire)
            DevLog.log(
                "alarm_check", "trigger" to trigger, "method" to anchor.method,
                "delay_before" to before?.let { (it * 10).roundToInt() / 10.0 },
                "delay_now" to updated.delayMinutes()?.let { (it * 10).roundToInt() / 10.0 },
                "fire_before" to clock(oldFire), "fire_proposed" to clock(proposed), "fire" to clock(fire),
                "arrival" to clock(arrival), "after_s" to (now - startedAt) / 1000,
            )
        } else {
            ArrivalAlarmStore.put(this, updated)
            DevLog.log(
                "alarm_check", "trigger" to trigger, "found" to (anchor != null),
                "can_check" to current.canCheck(now), "after_s" to (now - startedAt) / 1000,
            )
        }
        if (updated.canCheck(now)) notifySet(updated)
        finish()
    }

    private fun notifySet(alarm: ArrivalAlarm) {
        NotificationManagerCompat.from(this).let { nm ->
            if (nm.areNotificationsEnabled()) runCatching { nm.notify(ArrivalAlarmNotifications.STATUS_ID, ArrivalAlarmNotifications.set(this, alarm).also { NoticeLog.notice("alarm_set", it) }) }
        }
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
        DeviceStateLog.snapshot(this, "alarm")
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
        val checkAt = ArrivalAlarmMath.checkAt(fire, now, SettingsStore.get(this).alarmCheckMinutes)
        val settled = alarm.copy(
            anchorScheduled = scheduled, anchorAt = at, method = anchor?.method ?: "tabela", fireAt = fire, checkAt = checkAt,
        )
        ArrivalAlarmStore.put(this, settled)
        ArrivalAlarmScheduler.schedule(this, fire)
        checkAt?.let { ArrivalAlarmScheduler.scheduleCheck(this, it) }
        DevLog.log(
            "alarm_departed", "method" to settled.method, "delay_min" to settled.delayMinutes()?.let { (it * 10).roundToInt() / 10.0 },
            "fire" to clock(fire), "arrival" to clock(arrival), "check" to checkAt?.let(::clock),
            "after_s" to (now - alarm.pressedAt) / 1000,
        )
        notifySet(settled)
        finish()
    }

    private fun finish() {
        motion?.let { sensorManager?.unregisterListener(it) }
        motion = null
        radio?.stop()
        radio = null
        scope.cancel()
        // Conferência interrompida (cancelada, app fechado à força): não fica "conferindo".
        if (checker != null) ArrivalAlarmStore.get(this)?.takeIf { it.checking }?.let { ArrivalAlarmStore.put(this, it.copy(checkUntil = null)) }
        checker = null
        // Sai do primeiro plano sem apagar a notificação de "aviso marcado".
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onDestroy() {
        if (checker != null) ArrivalAlarmStore.get(this)?.takeIf { it.checking }?.let { ArrivalAlarmStore.put(this, it.copy(checkUntil = null)) }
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
        /** Posição mais velha que isto não serve para a conferência. */
        private const val FRESH_FIX_MS = 15_000L
        /**
         * Conferência: sem rede de estação até aqui, liga o GPS. O Android busca redes
         * a cada ~6 s com a tela ligada (02/12/2026) e o app pede uma busca na hora.
         */
        const val WIFI_FIRST_MS = 20_000L
        /**
         * Conferência: rede já buscada pelo Android há até isto vale de cara. Curto: a
         * rede some com a saída do metrô, e uma leitura velha o poria atrás (aviso tarde).
         */
        private const val CACHED_WIFI_SECONDS = 10L
        const val ACTION_CHECK = "io.github.giova.metroceara.ALARM_CHECK_START"
        const val EXTRA_TRIGGER = "trigger"

        /** Intent da conferência; [trigger] = "auto" (relógio), "notification" ou "app". */
        fun checkIntent(context: Context, trigger: String): Intent =
            Intent(context, ArrivalAlarmService::class.java).setAction(ACTION_CHECK).putExtra(EXTRA_TRIGGER, trigger)

        /** Confere agora, pedido de dentro do app (em primeiro plano o Android deixa). */
        fun check(context: Context, trigger: String = "app") {
            runCatching { ContextCompat.startForegroundService(context, checkIntent(context, trigger)) }
                .onFailure { DevLog.log("alarm_check", "trigger" to trigger, "blocked" to it.javaClass.simpleName) }
        }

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
            // A conferência marcada: o alarme exato deixa ligar o serviço com o app fechado.
            ACTION_CHECK -> if (alarm != null) {
                ArrivalAlarmStore.put(app, alarm.copy(checkAt = null))
                ArrivalAlarmService.check(app, "auto")
            }
            ACTION_DONE, ACTION_CANCEL -> {
                alarm?.let { DevLog.log(if (intent.action == ACTION_DONE) "alarm_done" else "alarm_cancel", "snoozes" to it.snoozes) }
                cancel(app)
            }
            // Celular reiniciado ou app atualizado: o aviso volta a ser marcado.
            else -> alarm?.let {
                val now = System.currentTimeMillis()
                it.fireAt?.let { fire -> if (fire > now) ArrivalAlarmScheduler.schedule(app, fire) }
                it.checkAt?.let { at -> if (at > now) ArrivalAlarmScheduler.scheduleCheck(app, at) }
            }
        }
    }

    private fun fire(context: Context, alarm: ArrivalAlarm) {
        ArrivalAlarmNotifications.createChannels(context)
        DevLog.log("alarm_fire", "at" to alarm.stops[alarm.alertIndex].name, "snoozes" to alarm.snoozes)
        val nm = NotificationManagerCompat.from(context)
        nm.cancel(ArrivalAlarmNotifications.STATUS_ID)
        if (nm.areNotificationsEnabled()) runCatching { nm.notify(ArrivalAlarmNotifications.ALERT_ID, ArrivalAlarmNotifications.alert(context, alarm).also { NoticeLog.notice("alarm_fire", it) }) }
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
        ArrivalAlarmScheduler.unscheduleCheck(context)
        ArrivalAlarmStore.put(context, alarm.copy(fireAt = next, snoozes = alarm.snoozes + 1, checkAt = null))
        ArrivalAlarmScheduler.schedule(context, next)
        DevLog.log("alarm_snooze", "n" to alarm.snoozes + 1)
    }

    companion object {
        const val ACTION_FIRE = "io.github.giova.metroceara.ALARM_FIRE"
        const val ACTION_SNOOZE = "io.github.giova.metroceara.ALARM_SNOOZE"
        const val ACTION_DONE = "io.github.giova.metroceara.ALARM_DONE"
        const val ACTION_CANCEL = "io.github.giova.metroceara.ALARM_CANCEL"
        const val ACTION_CHECK = "io.github.giova.metroceara.ALARM_CHECK"

        /** Desmarca tudo: sensores, relógio, notificações e o alarme guardado. */
        fun cancel(context: Context) {
            ArrivalAlarmService.stop(context)
            ArrivalAlarmScheduler.unschedule(context)
            ArrivalAlarmScheduler.unscheduleCheck(context)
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
    fun schedule(context: Context, at: Long) = set(context, at, ArrivalAlarmReceiver.ACTION_FIRE)

    /** A conferência antes do aviso. Sem horário exato o Android pode atrasar e recusar ligar os sensores. */
    fun scheduleCheck(context: Context, at: Long) = set(context, at, ArrivalAlarmReceiver.ACTION_CHECK)

    fun unscheduleCheck(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(ArrivalAlarmReceiver.pending(context, ArrivalAlarmReceiver.ACTION_CHECK))
    }

    private fun set(context: Context, at: Long, action: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = ArrivalAlarmReceiver.pending(context, action)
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
    /** Com o toque de alarme: o canal de sempre, para quem já mexeu nele no Android. */
    private const val CHANNEL_ALERT = "arrival_alarm"
    /** Som curto de notificação e vibração leve (05/12/2026, o padrão). */
    private const val CHANNEL_ALERT_SOFT = "arrival_alarm_soft"
    /** Só vibração, sem som. */
    private const val CHANNEL_ALERT_VIBRATE = "arrival_alarm_vibrate"
    private val VIBRATION = longArrayOf(0, 600, 300, 600, 300, 900)
    private val VIBRATION_SOFT = longArrayOf(0, 180, 120, 180)
    /** Sem som, a vibração é o aviso todo: três toques médios, para não passar batido. */
    private val VIBRATION_ONLY = longArrayOf(0, 400, 250, 400, 250, 400)

    private fun alarmUri() = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: notificationUri()
    private fun notificationUri() = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, context.getString(R.string.alarm_status_channel), NotificationManager.IMPORTANCE_LOW),
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, context.getString(R.string.alarm_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(alarmUri(), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                enableVibration(true)
                vibrationPattern = VIBRATION
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT_SOFT, context.getString(R.string.alarm_channel_soft), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(notificationUri(), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                enableVibration(true)
                vibrationPattern = VIBRATION_SOFT
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT_VIBRATE, context.getString(R.string.alarm_channel_vibrate), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = VIBRATION_ONLY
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

    fun checking(context: Context, alarm: ArrivalAlarm) = NotificationCompat.Builder(context, CHANNEL_STATUS)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(context.getString(R.string.alarm_checking_title, alarm.target.name))
        .setContentText(context.getString(R.string.alarm_checking_text))
        .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.alarm_checking_text)))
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
        val checked = alarm.checkedAt
        val text = if (checked != null) {
            context.getString(R.string.alarm_set_text_checked, alarm.target.name, clock(checked), delayText(context, alarm.delayMinutes()), arrival)
        } else if (alarm.method == "tabela") {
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
            .addAction(0, context.getString(R.string.alarm_check_now), checkNow(context))
            .addAction(0, context.getString(R.string.alarm_cancel), ArrivalAlarmReceiver.pending(context, ArrivalAlarmReceiver.ACTION_CANCEL))
            .build()
    }

    /**
     * "Conferir agora" vai direto ao serviço: o toque na notificação é o que o
     * Android aceita para ligar a localização com o app fechado.
     */
    private fun checkNow(context: Context): PendingIntent {
        val intent = ArrivalAlarmService.checkIntent(context, "notification")
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) PendingIntent.getForegroundService(context, 3103, intent, flags)
        else PendingIntent.getService(context, 3103, intent, flags)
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
        // O canal decide o som no Android 8+; antes disso, vale o que vai na própria notificação.
        val (channel, vibration) = when (SettingsStore.get(context).alarmSound) {
            AppSettings.ALARM_SOUND_ALARM -> CHANNEL_ALERT to VIBRATION
            AppSettings.ALARM_SOUND_VIBRATE -> CHANNEL_ALERT_VIBRATE to VIBRATION_ONLY
            else -> CHANNEL_ALERT_SOFT to VIBRATION_SOFT
        }
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setVibrate(vibration)
            .apply {
                when (channel) {
                    CHANNEL_ALERT -> setSound(alarmUri(), android.media.AudioManager.STREAM_ALARM)
                    CHANNEL_ALERT_SOFT -> setSound(notificationUri(), android.media.AudioManager.STREAM_NOTIFICATION)
                }
            }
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
