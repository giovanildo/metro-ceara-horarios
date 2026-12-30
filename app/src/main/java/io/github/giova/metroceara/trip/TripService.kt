package io.github.giova.metroceara.trip

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.LocationSource
import kotlin.math.roundToInt
import io.github.giova.metroceara.data.formatTime
import io.github.giova.metroceara.data.distanceMeters
import io.github.giova.metroceara.data.satellites
import io.github.giova.metroceara.data.TripFix
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.PassageCollector
import io.github.giova.metroceara.data.DeviceStateLog
import io.github.giova.metroceara.data.TripLog
import io.github.giova.metroceara.data.SavedTrip
import io.github.giova.metroceara.data.SettingsStore
import io.github.giova.metroceara.data.TripAlert
import io.github.giova.metroceara.data.TripBackup
import io.github.giova.metroceara.data.TripEstimator
import io.github.giova.metroceara.data.TripPlan
import io.github.giova.metroceara.data.JourneyPlanner
import io.github.giova.metroceara.data.RoutePoint
import io.github.giova.metroceara.data.Regras
import io.github.giova.metroceara.data.ScheduleRepository
import io.github.giova.metroceara.data.StationWifi
import io.github.giova.metroceara.data.WifiLearning
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

/**
 * "Me avise a hora de descer": serviço em primeiro plano que segue o GPS e o Wi-Fi das
 * estações com a tela desligada, cai para a grade de horários quando o sinal some, e
 * avisa antes da estação de descer.
 *
 * Um modo só desde a 1.169 (30/12/2026); antes havia o modo viagem (este serviço) e o
 * modo alarme, com um serviço à parte. A viagem é a mesma, muda o que aparece
 * ([TripTracker.expanded], [TripTracker.voice]):
 * - em silêncio, o único som é o aviso, um em cada descida (integração e destino);
 * - com a voz, fala cada estação, a volta no terminal, o metrô perdido e a chegada.
 *
 * O aviso também fica marcado no relógio do sistema ([TripAlarmReceiver]): se o Android
 * fechar o app no caminho, ele toca na última hora prevista. Depois do aviso o serviço
 * segue até ver o metrô na estação de descer, e termina sozinho.
 */
class TripService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var voice: TripVoice? = null
    /** Se a viagem teve problema, para o convite de mandar o registro ([endTrip]). */
    private var review: TripReview? = null
    /** O que o relógio do sistema e as respostas ao aviso fazem na viagem em andamento. */
    private var onClock: (() -> Unit)? = null
    private var onSnooze: (() -> Unit)? = null
    /** Movimento do celular para estudo (só opção de desenvolvedor). */
    private var motion: MotionRecorder? = null
    /** Torres de celular e Wi-Fi para estudo (só opção de desenvolvedor); também reconhece a estação. */
    private var radio: RadioRecorder? = null
    /** Estações reconhecidas pelo Wi-Fi do Metrofor, para o estimador. */
    private val wifiStations = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** A estação onde o GPS de satélite pôs a pessoa por último, e quando (relógio desde o boot). */
    @Volatile private var sureStation: Pair<String, Long>? = null

    /**
     * Redes METROFOR de uma busca nova: com a pessoa colada numa estação pelo GPS há
     * pouco, as fortes que a tabela não tem são anotadas como dela ([WifiLearning]).
     */
    private fun learnWifi(known: StationWifi, networks: List<Pair<String, Int>>) {
        val (station, at) = sureStation ?: return
        if (android.os.SystemClock.elapsedRealtime() - at > WifiLearning.SURE_FIX_MAX_AGE_MILLIS) return
        val unknown = networks.filter { (hash, level) -> level >= WifiLearning.MIN_LEVEL_DBM && !known.knows(hash) }
            .map { it.first }
        if (unknown.isNotEmpty()) runCatching { WifiLearning.observe(this, station, unknown, sure = true) }
    }
    /** A localização do celular foi ligada ou desligada (o [update] confere na hora). */
    private val locationChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var locationReceiver: BroadcastReceiver? = null

    /** Localização do celular ligada: sem ela não há GPS nem Wi-Fi para o app. */
    private fun locationEnabled(): Boolean = runCatching {
        LocationManagerCompat.isLocationEnabled(getSystemService(LocationManager::class.java))
    }.getOrDefault(true)

    private fun watchLocation() {
        if (locationReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                locationChanges.tryEmit(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
            addAction(LocationManager.MODE_CHANGED_ACTION)
        }
        runCatching {
            ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            locationReceiver = receiver
        }
    }

    private fun unwatchLocation() {
        locationReceiver?.let { runCatching { unregisterReceiver(it) } }
        locationReceiver = null
    }

    /** A viagem com movimento gravado entrou ou saiu do túnel (para a contagem). */
    private var motionTunnel = false
    private var motionSimulated = false

    override fun onCreate() {
        super.onCreate()
        running = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            endTrip("user")
            TripNotifications.cancelAlert(this)
            finish()
            return START_NOT_STICKY
        }
        // O Android fechou o app no caminho e a pessoa o abriu de novo: segue de onde parou.
        val saved = if (intent?.action == ACTION_RESUME) TripBackup.load(this) else null
        val started0 = saved?.plan ?: intent?.getStringExtra(EXTRA_PLAN)?.let(TripPlan::fromJson)
        if (started0 == null) {
            finish()
            return START_NOT_STICKY
        }
        // Outra viagem por cima da que estava em andamento.
        if (job?.isActive == true) endTrip("replaced")
        if (saved == null) TripNotifications.cancelAlert(this)
        // Muda de trecho num roteiro com integração (switchTo, mais abaixo).
        // Com os tempos medidos entre as estações, onde houver ([MeasuredTimes]).
        // E com a estação do aviso escolhida ([TripAlert]).
        val settings = SettingsStore.get(this)
        fun measured(p: TripPlan) = (Regras.current.measuredTimes?.applyTo(p) ?: p)
            .let { TripAlert.applyTo(it, settings.alertStationsBefore, settings.alarmMarginMinutes) }
        var plan: TripPlan = measured(started0)
        TripNotifications.createChannels(this)
        // Por que a viagem andou, voltou ou ignorou uma leitura: só no registro de testes.
        fun estimatorFor(p: TripPlan) = TripEstimator(p, gpsLostMinutes = settings.gpsLostSeconds / 60.0).apply {
            if (DevLog.isEnabled) onDecision = { kind, fields -> DevLog.log("decision", "kind" to kind, *fields.toTypedArray()) }
            // Modo cooperativo (só com a opção ligada em Configurações): a hora em que o metrô parou em cada estação.
            if (Cooperative.enabled) {
                val passages = PassageCollector(p)
                onPassage = { index, at, fix ->
                    val atMillis = System.currentTimeMillis() + ((at - nowMinutes()) * 60_000).toLong()
                    passages.collect(index, atMillis, fix)?.let { Cooperative.send(this@TripService, it) }
                }
            }
        }
        var estimator = estimatorFor(plan)
        saved?.let { estimator.resumeFrom(it.index, it.delayMinutes) }
        TripLog.begin()
        review = TripReview()
        DeviceStateLog.snapshot(this, "trip_start")
        DevLog.log(
            "trip_start", "line" to plan.routeName, "headsign" to plan.headsign,
            "from" to plan.origin.name, "to" to plan.destination.name,
            "dep" to formatTime(plan.origin.scheduled), "arr" to formatTime(plan.destination.scheduled),
            "stops" to plan.stops.joinToString(" > ") { "${it.name} ${formatTime(it.scheduled)}" },
            // Só com tempos medidos: a hora esperada em cada estação, para comparar com a grade.
            "expected" to plan.stops.takeIf { s -> s.any { it.timing != null } }
                ?.joinToString(" > ") { "%.1f".format(java.util.Locale.US, it.expected) },
            "via_terminal" to plan.terminal?.takeIf { plan.viaTerminal }?.name,
            "alert_at" to plan.stops[plan.alertIndex].name,
            "sound" to settings.alarmSound, "voice" to TripTracker.isVoiceEnabled(this),
            "expanded" to TripTracker.isExpanded(this), "resumed" to (saved != null).takeIf { it },
            "simulated" to plan.simulated, "use_wifi" to SettingsStore.get(this).useStationWifi,
        )
        var lastLogged: Triple<Int, TripFix, Boolean>? = null
        var trip = ActiveTrip(plan, estimator.progress(nowMinutes()), alerted = saved?.alerted ?: false, arrived = false)
        val started = runCatching {
            ServiceCompat.startForeground(
                this,
                TripNotifications.ONGOING_ID,
                TripNotifications.ongoing(this, trip),
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                    else -> 0
                },
            )
        }
        if (started.isFailure) {
            // Sem permissão de localização o Android recusa o serviço; não há viagem.
            finish()
            return START_NOT_STICKY
        }
        TripTracker.publish(trip)
        stopMotion()
        motion = if (DevLog.motionEnabled) MotionRecorder(this).also { it.start() } else null
        // O Wi-Fi do Metrofor diz a estação mesmo com a opção de gravar desligada.
        val stationWifi = if (plan.simulated || !SettingsStore.get(this).useStationWifi) null else StationWifi.load(this)
        // Aprender redes novas: compara com a tabela do regras.json (as já aprendidas contam de novo).
        val sharedWifi = if (stationWifi != null) StationWifi.loadShared(this) else null
        sureStation = null
        radio = if (DevLog.radioEnabled || stationWifi != null) {
            RadioRecorder(
                this, record = DevLog.radioEnabled, stations = stationWifi,
                onMetrofor = sharedWifi?.let { known -> { networks -> learnWifi(known, networks) } },
            ) { wifiStations.tryEmit(it) }
                .also { it.start() }
        } else null
        motionTunnel = false
        motionSimulated = plan.simulated
        if (!plan.simulated) watchLocation()
        // Localização desligada no começo também conta: o registro mostra desde quando.
        var locationWasOn: Boolean? = null

        job?.cancel()
        job = scope.launch {
            // A origem não é anunciada: a pessoa já está nela.
            var announced = saved?.index?.coerceAtLeast(0) ?: 0
            // "Ainda não cheguei": a viagem como estava no aviso, e quando ele toca de novo.
            var snoozed: Pair<ActiveTrip, Long>? = null
            // Quando o metrô foi visto na estação de descer, e até quando esperar por isso.
            var lastAlert = trip
            var seenAt: Double? = null
            var limit: Double? = null
            // Roteiro com integração: a grade e o calculador de roteiros, para o próximo trecho.
            val repo by lazy { ScheduleRepository(this@TripService) }
            val router by lazy { JourneyPlanner.router(repo, settings) }

            // Troca para outro trecho (o próximo, ou o mesmo com o trem seguinte).
            fun switchTo(next: TripPlan, reason: String) {
                plan = next
                estimator = estimatorFor(next)
                announced = 0
                limit = null
                trip = ActiveTrip(next, estimator.progress(nowMinutes()), alerted = false, arrived = false,
                    departedMinutes = trip.departedMinutes, locationOff = trip.locationOff)
                review?.onLeg()
                DevLog.log(
                    "trip_leg", "reason" to reason, "line" to next.routeName, "from" to next.origin.name,
                    "to" to next.destination.name, "dep" to formatTime(next.origin.scheduled),
                    "leg" to next.journey?.current,
                )
            }

            // O próximo trecho do roteiro, saindo de [from] (a estação de integração ou,
            // se a pessoa perdeu o trem, a partida do trecho atual) a partir de agora.
            fun nextLeg(from: RoutePoint, doneLegs: Int): TripPlan? {
                val journey = plan.journey ?: return null
                val itinerary = router.plan(from, RoutePoint(journey.destRouteId, journey.destStopId),
                    nowMinutes().toInt(), limit = 1).firstOrNull() ?: return null
                return JourneyPlanner.plan(repo, itinerary, settings, plan.simulated, done = journey.legs.take(doneLegs))
                    ?.copy(placeName = plan.placeName)?.let(::measured)
            }

            fun ring(about: ActiveTrip, again: Boolean, by: String) {
                lastAlert = about
                TripNotifications.alert(this@TripService, about, again)
                DevLog.log("trip_alert", "station" to about.plan.stops.getOrNull(about.progress.index)?.name,
                    "presumed" to about.progress.presumed, "again" to again.takeIf { it }, "by" to by)
                if (TripTracker.isVoiceEnabled(this@TripService)) {
                    speak(if (again) getString(R.string.alarm_fire_again, about.plan.destination.name) else spokenAlert(about))
                }
            }

            /** O aviso (ou a soneca) no relógio do sistema, para o caso de o Android fechar o app. */
            fun backup() {
                val now = System.currentTimeMillis()
                fun at(minutes: Double) = now + ((minutes - nowMinutes()) * 60_000).toLong()
                val due = snoozed?.second ?: if (trip.alerted) null else at(TripAlert.dueAt(plan, trip.progress.delayMinutes))
                val current = SavedTrip(
                    // Um pouco depois da hora: com o serviço vivo, é ele quem avisa.
                    plan, trip.progress.index, trip.progress.delayMinutes, trip.alerted,
                    fireAt = due?.let { maxOf(it + CLOCK_SLACK_MILLIS, now + CLOCK_MIN_AHEAD_MILLIS) },
                    arrivalAt = at(trip.progress.arrivalMinutes),
                )
                if (TripBackup.save(this@TripService, current)) TripAlarmScheduler.schedule(this@TripService, current.fireAt)
            }

            fun update() {
                val speaking = TripTracker.isVoiceEnabled(this@TripService)
                // Localização desligada: sem GPS e sem Wi-Fi, a viagem segue só pela tabela.
                // O trilho avisa e o registro guarda quando (trip_location).
                val locationOn = plan.simulated || locationEnabled()
                if (locationOn != locationWasOn) {
                    if (locationWasOn != null || !locationOn) DevLog.log("trip_location", "on" to locationOn)
                    locationWasOn = locationOn
                    trip = trip.copy(locationOff = !locationOn)
                }
                // Depois de uma integração, o GPS ainda vê a pessoa na plataforma 3 min depois
                // da partida: ela perdeu o trem. Refaz o roteiro com o seguinte.
                val journey = plan.journey
                if (journey != null && journey.current > 0 && estimator.missedDeparture(nowMinutes(), MISSED_AFTER_MINUTES)) {
                    val missed = plan
                    nextLeg(RoutePoint(missed.routeId, missed.origin.stopId), doneLegs = journey.current)
                        ?.takeIf { it.origin.scheduled > missed.origin.scheduled }
                        ?.let { next ->
                            val text = TripNotifications.missed(this@TripService, missed, next, quiet = !speaking)
                            DevLog.log("trip_missed", "dep" to formatTime(missed.origin.scheduled), "next" to formatTime(next.origin.scheduled))
                            if (speaking) speak(text)
                            switchTo(next, "missed")
                        }
                }
                val progress = estimator.progress(nowMinutes())
                val arrived = progress.index >= plan.stops.lastIndex
                if (motion != null && !motionTunnel && crossesTunnel(plan, progress.index)) motionTunnel = true
                var alerted = trip.alerted
                var alertedNow = false
                // Partiu da origem e chegou na estação de aviso (ou já passou dela). Se já chegou
                // ao destino (GPS que volta depois do túnel), com a voz vale só o aviso de chegada.
                if (!alerted && TripAlert.due(plan, progress, nowMinutes()) && !(arrived && speaking && plan.stops.size > 2)) {
                    alerted = true
                    alertedNow = true
                    trip = trip.copy(progress = progress)
                    ring(trip, again = arrived && plan.stops.size > 2, by = "station")
                }
                // Disse "Ainda não cheguei": toca de novo ao ver o metrô chegar, ou no tempo marcado.
                snoozed?.let { (about, at) ->
                    val here = about.plan == plan && TripAlert.seenArriving(plan, progress)
                    if (here || System.currentTimeMillis() >= at) {
                        snoozed = null
                        ring(about, again = true, by = if (here) "arrived" else "snooze")
                    }
                }
                // Estação nova alcançada. Na estação do aviso principal, ele já basta.
                if (progress.index > announced) {
                    val previous = announced
                    announced = progress.index
                    // Chegou ao terminal de uma viagem "sentado": avisar para ficar no trem.
                    val turn = plan.turnaroundIndex
                    if (plan.viaTerminal && previous < turn && progress.index >= turn) {
                        val reached = trip.copy(progress = progress)
                        val text = TripNotifications.turnaround(this@TripService, reached, quiet = !speaking)
                        DevLog.log("trip_turnaround", "text" to text)
                        if (speaking) speak(text)
                    }
                    // A partida do terminal é a mesma estação: não anunciar de novo.
                    val isTerminalAgain = plan.viaTerminal && progress.index == turn + 1
                    // Chegada: o aviso que fica na barra depois que a viagem encerra. Só com a voz:
                    // em silêncio, a hora de descer já foi avisada.
                    val arrivedNow = progress.index >= plan.stops.lastIndex
                    if (arrivedNow && speaking) {
                        val belongings = SettingsStore.get(this@TripService).remindBelongings
                        val text = TripNotifications.arrived(this@TripService, trip.copy(progress = progress), belongings)
                        speak(text)
                    }
                    if (!alertedNow && !isTerminalAgain && !arrivedNow && progress.index != turn && speaking) {
                        val reached = trip.copy(progress = progress)
                        TripNotifications.station(this@TripService, reached)
                        DevLog.log("trip_station", "station" to plan.stops.getOrNull(progress.index)?.name, "presumed" to progress.presumed)
                        speak(spokenStation(reached))
                    }
                }
                val state = Triple(progress.index, progress.fix, progress.gpsSilentMinutes != null)
                if (state != lastLogged) {
                    lastLogged = state
                    DevLog.log(
                        "trip_progress", "index" to progress.index,
                        "station" to plan.stops.getOrNull(progress.index)?.name,
                        "fix" to progress.fix.name, "delay_min" to "%.1f".format(java.util.Locale.US, progress.delayMinutes),
                        "gps_silent_min" to progress.gpsSilentMinutes?.let { "%.1f".format(java.util.Locale.US, it) },
                        "eta" to formatTime(progress.arrivalMinutes.roundToInt()),
                    )
                }
                if (arrived && !trip.arrived) review?.onArrived(nowMinutes())
                // A saída vale a do primeiro trecho do roteiro.
                val departed = trip.departedMinutes
                    ?: progress.departureMinutes?.takeIf { (plan.journey?.current ?: 0) == 0 }
                trip = trip.copy(progress = progress, alerted = alerted, arrived = arrived, departedMinutes = departed)
                review?.onUpdate(trip)
                // Depois do aviso, um prazo que não cresce com o atraso: quem desceu antes, ou onde
                // nada funciona, não fica com o GPS ligado.
                if (alerted && plan.transfer == null && limit == null) {
                    val wait = if (speaking) settings.tripGiveUpMinutes.toDouble() else TripAlert.UNSEEN_MINUTES
                    limit = maxOf(progress.arrivalMinutes, nowMinutes()) + wait
                }
                if (seenAt == null && plan.transfer == null && TripAlert.seenArriving(plan, progress)) seenAt = nowMinutes()
                // Chegou à integração: segue no próximo trecho, sem a pessoa tocar em nada.
                if (arrived && plan.transfer != null && plan.journey != null) {
                    val done = (plan.journey?.current ?: 0) + 1
                    val next = nextLeg(RoutePoint(plan.routeId, plan.destination.stopId), doneLegs = done)
                    // Sem mais metrô na outra linha hoje, a viagem acaba aqui.
                    if (next != null) switchTo(next, "transfer") else limit = nowMinutes()
                }
                TripTracker.publish(trip)
                backup()
                runCatching {
                    getSystemService(NotificationManager::class.java)
                        .notify(TripNotifications.ONGOING_ID, TripNotifications.ongoing(this@TripService, trip))
                }
            }

            onClock = {
                DevLog.log("trip_clock")
                update()
                // O relógio já disparou: marca de novo, se o aviso ainda não saiu.
                TripBackup.forget()
                backup()
            }
            onSnooze = {
                snoozed = lastAlert to System.currentTimeMillis() + settings.alarmSnoozeMinutes * 60_000L
                DevLog.log("trip_snooze")
                backup()
            }

            launch {
                locationChanges.collect { update() }
            }
            // Recolheu ou abriu o trajeto: a notificação muda de texto na hora.
            launch {
                TripTracker.expanded(this@TripService).drop(1).collect { update() }
            }
            launch {
                TripTracker.voice(this@TripService).drop(1).collect { on ->
                    if (on == true) speak(getString(R.string.trip_voice_on_spoken)) else voice?.stop()
                }
            }
            launch {
                wifiStations.collect { station ->
                    estimator.onWifiStation(station, nowMinutes())
                    update()
                }
            }
            launch {
                LocationSource(this@TripService).updates(GPS_INTERVAL_MILLIS, 0f).collect { location ->
                    // Idade da posição: o Android às vezes entrega uma guardada.
                    val ageSeconds = (android.os.SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1e9
                    if (DevLog.isEnabled || TripLog.recording) {
                        val nearest = plan.stops.minBy {
                            distanceMeters(location.latitude, location.longitude, it.lat, it.lon)
                        }
                        DevLog.log(
                            "trip_gps", "provider" to location.provider, "lat" to location.latitude,
                            "lon" to location.longitude, "acc" to location.accuracy,
                            "speed" to location.takeIf { it.hasSpeed() }?.speed,
                            "sats" to location.satellites(),
                            "nearest" to nearest.name,
                            "dist_m" to distanceMeters(location.latitude, location.longitude, nearest.lat, nearest.lon).toInt(),
                            "age_s" to ageSeconds.toInt(),
                            "ignored" to (DevLog.ignoreGps && !plan.simulated).takeIf { it },
                        )
                    }
                    // Teste do túnel: a posição fica só no registro; a viagem anda pelo Wi-Fi e pela tabela.
                    if (DevLog.ignoreGps && !plan.simulated) {
                        update()
                        return@collect
                    }
                    // Satélite bom e colado numa estação: as redes vistas agora são dela ([learnWifi]).
                    if (!plan.simulated && location.provider == LocationManager.GPS_PROVIDER &&
                        location.accuracy <= WifiLearning.SURE_ACCURACY_M && ageSeconds <= SURE_FIX_MAX_AGE_SECONDS
                    ) {
                        val stop = plan.stops.minBy { distanceMeters(location.latitude, location.longitude, it.lat, it.lon) }
                        val meters = distanceMeters(location.latitude, location.longitude, stop.lat, stop.lon)
                        sureStation = if (meters <= WifiLearning.SURE_DISTANCE_M) {
                            JourneyPlanner.plainName(stop.name) to android.os.SystemClock.elapsedRealtime()
                        } else {
                            null
                        }
                    }
                    if (ageSeconds <= MAX_LOCATION_AGE_SECONDS) {
                        estimator.onLocation(
                            location.latitude, location.longitude, location.accuracy, nowMinutes(),
                            fromNetwork = location.provider == LocationManager.NETWORK_PROVIDER,
                        )
                    }
                    update()
                }
            }
            while (true) {
                update()
                val minutes = nowMinutes()
                val seen = seenAt
                // Na simulação não há o que esperar: só a voz terminar de falar a chegada.
                if (trip.arrived && plan.simulated) delay(ARRIVED_LINGER_MILLIS)
                val over = when {
                    trip.arrived && plan.simulated -> true
                    seen != null -> minutes - seen >= TripAlert.STOP_MINUTES
                    else -> limit?.let { minutes >= it } == true
                }
                if (over) {
                    endTrip(if (seen != null || trip.arrived) "arrived" else "give_up",
                        "seen" to (seen != null), "delay_min" to "%.1f".format(java.util.Locale.US, trip.progress.delayMinutes))
                    finish()
                    break
                }
                if (minutes > plan.destination.expected + trip.progress.delayMinutes + settings.tripGiveUpMinutes) {
                    endTrip("give_up")
                    finish()
                    break
                }
                delay(TICK_MILLIS)
            }
        }
        return START_NOT_STICKY
    }

    /** A voz só existe depois do primeiro uso: em silêncio, o celular nem carrega a fala. */
    private fun speak(text: String) {
        (voice ?: TripVoice(this).also { voice = it }).speak(text)
    }

    /** "Padre Cícero." — e "Faltam 3 estações para Parangaba." só quando faltam 3; ou a chegada. */
    private fun spokenStation(trip: ActiveTrip): String {
        val plan = trip.plan
        val index = trip.progress.index.coerceIn(0, plan.stops.lastIndex)
        if (index == plan.stops.lastIndex) return getString(R.string.trip_arrived, plan.destination.name)
        val name = if (trip.progress.presumed) {
            getString(R.string.trip_station_presumed, plan.stops[index].name)
        } else {
            plan.stops[index].name
        }
        return name + "." + (TripNotifications.stationDetail(this, trip)?.let { " $it" } ?: "")
    }

    /** "Prepare-se para descer. Faltam 2 estações para Benfica." */
    private fun spokenAlert(trip: ActiveTrip): String =
        (if (trip.plan.simulated) getString(R.string.trip_sim) + ". " else "") + spokenAlertText(trip)

    private fun spokenAlertText(trip: ActiveTrip): String {
        val left = trip.progress.stationsLeft(trip.plan)
        val prefix = if (trip.progress.presumed) getString(R.string.trip_presumed_prefix) + ", " else ""
        if (trip.plan.transfer != null) {
            return getString(R.string.trip_transfer_alert_title, trip.plan.destination.name) + ". " + prefix +
                TripNotifications.transferAlert(this, trip).replaceFirstChar { if (prefix.isNotEmpty()) it.lowercaseChar() else it }
        }
        return getString(R.string.trip_alert_title) + ". " + prefix + getString(
            R.string.trip_alert_text,
            resources.getQuantityString(R.plurals.trip_left, left, left),
            trip.plan.destination.name,
        ).replaceFirstChar { if (prefix.isNotEmpty()) it.lowercaseChar() else it }.let {
            if (SettingsStore.get(this).remindBelongings) it + " " + getString(R.string.trip_belongings) else it
        }
    }

    /**
     * Fecha o registro da viagem, com os problemas que ela teve (`trip_review`).
     */
    private fun endTrip(reason: String, vararg extra: Pair<String, Any?>) {
        val review = review ?: TripReview()
        val problems = review.problems(reason)
        DevLog.log(
            "trip_review", "problems" to problems.joinToString(","),
            "arrival_error_min" to review.arrivalErrorMinutes?.let { "%.1f".format(java.util.Locale.US, it) },
            "max_gps_silent_min" to "%.1f".format(java.util.Locale.US, review.maxGpsSilentMinutes),
        )
        DevLog.log("trip_end", "reason" to reason, *extra)
        Cooperative.flush(this)
        TripLog.end()
        this.review = null
    }

    /**
     * Conta a viagem se gravou pelo menos [MOTION_MIN_SECONDS] de movimento (e não
     * era simulação); ao chegar à meta de viagens pelo túnel, avisa uma vez.
     */
    private fun stopMotion() {
        unwatchLocation()
        radio?.stop()
        radio = null
        val recorder = motion ?: return
        motion = null
        recorder.stop()
        if (motionSimulated || recorder.seconds < MOTION_MIN_SECONDS) return
        if (DevLog.countMotionTrip(this, motionTunnel)) TripNotifications.motionGoal(this)
    }

    /** Até a estação [index], a viagem passou da superfície para o túnel, ou ao contrário. */
    private fun crossesTunnel(plan: TripPlan, index: Int): Boolean =
        (1..index.coerceAtMost(plan.stops.lastIndex)).any { plan.stops[it].underground != plan.stops[it - 1].underground }

    private fun finish() {
        job?.cancel()
        onClock = null
        onSnooze = null
        TripBackup.clear(this)
        TripAlarmScheduler.schedule(this, null)
        // Sem resposta ao aviso, ele não fica na barra depois da viagem.
        TripNotifications.cancelAlert(this)
        stopMotion()
        TripTracker.publish(null)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        onClock = null
        onSnooze = null
        if (running === this) running = null
        stopMotion()
        voice?.shutdown()
        voice = null
        TripTracker.publish(null)
        super.onDestroy()
    }

    private fun nowMinutes(): Double {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("America/Fortaleza"))
        return calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE) +
            calendar.get(Calendar.SECOND) / 60.0
    }

    companion object {
        const val ACTION_START = "io.github.giova.metroceara.trip.START"
        const val ACTION_RESUME = "io.github.giova.metroceara.trip.RESUME"
        const val ACTION_STOP = "io.github.giova.metroceara.trip.STOP"
        const val EXTRA_PLAN = "plan"

        private var running: TripService? = null

        /** O relógio do sistema disparou: `false` = não há viagem acompanhada para responder. */
        internal fun clock(): Boolean = running?.onClock?.let { it(); true } ?: false

        /** "Ainda não cheguei": `false` = não há viagem acompanhada para responder. */
        internal fun snooze(): Boolean = running?.onSnooze?.let { it(); true } ?: false

        /** O relógio do sistema toca isto depois da hora do aviso, só se o serviço não tiver avisado. */
        private const val CLOCK_SLACK_MILLIS = 30_000L
        private const val CLOCK_MIN_AHEAD_MILLIS = 60_000L
        private const val GPS_INTERVAL_MILLIS = 5_000L
        /** Posição mais velha que isto (guardada pelo Android) não move a viagem. */
        private const val MAX_LOCATION_AGE_SECONDS = 30.0
        /** Posição de satélite mais velha que isto não serve para aprender redes. */
        private const val SURE_FIX_MAX_AGE_SECONDS = 10.0
        private const val TICK_MILLIS = 15_000L
        private const val ARRIVED_LINGER_MILLIS = 8_000L
        /** Depois de uma integração: ainda na plataforma tanto tempo depois da partida = perdeu o trem. */
        private const val MISSED_AFTER_MINUTES = 3.0
        /** Viagem com menos movimento gravado que isto não conta (encerrada logo). */
        private const val MOTION_MIN_SECONDS = 300
    }
}
