package io.github.giova.metroceara.ui

import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import io.github.giova.metroceara.alerts.OperationAlerts
import io.github.giova.metroceara.data.ShareArrival
import io.github.giova.metroceara.data.LegStation
import io.github.giova.metroceara.data.DayType
import io.github.giova.metroceara.data.Landmark
import io.github.giova.metroceara.data.ServiceDay
import io.github.giova.metroceara.data.near
import io.github.giova.metroceara.data.tomorrowStatus
import io.github.giova.metroceara.data.walkMinutes
import io.github.giova.metroceara.data.LeaveScheduler
import io.github.giova.metroceara.data.LeaveStore
import io.github.giova.metroceara.data.Routine
import androidx.compose.runtime.key
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import android.Manifest
import android.os.Build
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.res.stringResource
import io.github.giova.metroceara.data.Regras
import io.github.giova.metroceara.data.RecentTrip
import io.github.giova.metroceara.data.RecentTrips
import io.github.giova.metroceara.data.JourneyPlanner
import io.github.giova.metroceara.data.AccessWay
import io.github.giova.metroceara.data.transferRule
import io.github.giova.metroceara.data.transferMinutes
import io.github.giova.metroceara.data.nowDayOfWeek
import io.github.giova.metroceara.data.formatTime
import io.github.giova.metroceara.data.bikeRuleFor
import io.github.giova.metroceara.data.bikeBoarding
import io.github.giova.metroceara.data.Router
import io.github.giova.metroceara.data.RoutePoint
import io.github.giova.metroceara.data.Mobility
import io.github.giova.metroceara.data.Itinerary
import androidx.compose.runtime.produceState
import io.github.giova.metroceara.data.distanceMeters
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.giova.metroceara.R
import java.util.UUID
import io.github.giova.metroceara.data.dateOf
import io.github.giova.metroceara.data.millisAt
import io.github.giova.metroceara.data.MetroPassage
import io.github.giova.metroceara.data.OpenChain
import io.github.giova.metroceara.data.PassageCollector
import io.github.giova.metroceara.data.SecondLook
import io.github.giova.metroceara.data.StationVisit
import io.github.giova.metroceara.data.StationVisits
import io.github.giova.metroceara.trip.Cooperative
import io.github.giova.metroceara.trip.LiveDelays
import io.github.giova.metroceara.data.Direction
import io.github.giova.metroceara.data.Stop
import io.github.giova.metroceara.data.TripPlan
import io.github.giova.metroceara.data.TripStop
import io.github.giova.metroceara.trip.TripTracker
import io.github.giova.metroceara.trip.WifiHere
import io.github.giova.metroceara.data.StationWifi
import io.github.giova.metroceara.widget.StationWidget
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.LocationSource
import io.github.giova.metroceara.data.ShownFix
import io.github.giova.metroceara.data.keepsOver
import io.github.giova.metroceara.data.logFields
import io.github.giova.metroceara.data.MetroforDatabase
import io.github.giova.metroceara.data.MetroforNews
import io.github.giova.metroceara.data.PinnedStation
import io.github.giova.metroceara.data.Place
import io.github.giova.metroceara.data.Places
import io.github.giova.metroceara.data.ScheduleRepository
import io.github.giova.metroceara.data.ScheduleStore
import io.github.giova.metroceara.data.ItineraryLeg
import io.github.giova.metroceara.data.MondayReturn
import io.github.giova.metroceara.data.isSameStation
import io.github.giova.metroceara.data.isSundayWithoutService
import io.github.giova.metroceara.data.seatedSearchFrom
import io.github.giova.metroceara.data.Station
import io.github.giova.metroceara.data.nearestBikeTo
import io.github.giova.metroceara.data.SettingsStore
import io.github.giova.metroceara.data.nearestStations
import io.github.giova.metroceara.data.byWifiName
import io.github.giova.metroceara.data.WifiLearning
import io.github.giova.metroceara.data.CommuteKind
import io.github.giova.metroceara.data.CommuteSchedule
import io.github.giova.metroceara.data.CommuteStore
import io.github.giova.metroceara.data.commuteDestination
import io.github.giova.metroceara.data.pickCommute
import io.github.giova.metroceara.data.viaStation
import io.github.giova.metroceara.data.vehicleName
import io.github.giova.metroceara.data.HomeBlock
import io.github.giova.metroceara.data.WeekPlan
import io.github.giova.metroceara.data.HomeLayout
import io.github.giova.metroceara.data.HomeLayoutStore
import io.github.giova.metroceara.data.nextDepartures
import io.github.giova.metroceara.data.nowMinutes
import java.util.Calendar
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TICK_MILLIS = 15_000L

/** Acima disto, a estação mais perto não diz em que rede a pessoa está. */
private const val FAR_FROM_RAILS_METERS = 30_000.0

/** Grade baixada há mais que isto: a tela inicial diz de quando ela é. */
private const val STALE_SCHEDULE_MILLIS = 60 * 60_000L
/** "Todas as notícias": as dos últimos 7 dias. */
private const val NEWS_DAYS = 7

/** GPS da tela inicial: no intervalo das configurações, ou ao andar 30 m. */
private const val HOME_GPS_MIN_METERS = 30f

private const val USER_POSITION_MAX_AGE_MILLIS = 10L * 60 * 1000
/** Com o Planeje sua viagem aberto, de quanto em quanto lê as redes já buscadas pelo Android (grátis). */
private const val WIFI_HERE_READ_MILLIS = 10_000L
/** Segunda olhada: de quanto em quanto o app guarda a estação em que a pessoa está. */
private const val VISIT_READ_MILLIS = 5_000L
/** Só vale o que foi visto há até isto: a tela pode mostrar a estação de antes. */
private const val VISIT_FRESH_MILLIS = 30_000L
/** Pelo GPS, até aqui a pessoa está na estação. */
private const val VISIT_MAX_METERS = 150.0
/** "Onde você vai descer?": no máximo tantos destinos prontos. */
private const val ALARM_TARGETS_MAX = 4
/** Por quanto tempo o Wi-Fi da estação, depois de visto, segura o GPS na tela inicial. */
private const val HOME_WIFI_HOLD_MILLIS = 60_000L
/** De quanto em quanto tempo o app aberto olha as redes para aprender as da estação. */
private const val WIFI_LEARN_READ_MILLIS = 5_000L

/** Andando a uns 4,5 km/h, para contar a caminhada até a estação de partida do roteiro. */
private const val WALK_METERS_PER_MINUTE = 75.0

/** Até essa caminhada, a pessoa já está na estação. */
private const val ORIGIN_WALK_FREE_MINUTES = 3

/** Pedido de abrir uma estação vindo de fora da tela (toque no widget). */
val OpenStationRequest = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)

/**
 * Pedido de abrir o roteiro vindo do aviso da hora de sair ("Iniciar modo
 * viagem"): estação e linha de origem, estação e linha de destino.
 */
val JourneyRequest = kotlinx.coroutines.flow.MutableStateFlow<List<String>?>(null)

/** Dia a abrir em Feriados e dias especiais, vindo da notificação. */
val SpecialDayRequest = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)


private fun formatKm(meters: Double): String =
    if (meters < 1000) "${meters.toInt()} m" else "%.1f km".format(meters / 1000).replace('.', ',')



@Composable
fun AppRoot() {
    val context = LocalContext.current
    val settings = SettingsStore.flow(context).collectAsState().value ?: SettingsStore.get(context)

    // O GTFS do Metrofor traz a grade do dia; baixamos uma vez por dia e o
    // repositório é recriado quando chega grade nova ou o dia vira.
    var today by remember { mutableStateOf(ScheduleStore.today()) }
    var scheduleVersion by remember { mutableIntStateOf(0) }
    var scheduleSyncing by remember { mutableStateOf(false) }
    // Cada vez que o app abre ou volta para a frente, baixa a grade do dia do
    // Metrofor (é pequena). Um download cortado ao fechar o app é refeito aqui.
    var opened by remember { mutableIntStateOf(0) }
    // Com o app aberto na virada das 00:40, baixa a grade do dia sem esperar reabrir.
    var feedReady by remember { mutableStateOf(!ScheduleStore.beforeFeedTime()) }
    var notices by remember { mutableStateOf(ScheduleStore.notices()) }
    // As outras notícias do Metrofor, só para quem escolheu "Todas as notícias".
    var news by remember { mutableStateOf(Regras.current.recentNews(ScheduleStore.today(), ScheduleStore.daysAgo(NEWS_DAYS))) }
    val shownNews = if (settings.allNews) news else emptyList()
    LaunchedEffect(today, opened, feedReady) {
        scheduleSyncing = true
        DevLog.log("sync_start")
        // As regras vêm antes: a montagem da grade usa as integrações delas.
        val operations = Regras.current.operations
        withContext(Dispatchers.IO) {
            runCatching { ScheduleStore.syncRules(context) }
                .onFailure { DevLog.log("regras_sync_fail", "reason" to (it.message ?: it.javaClass.simpleName)) }
        }
        // Aviso novo: as telas refazem as contas já, sem esperar a grade nem a virada do minuto
        // (Enem de 15/11: "Hoje não tem metrô nem VLT" por até um minuto, num domingo com metrô).
        if (Regras.current.operations != operations) {
            scheduleVersion++
            notices = ScheduleStore.notices()
        }
        // Domingo sem operação anunciada não tem metrô: a grade que o Metrofor serve
        // nesses dias é cópia da de dia útil e não deve ser guardada como "domingo".
        // As regras acabaram de chegar, então uma operação anunciada já conta.
        val result = if (isSundayWithoutService()) {
            DevLog.log("sync_skip", "reason" to "domingo sem operação")
            // Só as de segunda e de sábado, para "A semana" e "Planejar".
            val fresh = withContext(Dispatchers.IO) {
                runCatching { ScheduleStore.syncForecasts(context, MetroforDatabase.bundledFile(context)) }.getOrDefault(false)
            }
            if (fresh) scheduleVersion++
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { ScheduleStore.sync(context, MetroforDatabase.bundledFile(context)) }
            }
        }
        result?.exceptionOrNull()?.let { DevLog.log("sync_fail", "reason" to (it.message ?: it.javaClass.simpleName)) }
        scheduleSyncing = false
        if (result?.isSuccess == true) scheduleVersion++
        // As notícias de operação especial vêm no regras.json, já baixado acima.
        notices = ScheduleStore.notices()
        news = Regras.current.recentNews(ScheduleStore.today(), ScheduleStore.daysAgo(NEWS_DAYS))
        // Com o app aberto o aviso está na tela: não precisa de notificação depois.
        OperationAlerts.markSeen(context)
        StationWidget.update(context)
    }

    // A primeira abertura copia o banco de assets; isso sai da thread principal.
    var repository by remember { mutableStateOf<ScheduleRepository?>(null) }
    LaunchedEffect(context, today, scheduleVersion) {
        repository = withContext(Dispatchers.IO) { ScheduleRepository(context) }.also {
            DevLog.log("schedule_source", "kind" to it.source.kind.name, "date" to it.source.date)
        }
    }

    val repo = repository
    if (repo == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    // Guardamos apenas os ids para a navegação sobreviver à rotação de tela.
    var routeId by rememberSaveable { mutableStateOf<String?>(null) }
    var stopId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var passAppOpen by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var fareGuideOpen by rememberSaveable { mutableStateOf(false) }
    var sourcesOpen by rememberSaveable { mutableStateOf(false) }
    var specialDaysOpen by rememberSaveable { mutableStateOf(false) }
    // O dia que já aparece aberto na lista, quando ela vem do toque num aviso.
    var specialDay by rememberSaveable { mutableStateOf<String?>(null) }
    fun openSpecialDays(day: String?) {
        specialDay = day
        specialDaysOpen = true
    }
    // "A semana" com todas as linhas e o dia que já vem aberto nela.
    var weekOpen by rememberSaveable { mutableStateOf(false) }
    var weekDay by rememberSaveable { mutableStateOf<String?>(null) }
    var passatemposOpen by rememberSaveable { mutableStateOf(false) }
    // "Conheça o app": aberto e em que recurso está (para voltar ao mesmo depois do "Experimentar").
    var tourOpen by rememberSaveable { mutableStateOf(false) }
    var tourPage by rememberSaveable { mutableStateOf(0) }
    var accessOpen by rememberSaveable { mutableStateOf(false) }
    // "Conte sobre você": as perguntas (sozinhas na primeira abertura) e o resumo.
    var profileQuestions by rememberSaveable { mutableStateOf(HomeLayoutStore.shouldAskProfile(context)) }
    // Na primeira abertura, antes das perguntas, o tour; a última tela dele é a apresentação
    // das perguntas, que então começam direto na primeira (profileStart = 1).
    var firstTour by rememberSaveable { mutableStateOf(profileQuestions) }
    var profileStart by rememberSaveable { mutableStateOf(0) }
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    var profileJustFinished by rememberSaveable { mutableStateOf(false) }
    var fineSettingsOpen by rememberSaveable { mutableStateOf(false) }
    // Uma das 4 telas dos Ajustes finos (nome do FinePage), aberta por cima da lista.
    var finePage by rememberSaveable { mutableStateOf<String?>(null) }
    var styleOpen by rememberSaveable { mutableStateOf(false) }
    var orderOpen by rememberSaveable { mutableStateOf(false) }
    // Aba da barra de baixo (Início, Rotas, Linhas): volta a ela depois de abrir uma linha.
    var homeTab by rememberSaveable { mutableStateOf(HomeTab.HOME) }
    // Na tela inicial, a estação aberta além da mais perto ("stopId+routeId"); null = a mais perto.
    var expandedStation by rememberSaveable { mutableStateOf<String?>(null) }
    val homeLayout = HomeLayoutStore.flow(context).collectAsState().value ?: HomeLayout()
    // Sentido em que a tela de horários deve abrir (vindo de uma baldeação).
    var openDirectionId by rememberSaveable { mutableStateOf<Int?>(null) }
    // Toque no widget: abre a tela da estação dele.
    val widgetRequest by OpenStationRequest.collectAsState()

    val routes = remember(repo) { repo.routes() }
    val bikeStations = remember(repo) { repo.bikeStations() }

    val route = routeId?.let { id -> remember(id, repo) { repo.route(id) } }
    val stop = stopId?.let { id -> remember(id, repo) { repo.stop(id) } }

    // ---------------------------------------------------------- tela inicial --
    val scope = rememberCoroutineScope()
    val pinned = remember(context) { PinnedStation(context) }
    val locationSource = remember(context) { LocationSource(context) }
    var homeState by remember { mutableStateOf<HomeStation>(HomeStation.Idle) }
    var now by remember { mutableIntStateOf(nowMinutes()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(TICK_MILLIS)
            now = nowMinutes()
            today = ScheduleStore.today()
            feedReady = !ScheduleStore.beforeFeedTime()
        }
    }

    // As estações da tela inicial (até 3): a mais próxima, a de outra linha até a
    // distância das configurações (3 km no padrão) e a seguinte.
    fun nearbyState(stations: List<Station>, lat: Double, lon: Double): HomeStation.Nearby? {
        val nearest = stations.nearestStations(lat, lon, settings.nearbyLinesMeters.toDouble())
        val (main, distance) = nearest.firstOrNull() ?: return null
        return HomeStation.Nearby(main, distance, lat, lon, nearest.drop(1))
    }

    // A posição que está na tela, para uma menos precisa não tomar o lugar dela.
    var shownFix by remember { mutableStateOf<ShownFix?>(null) }

    // Wi-Fi do Metrofor (tabela das redes de cada estação) e o leitor das redes vistas.
    val wifiTable by produceState<StationWifi?>(null) { value = withContext(Dispatchers.IO) { StationWifi.load(context) } }
    val wifiReader = remember { WifiHere(context) }
    // Quando a tela inicial viu por último o Wi-Fi de uma estação (relógio desde o boot).
    var homeWifiAt by remember { mutableLongStateOf(0L) }

    /**
     * Tela inicial pelo Wi-Fi (05/12/2026): se o celular vê a rede de uma estação,
     * a pessoa está nela, mesmo debaixo da terra, onde o GPS some. Só lê o que o
     * Android já buscou (de graça); `null` sem rede de estação à vista.
     */
    fun wifiHomeState(stations: List<Station>): HomeStation.Nearby? {
        val table = wifiTable ?: return null
        if (!settings.useStationWifi || !locationSource.hasPermission()) return null
        val name = wifiReader.strongest(table) ?: return null
        val station = stations.byWifiName(name) ?: return null
        return nearbyState(stations, station.lat, station.lon)?.copy(byWifi = true)
    }

    suspend fun locate(trigger: String = "start") {
        homeState = HomeStation.Locating
        shownFix = null
        val started = android.os.SystemClock.elapsedRealtime()
        DevLog.log(
            "loc_request",
            "trigger" to trigger,
            "fine" to locationSource.hasFinePermission(),
            "providers" to locationSource.enabledProviders(),
        )
        // O Wi-Fi da estação vem primeiro: na hora, sem esperar satélite.
        val byWifi = wifiHomeState(withContext(Dispatchers.IO) { repo.stations() })
        if (byWifi != null) {
            homeWifiAt = android.os.SystemClock.elapsedRealtime()
            DevLog.log("home_wifi", "trigger" to trigger, "station" to byWifi.station.stopName)
            homeState = byWifi
            return
        }
        val position = locationSource.current()
        val elapsed = android.os.SystemClock.elapsedRealtime() - started
        // O Wi-Fi da estação apareceu enquanto o GPS procurava: ele fica.
        if ((homeState as? HomeStation.Nearby)?.byWifi == true) {
            DevLog.log("loc_skip", "ms" to elapsed, "kept" to "wifi")
            return
        }
        if (position == null) {
            DevLog.log("loc_fail", "ms" to elapsed)
            homeState = HomeStation.Unavailable(HomeStation.Reason.NO_FIX)
            return
        }
        DevLog.log("loc_ok", "ms" to elapsed, *position.logFields())
        shownFix = ShownFix(
            position.latitude, position.longitude, position.accuracy, android.os.SystemClock.elapsedRealtime(),
            measuredAtMillis = position.elapsedRealtimeNanos / 1_000_000,
        )
        val stations = withContext(Dispatchers.IO) { repo.stations() }
        homeState = nearbyState(stations, position.latitude, position.longitude)
            ?: HomeStation.Unavailable(HomeStation.Reason.NO_FIX)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.any { it }) {
            // Quem tinha escolhido a estação à mão pediu a localização: ela passa a valer.
            pinned.clear()
            scope.launch { locate() }
        } else if (homeState !is HomeStation.Pinned) {
            homeState = HomeStation.Unavailable(HomeStation.Reason.PERMISSION_DENIED)
        }
    }

    fun refreshHome() {
        // Uma estação fixada é uma escolha explícita: ela ganha do GPS.
        val chosen = pinned.get()
        if (chosen != null) {
            val station = repo.station(chosen.first, chosen.second)
            if (station != null) {
                homeState = HomeStation.Pinned(station)
                return
            }
            // A estação fixada sumiu do feed; esquecemos e seguimos.
            pinned.clear()
        }
        if (locationSource.hasPermission()) {
            scope.launch { locate() }
        } else if (homeState is HomeStation.Pinned) {
            homeState = HomeStation.Idle
        }
    }

    LaunchedEffect(repo) { refreshHome() }

    // GPS contínuo enquanto a tela está visível e a estação veio do GPS: ao
    // descer em outra estação, o destaque acompanha. Estação fixada ganha do
    // GPS, então aí não seguimos nada.
    val lifecycleOwner = LocalLifecycleOwner.current
    var visible by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    visible = true
                    // Não reinicia um download em andamento: mudar a chave cancelaria o atual.
                    if (!scheduleSyncing) opened++
                }
                Lifecycle.Event.ON_STOP -> visible = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Também depois de uma falha: o GPS frio pode achar satélites só depois de
    // um tempo, e aí a estação aparece sozinha, sem a pessoa tocar em nada.
    val gpsFailed = (homeState as? HomeStation.Unavailable)?.reason == HomeStation.Reason.NO_FIX
    val followGps = visible && (homeState is HomeStation.Nearby || gpsFailed) && locationSource.hasPermission()
    LaunchedEffect(followGps, repo, settings) {
        if (!followGps) return@LaunchedEffect
        val stations = withContext(Dispatchers.IO) { repo.stations() }
        locationSource.updates(settings.homeGpsSeconds * 1000L, HOME_GPS_MIN_METERS).collect { position ->
            val receivedAt = android.os.SystemClock.elapsedRealtime()
            // Wi-Fi da estação visto há pouco: ele diz onde a pessoa está, o GPS espera.
            if ((homeState as? HomeStation.Nearby)?.byWifi == true && receivedAt - homeWifiAt <= HOME_WIFI_HOLD_MILLIS) {
                DevLog.log("home_gps_skip", *position.logFields(), "kept" to "wifi")
                return@collect
            }
            val shown = shownFix
            if (shown.keepsOver(
                    position.latitude, position.longitude, position.accuracy,
                    receivedAt, settings.homeFixHoldSeconds * 1000L,
                )
            ) {
                DevLog.log(
                    "home_gps_skip", *position.logFields(),
                    "kept_acc" to shown?.accuracyMeters,
                    "kept_age_s" to shown?.let { (receivedAt - it.atMillis) / 1000 },
                )
                return@collect
            }
            nearbyState(stations, position.latitude, position.longitude)?.let {
                DevLog.log(
                    "home_gps", *position.logFields(),
                    "station" to it.station.stopName, "dist_m" to it.distanceMeters.toInt(),
                )
                shownFix = ShownFix(
                    position.latitude, position.longitude, position.accuracy, receivedAt,
                    measuredAtMillis = position.elapsedRealtimeNanos / 1_000_000,
                )
                homeState = it
            }
        }
    }

    // Modo cooperativo com o app só aberto: duas estações da Linha Sul vistas pelo Wi-Fi, num
    // tempo que o metrô faz, dizem que a pessoa está nele e em que sentido ([OpenChain]).
    fun noteOpenPassage(stopName: String) {
        // Com a viagem acompanhada, é o serviço que mede.
        if (!Cooperative.enabled || TripTracker.active.value != null) return
        val line = repo.routes().firstOrNull { it.name in PassageCollector.LINES } ?: return
        val direction = repo.directions(line.id).firstOrNull() ?: return
        val names = repo.stops(line.id, direction.id).map { JourneyPlanner.plainName(it.name) }
        val station = JourneyPlanner.plainName(stopName)
        if (station !in names) return
        val at = System.currentTimeMillis()
        val chain = StationVisits.chain(context, at)
        if (chain == null) {
            StationVisits.saveChain(context, OpenChain(StationVisit(station, at)))
            return
        }
        val (next, step) = chain.next(station, at, names, PassageCollector::newCode)
        StationVisits.saveChain(context, next)
        val code = next.trip ?: return
        if (step == null) return
        // O sentido é o nome da última estação para aquele lado.
        val headsign = if (step > 0) names.last() else names.first()
        Cooperative.send(context, MetroPassage(code, line.name, headsign, station, at, "abertura"))
    }

    // Wi-Fi da estação na tela inicial, com o app na tela e a estação vindo da
    // posição (não a fixada): uma busca ao abrir e a leitura de graça a cada 10 s.
    // Ao sair da estação a rede some e, passado [HOME_WIFI_HOLD_MILLIS], o GPS volta.
    val homeWifiOn = visible && settings.useStationWifi && wifiTable != null && locationSource.hasPermission() &&
        (homeState is HomeStation.Nearby || homeState is HomeStation.Locating || gpsFailed)
    LaunchedEffect(homeWifiOn, repo) {
        if (!homeWifiOn) return@LaunchedEffect
        val stations = withContext(Dispatchers.IO) { repo.stations() }
        wifiReader.requestScan()
        while (true) {
            val seen = withContext(Dispatchers.IO) { wifiHomeState(stations) }
            if (seen != null) {
                homeWifiAt = android.os.SystemClock.elapsedRealtime()
                withContext(Dispatchers.IO) { noteOpenPassage(seen.station.stopName) }
                val current = homeState as? HomeStation.Nearby
                if (current?.byWifi != true || current.station.stopId != seen.station.stopId) {
                    DevLog.log("home_wifi", "trigger" to "follow", "station" to seen.station.stopName)
                    shownFix = null
                    homeState = seen
                }
            }
            delay(WIFI_HERE_READ_MILLIS)
        }
    }

    // ------------------------------------------------------------ viagem ----
    // Onde a pessoa está: a posição do GPS da tela inicial, ou, com estação
    // fixada, a última guardada no aparelho. `null` = não sabemos.
    fun userDistanceTo(lat: Double, lon: Double): Double? {
        val (userLat, userLon) = when (val state = homeState) {
            is HomeStation.Nearby -> state.userLat to state.userLon
            else -> locationSource.lastKnown(USER_POSITION_MAX_AGE_MILLIS)
                ?.let { it.latitude to it.longitude }
        } ?: return null
        return distanceMeters(userLat, userLon, lat, lon)
    }

    // As estações cuja rede Wi-Fi do Metrofor o celular está vendo, lidas com o
    // Planeje sua viagem aberto (abaixo).
    var wifiHere by remember { mutableStateOf(emptySet<String>()) }

    /** As estações com Wi-Fi à vista agora, só lendo o que o Android já buscou (sem busca nova). */
    fun readWifiHere(): Set<String> {
        val table = wifiTable ?: return emptySet()
        if (!settings.useStationWifi || !locationSource.hasPermission()) return emptySet()
        return wifiReader.stations(table)
    }

    /** O Wi-Fi da estação [name] está à vista: a pessoa está nela, sem precisar do GPS. */
    fun atStationByWifi(name: String): Boolean = JourneyPlanner.plainName(name) in wifiHere

    /**
     * Pode começar a viagem dali: o Wi-Fi da estação à vista ou, sem ele, a distância
     * do GPS (longe demais não; posição desconhecida deixa tentar).
     */
    fun tripAllowedFrom(name: String, lat: Double, lon: Double): Boolean =
        atStationByWifi(name) || (userDistanceTo(lat, lon) ?: 0.0) <= settings.tripMaxMeters

    var farTrip by remember { mutableStateOf<Pair<TripPlan, Double>?>(null) }
    // Direto x sentado pelo terminal, esperando a escolha da pessoa.
    var tripChoice by remember { mutableStateOf<Pair<TripPlan, TripPlan>?>(null) }

    val activeTrip by TripTracker.active.collectAsState()
    // O trajeto aberto (o trilho) ou recolhido (o app livre), como a pessoa deixou da última vez.
    val tripExpanded by TripTracker.expanded(context).collectAsState()
    // O Android fechou o app no caminho: a viagem continua de onde parou.
    LaunchedEffect(Unit) { if (locationSource.hasPermission()) TripTracker.resume(context, settings.tripGiveUpMinutes) }

    // Redes METROFOR que nenhuma tabela conhece, com o app na tela e fora de viagem:
    // com o GPS bom colado numa estação, o app aprende sozinho (como na viagem), sem
    // perguntar nada. A pergunta da estação e o convite para enviar saíram em 18/12/2026.
    val wifiLearnOn = visible && activeTrip == null && settings.useStationWifi && wifiTable != null &&
        locationSource.hasPermission()
    LaunchedEffect(wifiLearnOn) {
        if (!wifiLearnOn) return@LaunchedEffect
        while (true) {
            delay(WIFI_LEARN_READ_MILLIS)
            val table = wifiTable ?: continue
            // Só as redes de agora: vindo do túnel, as de 1 min atrás são de outro lugar.
            val seen = withContext(Dispatchers.IO) { wifiReader.metrofor(WifiLearning.SURE_FIX_MAX_AGE_MILLIS / 1000) }
            val fixNow = shownFix
            val sureAt = (homeState as? HomeStation.Nearby)?.takeIf { near ->
                !near.byWifi && fixNow != null && WifiLearning.isSure(
                    near.distanceMeters, fixNow.accuracyMeters,
                    android.os.SystemClock.elapsedRealtime() - fixNow.measuredAtMillis,
                )
            }
            if (sureAt != null) {
                val learnable = seen.filter { it.second >= WifiLearning.MIN_LEVEL_DBM && !table.knows(it.first) }.map { it.first }
                if (learnable.isNotEmpty()) {
                    val station = JourneyPlanner.plainName(sureAt.station.stopName)
                    withContext(Dispatchers.IO) { WifiLearning.observe(context, station, learnable, sure = true) }
                }
            }
        }
    }
    val tripArrival by TripTracker.arrival.collectAsState()
    val tripVoice by TripTracker.voice(context).collectAsState()
    var pendingTrip by remember { mutableStateOf<TripPlan?>(null) }
    var tripMessage by remember { mutableStateOf<String?>(null) }
    val tripPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        val plan = pendingTrip
        pendingTrip = null
        // Notificação negada não impede a viagem: o card na tela continua valendo.
        if (plan != null && locationSource.hasPermission()) {
            TripTracker.start(context, plan)
            stopId = null
            routeId = null
        } else if (plan != null) {
            tripMessage = context.getString(R.string.trip_needs_location)
        }
    }

    // "Alarmes e lembretes": a rotina pede, para o aviso vir no minuto certo.
    var askExactForRoutine by remember { mutableStateOf(false) }

    fun launchTrip(plan: TripPlan) {
        val needed = buildList {
            addAll(LocationSource.PERMISSIONS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        pendingTrip = plan
        tripPermissionLauncher.launch(needed.toTypedArray())
    }

    // Trecho de uma viagem: as estações de [fromId] até [toId] no sentido dado,
    // com o horário de um trem específico em cada uma.
    fun leg(routeId: String, directionId: Int, fromId: String, toId: String, times: Map<String, Int>): List<TripStop>? =
        repo.tripStops(routeId, directionId, fromId, toId, times)

    // Confere a distância até a partida e começa (ou pergunta antes).
    fun confirmAndLaunch(plan: TripPlan) {
        // No toque, uma leitura das redes que o Android já tem (de graça).
        if (atStationByWifi(plan.origin.name) || JourneyPlanner.plainName(plan.origin.name) in readWifiHere()) {
            DevLog.log("trip_wifi_here", "station" to plan.origin.name)
            launchTrip(plan)
            return
        }
        val distance = userDistanceTo(plan.origin.lat, plan.origin.lon)
        when {
            distance != null && distance > settings.tripMaxMeters -> tripMessage = context.getString(
                R.string.trip_too_far, formatKm(distance), plan.origin.name, formatKm(settings.tripMaxMeters.toDouble()),
            )
            distance != null && distance > settings.tripWarnMeters -> farTrip = plan to distance
            else -> launchTrip(plan)
        }
    }

    fun startTrip(
        routeId: String, direction: Direction, origin: Stop, destination: Stop, chosen: ItineraryLeg, placeName: String?,
        /** O escolhido é o que "pode estar atrasado": vale até o limite dele, não só a margem de sempre. */
        delayed: Boolean = false,
    ) {
        val route = repo.route(routeId) ?: return
        val earliest = nowMinutes() - settings.lateBoardingMinutes
        val next = repo.nextTrip(origin.id, routeId, direction.id, earliest)?.second
        // O metrô que a pessoa escolheu; se já passou (tela aberta há tempo), o próximo.
        val accepted = if (delayed) nowMinutes() - settings.delayedTrainMinutes else earliest
        val times = if (chosen.departure >= accepted) repo.current(chosen)?.let { repo.tripTimes(it.tripId, routeId) } else next
        val direct = times
            ?.let { leg(routeId, direction.id, origin.id, destination.id, it) }
            ?.takeIf { it.size >= 2 }
            ?.let { TripPlan(routeId, route.name, direction.headsign, it, settings.alertStationsBefore, placeName = placeName) }
        if (direct == null) {
            tripMessage = context.getString(R.string.trip_no_trip_today)
            return
        }

        // "Sentado pelo terminal": se o terminal do outro sentido está perto,
        // vai até ele e volta no mesmo trem, que lá esvazia. Em qualquer horário
        // (até a 1.78 era só no pico, e em 04/11 ele quis às 15h e não teve a
        // opção); "Direto" vem primeiro na escolha. Ele não é o metrô escolhido (sai
        // no outro sentido): num horário mais à frente, parte dali em diante.
        val from = seatedSearchFrom(earliest, next?.get(origin.id), chosen.departure)
        val seated = run {
            // No atrasado, a pessoa vai nele, ali mesmo: sem ir ao terminal.
            if (delayed || settings.seatedMaxStations <= 0) return@run null
            val back = repo.directions(routeId).firstOrNull { it.id != direction.id } ?: return@run null
            val toTerminal = repo.stops(routeId, back.id).dropWhile { it.id != origin.id }
            val terminal = toTerminal.lastOrNull() ?: return@run null
            if (toTerminal.size - 1 !in 1..settings.seatedMaxStations) return@run null
            val (_, times1) = repo.nextTrip(origin.id, routeId, back.id, from) ?: return@run null
            val going = leg(routeId, back.id, origin.id, terminal.id, times1) ?: return@run null
            val (_, times2) = repo.nextTrip(terminal.id, routeId, direction.id, going.last().scheduled) ?: return@run null
            val returning = leg(routeId, direction.id, terminal.id, destination.id, times2) ?: return@run null
            TripPlan(
                routeId, route.name, direction.headsign, going + returning,
                settings.alertStationsBefore, turnaroundIndex = going.lastIndex, placeName = placeName,
            )
        }
        if (seated == null) confirmAndLaunch(direct) else tripChoice = direct to seated
    }

    // A estação em que a pessoa está agora mesmo: o Wi-Fi visto há pouco ou o GPS colado nela.
    // O que ficou na tela de antes não vale: ela pode ter reaberto o app noutra estação.
    fun stationNow(): Station? {
        val near = homeState as? HomeStation.Nearby ?: return null
        val elapsed = android.os.SystemClock.elapsedRealtime()
        val here = if (near.byWifi) elapsed - homeWifiAt <= VISIT_FRESH_MILLIS
        else near.distanceMeters <= VISIT_MAX_METERS && shownFix?.let { elapsed - it.measuredAtMillis <= VISIT_FRESH_MILLIS } == true
        return near.station.takeIf { here }
    }

    // Segunda olhada (29/12/2026): abriu o app de novo na mesma estação em menos de 20 min,
    // está esperando o metrô. Pergunta uma vez se quer o aviso de descer.
    var alarmQuestion by remember { mutableStateOf<Station?>(null) }
    /** "Onde você vai descer?" aberta, saindo daqui. */
    var alarmTargetsFrom by remember { mutableStateOf<Station?>(null) }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        val previous = StationVisits.last(context, System.currentTimeMillis())
        var looked = false
        while (true) {
            stationNow()?.let { station ->
                val at = System.currentTimeMillis()
                val name = JourneyPlanner.plainName(station.stopName)
                if (!looked) {
                    looked = true
                    val free = TripTracker.active.value == null
                    if (free && SecondLook.asks(previous, name, at, StationVisits.dismissedDay(context), dateOf())) {
                        DevLog.log("second_look", "station" to name, "gap_s" to (at - (previous?.at ?: at)) / 1000)
                        alarmQuestion = station
                    } else if (alarmQuestion?.stopId != station.stopId) {
                        alarmQuestion = null
                    }
                } else if (alarmQuestion?.let { JourneyPlanner.plainName(it.stopName) != name } == true) {
                    // Andou com a pergunta na tela: o aviso sai de onde a pessoa está agora.
                    alarmQuestion = station
                }
                StationVisits.record(context, StationVisit(name, at))
            }
            delay(VISIT_READ_MILLIS)
        }
    }

    // A estação mais perto fica guardada para o widget (quando não há estação
    // fixada nem aberta); grava e redesenha só quando ela muda.
    val nearbyStation = (homeState as? HomeStation.Nearby)?.station
    LaunchedEffect(nearbyStation?.stopId, nearbyStation?.routeId) {
        nearbyStation?.let {
            pinned.setLastNearby(it.stopId, it.routeId)
            StationWidget.update(context)
        }
    }

    // A segunda estação mais próxima, a até 3 km (ganha cartão próprio na tela inicial).
    val otherLines = (homeState as? HomeStation.Nearby)?.others.orEmpty()

    // ------------------------------------------------------ "Sua viagem" ----
    // A tela "Para onde você vai?", aberta da tela inicial (saindo da estação em
    // destaque) ou de uma estação (saindo dela).
    var journeyOpen by remember { mutableStateOf(false) }

    // Wi-Fi das estações para liberar o aviso de descer, só com o Planeje sua viagem
    // aberto e o app na tela: uma busca ao abrir e, enquanto aberto, a leitura (de
    // graça) das redes que o Android já buscou a cada 10 s. Fora dele, nada; o toque
    // em Iniciar lê uma vez ([confirmAndLaunch]).
    LaunchedEffect(visible, journeyOpen, settings.useStationWifi, wifiTable) {
        if (!visible || !journeyOpen || !settings.useStationWifi || wifiTable == null || !locationSource.hasPermission()) {
            wifiHere = emptySet()
            return@LaunchedEffect
        }
        wifiReader.requestScan()
        while (true) {
            val seen = withContext(Dispatchers.IO) { readWifiHere() }
            if (seen != wifiHere) {
                wifiHere = seen
                DevLog.log("wifi_here", "stations" to seen.joinToString(" | "))
            }
            delay(WIFI_HERE_READ_MILLIS)
        }
    }
    var journeyFrom by remember { mutableStateOf<Station?>(null) }
    // Rotinas e avisos da hora de sair: a lista, a rotina sendo criada/mudada
    // (com "nova?") e, ao abrir o app, os avisos remarcados (por garantia).
    val routinesList by LeaveStore.routines(context).collectAsState()
    val leaveAlerts by LeaveStore.alerts(context).collectAsState()
    var routinesOpen by remember { mutableStateOf(false) }
    var routineEditing by remember { mutableStateOf<Pair<Routine, Boolean>?>(null) }
    // Toque no widget ou no aviso de uma partida: abre a tela da estação, por cima do que estiver aberto.
    LaunchedEffect(widgetRequest) {
        widgetRequest?.let { (stop, route) ->
            openDirectionId = null
            journeyOpen = false
            routinesOpen = false
            routineEditing = null
            showSettings = false
            fineSettingsOpen = false
            showAbout = false
            fareGuideOpen = false
            sourcesOpen = false
            specialDaysOpen = false
            weekOpen = false
            passatemposOpen = false
            tourOpen = false
            accessOpen = false
            profileOpen = false
            profileQuestions = false
            firstTour = false
            styleOpen = false
            orderOpen = false
            routeId = route
            stopId = stop
            OpenStationRequest.value = null
        }
    }
    // Destino já escolhido (linha, estação), quando vem do aviso da hora de sair.
    var journeyDest by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Vindo de uma viagem recente para um lugar ("Rodoviária"): o nome dele.
    var journeyLandmark by remember { mutableStateOf<String?>(null) }
    val journeyRequest by JourneyRequest.collectAsState()
    LaunchedEffect(journeyRequest) {
        journeyRequest?.let { (originStop, originRoute, destStop, destRoute) ->
            journeyFrom = repo.station(originStop, originRoute)
            journeyDest = destRoute to destStop
            stopId = null
            routeId = null
            // As telas que ficam na frente do roteiro saem do caminho.
            routinesOpen = false
            routineEditing = null
            showSettings = false
            fineSettingsOpen = false
            showAbout = false
            fareGuideOpen = false
            sourcesOpen = false
            specialDaysOpen = false
            weekOpen = false
            passatemposOpen = false
            tourOpen = false
            accessOpen = false
            profileOpen = false
            profileQuestions = false
            firstTour = false
            styleOpen = false
            orderOpen = false
            journeyOpen = true
            JourneyRequest.value = null
        }
    }
    val specialDayRequest by SpecialDayRequest.collectAsState()
    LaunchedEffect(specialDayRequest) {
        specialDayRequest?.let { day ->
            // Só o que fica na frente da lista; a estação ou a viagem aberta volta ao fechar.
            showSettings = false
            fineSettingsOpen = false
            weekOpen = false
            passatemposOpen = false
            profileOpen = false
            profileQuestions = false
            firstTour = false
            styleOpen = false
            orderOpen = false
            openSpecialDays(day)
            SpecialDayRequest.value = null
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { LeaveScheduler.rescheduleAll(context) } }

    fun saveRoutine(routine: Routine) {
        // Mudou a rotina: o aviso já calculado para hoje é refeito.
        LeaveScheduler.cancelRoutine(context, routine)
        LeaveStore.putRoutine(context, routine)
        LeaveScheduler.planNext(context, routine)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (routine.enabled && !LeaveScheduler.canExact(context)) askExactForRoutine = true
    }

    val router = remember(repo, settings) {
        Router(repo.timetable, repo.transferLinks()) { link, arrival -> transferMinutes(link.baseMinutes, arrival, settings) }
    }
    val stoppedRoutes = remember(repo, today) {
        repo.routes().filter { Regras.current.stopped(today, it.name) }.map { it.id }.toSet()
    }

    // Domingo sem operação anunciada: sem aviso de descer e sem roteiro (nenhum horário
    // na tela), só o aviso com a hora em que o metrô volta na segunda.
    // [repo] é refeito quando chega um aviso novo, que pode dizer que hoje tem metrô.
    val sundayOff = remember(now, today, repo) { isSundayWithoutService() }
    val stoppedTomorrow = remember(repo, today) {
        repo.routes().filter { Regras.current.stopped(ScheduleStore.tomorrow(), it.name) }.map { it.id }.toSet()
    }

    // Minutos a pé da pessoa até a estação (0 sem localização, ou já nela).
    // Longe da estação (além do limite de caminhada), a pessoa está planejando, não
    // indo agora a pé: a caminhada não conta (de casa, a 10 km, daria 2 h a pé).
    fun walkTo(station: Station): Int =
        userDistanceTo(station.lat, station.lon)?.takeIf { it <= settings.walkToStationMeters }
            ?.let { ceil(it / WALK_METERS_PER_MINUTE).toInt() }
            ?.takeIf { it > ORIGIN_WALK_FREE_MINUTES } ?: 0

    // Da estação até um lugar procurado, no passo da pessoa (Configurações > Como você se desloca).
    fun landmarkWalkMinutes(landmark: Landmark): Int =
        landmark.walkMinutes(Regras.current.mobilityFactors[settings.mobility.key] ?: settings.mobility.defaultFactor)

    // As linhas da lista de destinos: as que se alcançam da origem (com o caminho)
    // ou, sem origem, todas. A estação onde se chega a pé numa integração não é
    // destino: ali a pessoa ainda nem embarcou.
    fun journeyLines(origin: Station?): List<JourneyLine> {
        val stopped = if (sundayOff) stoppedTomorrow else stoppedRoutes
        return repo.routes().mapNotNull { route ->
            val via = origin?.let { router.via(it.routeId, route.id) ?: return@mapNotNull null }
            val arrivalStop = via?.lastOrNull()?.toStop
            // Linha fora da grade de hoje (o VLT Aeroporto, no sábado) também é destino: o roteiro
            // fica para o próximo dia com metrô.
            val stops = repo.lineStopsAnyDay(route.id)
                .filter { it.id != arrivalStop && !(route.id == origin?.routeId && it.id == origin.stopId) }
            if (stops.isEmpty()) return@mapNotNull null
            JourneyLine(route.id, route.name, route.colorHex,
                via?.map { JourneyPlanner.plainName(repo.stop(it.fromStop)?.name.orEmpty()) }, stops,
                route.id in stopped || (!sundayOff && repo.offToday(route.id)))
        }
    }

    // De onde a pessoa sai agora: com a caminhada até a estação, ou já nela.
    fun leaveNow(origin: Station): Int = walkTo(origin).let { if (it > 0) nowMinutes() + it else nowMinutes() - settings.lateBoardingMinutes }

    fun routeView(
        itinerary: Itinerary, walk: Int = 0, dayOfWeek: Int = nowDayOfWeek(), tomorrow: Boolean = false,
        /** A grade de outro dia ([ScheduleRepository.nextServiceDay]): os horários vêm dela. */
        dayDb: android.database.sqlite.SQLiteDatabase? = null,
    ): RouteView {
        fun stopName(id: String) = JourneyPlanner.plainName(repo.stop(id)?.name ?: id)
        fun headsign(routeId: String, direction: Int) = repo.headsignAnyDay(routeId, direction)
        val legs = itinerary.legs.map { leg ->
            val route = repo.route(leg.routeId)
            LegView(route?.name.orEmpty(), route?.colorHex.orEmpty(), headsign(leg.routeId, leg.directionId),
                stopName(leg.fromStop), stopName(leg.toStop), leg.departure, leg.arrival,
                stations = repo.tripStops(leg.routeId, leg.directionId, leg.fromStop, leg.toStop,
                    dayDb?.let { repo.tripTimesIn(it, leg.tripId, leg.routeId) } ?: repo.tripTimes(leg.tripId, leg.routeId, tomorrow)).orEmpty().map { LegStation(it.name, it.scheduled) })
        }
        val transfers = itinerary.transfers.map { t ->
            TransferView(stopName(t.link.fromStop), t.needMinutes, t.tight, t.nextDeparture,
                // A regra de passagem usa o nome da grade, com o sufixo.
                transferRule(repo.stop(t.link.fromStop)?.name.orEmpty(), repo.stop(t.link.toStop)?.name.orEmpty()).fare)
        }
        // Com bicicleta, confere a regra de bike no embarque de cada trecho.
        val warnings = if (settings.mobility != Mobility.BIKE) emptyList() else legs.mapNotNull { leg ->
            val rule = bikeRuleFor(leg.fromName, leg.routeName)
            when {
                rule == null -> context.getString(R.string.route_bike_no_line, leg.routeName)
                !bikeBoarding(rule, dayOfWeek, leg.departure).allowed ->
                    context.getString(R.string.route_bike_not_now, leg.routeName, formatTime(leg.departure))
                else -> null
            }
        }.distinct()
        val walkNote = if (walk > 0) listOf(context.getString(R.string.route_walk_to_origin, legs.first().fromName, walk)) else emptyList()
        // Com cadeira de rodas, como se chega à plataforma onde se embarca, troca de linha e desce.
        val access = if (settings.mobility != Mobility.WHEELCHAIR) emptyList() else
            (listOf(itinerary.legs.first().fromStop) + itinerary.transfers.flatMap { listOf(it.link.fromStop, it.link.toStop) } +
                itinerary.legs.last().toStop).distinct().mapNotNull { id ->
                repo.stop(id)?.let { stop -> JourneyPlanner.plainName(stop.name) to Regras.current.station(stop.id, stop.name)?.access }
            }
        val accessWarnings = access.mapNotNull { (name, a) ->
            when (a?.way) {
                null -> context.getString(R.string.route_access_unknown, name)
                AccessWay.LIFT -> context.getString(R.string.route_access_lift, name)
                AccessWay.STAIRS_ONLY -> context.getString(R.string.route_access_stairs, name)
                else -> null
            }
        }.distinct()
        // Uma linha por estação: na integração, vale a primeira das duas plataformas de mesmo nome.
        val accessNote = access.distinctBy { it.first }.mapNotNull { (name, a) ->
            a?.let { accessSummary(context, it) }?.let { "$name: " + it.replaceFirstChar { c -> c.lowercase() } }
        }.distinct().takeIf { it.isNotEmpty() }?.let { listOf("♿ " + it.joinToString(" · ")) }.orEmpty()
        return RouteView(itinerary, legs, transfers, walkNote + warnings + accessWarnings, accessNote)
    }

    // Os roteiros de [origin] até [target]: saindo agora ([from] null) ou no horário
    // escolhido; num domingo sem metrô, nenhum: só o aviso de quando o metrô volta.
    // Na estação de partida, o metrô que já devia ter saído, mas pode ter atrasado
    // e ainda estar lá (11/11, Carlito: o das 15:14 atrasou e sumiu da lista).
    // Só o de há mais que a margem de sempre e até [AppSettings.delayedTrainMinutes].
    fun delayedOption(origin: Station, start: RoutePoint, target: RoutePoint, leave: Int, plans: List<Itinerary>): Itinerary? {
        if (settings.delayedTrainMinutes <= 0) return null
        val distance = userDistanceTo(origin.lat, origin.lon) ?: return null
        if (ceil(distance / WALK_METERS_PER_MINUTE) > ORIGIN_WALK_FREE_MINUTES) return null
        val now = nowMinutes()
        return router.plan(start, target, now - settings.delayedTrainMinutes, 1, stoppedRoutes).firstOrNull()
            ?.takeIf { late -> late.departure < leave && late.departure < now && plans.none { it.departure == late.departure } }
    }

    fun planJourney(
        origin: Station, target: RoutePoint, from: Int?, tomorrow: Boolean = false,
        /** Em "Planeje sua viagem": oferecer também o metrô que pode estar atrasado. */
        withDelayed: Boolean = false,
    ): JourneyResult {
        val start = RoutePoint(origin.routeId, origin.stopId)
        val name = JourneyPlanner.plainName(repo.stop(target.stopId)?.name.orEmpty())
        if (tomorrow) {
            // O próximo dia com metrô nesta viagem: amanhã, ou depois de domingo e dos dias
            // em que o aviso para uma das linhas (no Natal, o sábado).
            fun notice(title: String, text: String, link: String? = null) =
                JourneyResult(emptyList(), monday = false, message = null, notice = TomorrowNotice(title, text, link))
            // "no sábado (26/12)" → "No sábado (26/12)" / "sábado (26/12)".
            fun dayName(date: String) = returnDayLabel(date)
            val day = repo.nextServiceDay(setOf(origin.routeId, target.routeId))
            val f = when (day) {
                is ServiceDay.Special -> return if (day.ahead == 1)
                    notice(context.getString(R.string.journey_tomorrow_special_title), context.getString(R.string.journey_tomorrow_special_text), day.link)
                    else notice(context.getString(R.string.journey_later_special_title, dayName(day.date).replaceFirstChar { it.uppercase() }),
                        context.getString(R.string.journey_tomorrow_special_text), day.link)
                is ServiceDay.Unknown -> return if (day.ahead == 1)
                    notice(context.getString(R.string.journey_tomorrow_unknown_title), context.getString(R.string.journey_tomorrow_unknown_text))
                    else notice(context.getString(R.string.journey_later_unknown_title, dayName(day.date).substringAfter(' ')),
                        context.getString(R.string.journey_later_unknown_text))
                ServiceDay.None -> return notice(context.getString(R.string.journey_none_week_title), context.getString(R.string.journey_none_week_text))
                is ServiceDay.Forecast -> day
            }
            val router = Router(f.timetable, repo.transferLinks()) { link, arrival -> transferMinutes(link.baseMinutes, arrival, settings) }
            val stoppedThen = repo.routes().filter { Regras.current.stopped(f.date, it.name) }.map { it.id }.toSet()
            val plans = router.plan(start, target, from ?: 0, 4, stoppedThen)
            val last = if (plans.isNotEmpty()) null else router.lastDeparture(start, target, stoppedThen)
            val message = when {
                plans.isNotEmpty() -> null
                f.ahead == 1 -> last?.let { context.getString(R.string.journey_none_tomorrow_after, name, formatTime(it)) }
                    ?: context.getString(R.string.journey_none_tomorrow, name)
                else -> last?.let { context.getString(R.string.journey_none_later_after, name, formatTime(it), dayName(f.date)) }
                    ?: context.getString(R.string.journey_none_later, name, dayName(f.date).replaceFirstChar { it.uppercase() })
            }
            // Calendar.DAY_OF_WEEK vai de 1 (domingo) a 7 (sábado).
            val dayOfWeek = (nowDayOfWeek() - 1 + f.ahead) % 7 + 1
            return JourneyResult(plans.map { routeView(it, dayOfWeek = dayOfWeek, tomorrow = f.ahead == 1, dayDb = f.db) },
                monday = false, message, forecast = true)
        }
        if (sundayOff) {
            return JourneyResult(emptyList(), monday = true, sundayOffText(context, repo.mondayReturn(origin.stopId, origin.routeId)))
        }
        // Uma das linhas sem metrô hoje (aviso do Metrofor, ou sem viagem na grade do dia):
        // só quando ela volta; o botão do outro dia já planeja para lá.
        listOf(origin.routeId to origin.stopId, target.routeId to target.stopId).firstOrNull { (route, _) ->
            route in stoppedRoutes || repo.offToday(route)
        }?.let { (route, stop) ->
            return JourneyResult(emptyList(), monday = true,
                stopReturnText(context, repo.stopReturn(stop, route), announced = route in stoppedRoutes))
        }
        val walk = if (from == null) walkTo(origin) else 0
        val leave = from ?: leaveNow(origin)
        val plans = router.plan(start, target, leave, 4, stoppedRoutes)
        val delayed = if (from == null && withDelayed) delayedOption(origin, start, target, leave, plans) else null
        val options = listOfNotNull(delayed?.let { routeView(it, walk = walk).copy(maybeDelayed = true) }) +
            plans.map { routeView(it, walk = walk) }
        val message = if (options.isNotEmpty()) null else router.lastDeparture(start, target, stoppedRoutes)
            ?.let { context.getString(R.string.route_none_after, name, formatTime(it)) }
            ?: context.getString(R.string.route_none_today, name)
        return JourneyResult(options, monday = false, message)
    }

    // A chegada de quem sai agora, em cada estação da lista ("linha:estação").
    fun journeyArrivals(origin: Station): Map<String, Int> {
        if (sundayOff) return emptyMap()
        val start = RoutePoint(origin.routeId, origin.stopId)
        val from = leaveNow(origin)
        return journeyLines(origin).filterNot { it.stopped }.flatMap { line ->
            line.stops.mapNotNull { stop ->
                router.plan(start, RoutePoint(line.routeId, stop.id), from, 1, stoppedRoutes).firstOrNull()
                    ?.let { "${line.routeId}:${stop.id}" to it.arrival }
            }
        }.toMap()
    }

    // ----------------------------------------------------- Casa e Trabalho ----
    // Atalhos debaixo de "Para onde você vai?": a estação guardada, a chegada de
    // quem sai agora da estação em destaque, ou "você está aqui".
    val places by Places.all(context).collectAsState()
    var pickingStation by rememberSaveable { mutableStateOf(false) }
    var placeEditing by remember { mutableStateOf<Place?>(null) }
    val commute by CommuteStore.flow(context).collectAsState()
    val commuteKind = commute?.kind ?: CommuteKind.WORK
    var commuteOpen by remember { mutableStateOf(false) }
    fun placeName(saved: Pair<String, String>) = repo.stop(saved.first)?.name?.let(JourneyPlanner::plainName)
    val placeOrigin = homeState.station
    val placeShortcuts by produceState(emptyList<PlaceShortcut>(), places, placeOrigin, now, sundayOff, stoppedRoutes) {
        value = withContext(Dispatchers.IO) {
            Place.entries.map { place ->
                val saved = places?.get(place)
                val name = saved?.let(::placeName)
                val here = name != null && placeOrigin != null && JourneyPlanner.plainName(placeOrigin.stopName) == name
                val arrival = if (saved == null || name == null || here || placeOrigin == null || sundayOff) null else
                    router.plan(RoutePoint(placeOrigin.routeId, placeOrigin.stopId), RoutePoint(saved.second, saved.first),
                        leaveNow(placeOrigin), 1, stoppedRoutes).firstOrNull()?.arrival
                PlaceShortcut(place, name,
                    when {
                        here -> context.getString(R.string.place_here)
                        arrival != null -> context.getString(R.string.dest_arrives, formatTime(arrival))
                        else -> null
                    },
                    here)
            }
        }
    }

    // Sua ida e volta: com as duas estações e os dois horários, o bloco do alto da
    // tela inicial mostra o sentido de agora e qual metrô pegar. ⇄ vale enquanto o
    // app continuar achando o mesmo sentido: quando ele muda, a inversão acaba.
    var commuteFlippedFrom by remember { mutableStateOf<Place?>(null) }
    val commuteReady = places?.get(Place.HOME) != null && places?.get(Place.WORK) != null &&
        commute?.arriveBy != null && commute?.leaveAt != null
    val commuteView by produceState<CommuteView?>(null, places, commute, commuteFlippedFrom, homeState, now, sundayOff, stoppedRoutes) {
        value = withContext(Dispatchers.IO) {
            val schedule = commute ?: return@withContext null
            val arriveBy = schedule.arriveBy ?: return@withContext null
            val leaveAt = schedule.leaveAt ?: return@withContext null
            val homeStation = places?.get(Place.HOME)?.let { repo.station(it.first, it.second) } ?: return@withContext null
            val workStation = places?.get(Place.WORK)?.let { repo.station(it.first, it.second) } ?: return@withContext null
            val nearMeters = settings.walkToStationMeters.toDouble()
            val toHome = userDistanceTo(homeStation.lat, homeStation.lon)
            val toWork = userDistanceTo(workStation.lat, workStation.lon)
            val automatic = commuteDestination(now, arriveBy, leaveAt, toHome, toWork, nearMeters)
            val flipped = commuteFlippedFrom == automatic
            val destination = if (flipped) { if (automatic == Place.HOME) Place.WORK else Place.HOME } else automatic
            val target = if (destination == Place.HOME) homeStation else workStation
            // Longe das duas, sai da estação mais perto, como o atalho sempre fez.
            val farFromBoth = toHome != null && toWork != null && minOf(toHome, toWork) > nearMeters
            val nearest = (homeState as? HomeStation.Nearby)?.station
            val origin = when {
                // A não ser que a mais perto seja o próprio destino: daria "Casa → Casa".
                !flipped && farFromBoth && nearest != null && !isSameStation(nearest.stopId, target.stopId, repo.transferLinks()) -> nearest
                destination == Place.HOME -> workStation
                else -> homeStation
            }
            val point = RoutePoint(target.routeId, target.stopId)
            val hour = when {
                flipped || nowDayOfWeek() !in schedule.days -> null
                destination == Place.WORK -> arriveBy
                else -> leaveAt
            }
            val options = if (sundayOff) emptyList() else
                router.plan(RoutePoint(origin.routeId, origin.stopId), point, leaveNow(origin), Int.MAX_VALUE, stoppedRoutes)
            val pick = pickCommute(options, destination == Place.WORK, hour, now)
            CommuteView(
                destination = destination,
                automatic = automatic,
                kind = schedule.kind,
                origin = origin,
                originName = JourneyPlanner.plainName(origin.stopName),
                destinationName = JourneyPlanner.plainName(target.stopName),
                destinationRoute = target.routeId,
                destinationStop = target.stopId,
                lineColors = pick?.main?.legs?.mapNotNull { repo.route(it.routeId)?.colorHex }?.distinct()
                    ?: listOf(origin.routeColor),
                pick = pick,
                route = pick?.let { routeView(it.main, walk = walkTo(origin)) },
                message = if (pick != null) null else planJourney(origin, point, null).message,
                target = hour,
                vehicle = repo.route(origin.routeId)?.let { vehicleName(it.name) }.orEmpty(),
            )
        }
    }

    // Estação guardada fora da grade do dia: sem o bloco, voltam os atalhos. Começa
    // falso para os atalhos não piscarem enquanto o bloco é calculado.
    val commuteMissing by produceState(false, repo, places) {
        value = withContext(Dispatchers.IO) {
            listOf(Place.HOME, Place.WORK).any { place -> places?.get(place)?.let { repo.station(it.first, it.second) } == null }
        }
    }

    // As últimas viagens vistas em "Planeje sua viagem" (até 3), sem repetir Casa ou
    // Trabalho saindo da estação de agora, que já têm atalho.
    val recentTrips by RecentTrips.all(context).collectAsState()
    fun recentRow(t: RecentTrip): RecentRow? {
        val from = repo.stop(t.originStop)?.name ?: return null
        val to = repo.stop(t.destStop)?.name ?: return null
        val a = repo.route(t.originRoute) ?: return null
        val b = repo.route(t.destRoute) ?: return null
        return RecentRow(
            trip = t,
            title = "${JourneyPlanner.plainName(from)} → ${t.landmark ?: JourneyPlanner.plainName(to)}",
            destination = t.landmark ?: JourneyPlanner.plainName(to),
            lines = listOf(a.name to a.colorHex) + if (b.id != a.id) listOf(b.name to b.colorHex) else emptyList(),
            walk = t.landmark != null,
        )
    }

    val recentRows = remember(recentTrips, places, homeState.station) {
        val here = homeState.station
        recentTrips.orEmpty().filterNot { t ->
            here != null && t.landmark == null && t.originStop == here.stopId && t.originRoute == here.routeId &&
                places?.values?.any { it.first == t.destStop && it.second == t.destRoute } == true
        }.mapNotNull(::recentRow)
    }

    // O roteiro de quem sai agora; sem metrô hoje, nada.
    fun recentPlanOf(t: RecentTrip, onlyAhead: Boolean = false): Itinerary? {
        val origin = repo.station(t.originStop, t.originRoute) ?: return null
        // A tela inicial não sugere metrô que já saiu; o planejamento dá uma tolerância.
        val from = if (onlyAhead) maxOf(leaveNow(origin), nowMinutes()) else null
        return planJourney(origin, RoutePoint(t.destRoute, t.destStop), from).options.firstOrNull()?.itinerary
    }

    /** Os destinos prováveis do aviso saindo de [origin]: Trabalho, Casa e as viagens recentes dali. */
    fun alarmTargets(origin: Station): List<AlarmTarget> {
        val links = repo.transferLinks()
        val saved = listOf(Place.WORK, Place.HOME).mapNotNull { p -> places?.get(p)?.let { (stop, route) -> p to RoutePoint(route, stop) } }
        val recents = recentTrips.orEmpty().filter { isSameStation(it.originStop, origin.stopId, links) }
            .map { null to RoutePoint(it.destRoute, it.destStop) }
        // Parangaba é uma estação de cada linha: sai da que fica na linha do destino.
        val name = JourneyPlanner.plainName(origin.stopName)
        val here = repo.stations().filter { JourneyPlanner.plainName(it.stopName) == name && isSameStation(it.stopId, origin.stopId, links) }
        return (saved + recents)
            .filterNot { (_, point) -> isSameStation(point.stopId, origin.stopId, links) }
            .distinctBy { (_, point) -> point.stopId }
            .mapNotNull { (place, point) ->
                val start = here.firstOrNull { it.routeId == point.routeId } ?: origin
                planJourney(start, point, null).options.firstOrNull()?.let { AlarmTarget(start, it, place) }
            }
            .take(ALARM_TARGETS_MAX)
    }

    // Saída e chegada de quem sai agora.
    fun recentTimesOf(t: RecentTrip, known: Itinerary? = recentPlanOf(t)): Pair<Int, Int>? {
        val plan = known ?: return null
        val walk = t.landmark?.let { name -> Regras.current.landmarks.firstOrNull { it.name == name } }
            ?.let(::landmarkWalkMinutes) ?: 0
        return plan.departure to plan.arrival + walk
    }
    // Saída e chegada de quem sai agora, em cada recente, calculadas fora da tela.
    val recentTimes by produceState(emptyMap<RecentTrip, Pair<Int, Int>>(), recentRows, now, sundayOff, stoppedRoutes) {
        value = withContext(Dispatchers.IO) {
            recentRows.mapNotNull { row -> recentTimesOf(row.trip)?.let { row.trip to it } }.toMap()
        }
    }

    fun openRecent(trip: RecentTrip) {
        journeyFrom = repo.station(trip.originStop, trip.originRoute) ?: return
        journeyDest = trip.destRoute to trip.destStop
        journeyLandmark = trip.landmark
        journeyOpen = true
    }

    fun openPlace(place: Place) {
        val saved = places?.get(place) ?: return
        journeyLandmark = null
        journeyFrom = homeState.station
        // Já na estação do lugar: abre a lista, para escolher outro destino.
        journeyDest = (saved.second to saved.first).takeUnless { placeShortcuts.firstOrNull { it.place == place }?.here == true }
        journeyOpen = true
    }

    // O roteiro vira viagem. Num trecho só, pelo caminho de sempre (que oferece ir
    // sentado pelo terminal); com integração, o roteiro inteiro, trecho a trecho.
    fun startJourney(origin: Station, view: RouteView, placeName: String?) {
        journeyOpen = false
        val legs = view.itinerary.legs
        val single = legs.singleOrNull()
        val direction = single?.let { leg -> repo.directions(leg.routeId).firstOrNull { it.id == leg.directionId } }
        val destination = single?.let { repo.stop(it.toStop) }
        if (single != null && direction != null && destination != null) {
            // A estação do roteiro, e não a que a pessoa escolheu: Parangaba é uma em cada linha, e o GPS
            // às vezes dá a da Nordeste para quem vai pela Sul (30/12/2026: "Não há mais viagens hoje").
            val boarding = repo.stop(single.fromStop) ?: Stop(origin.stopId, origin.stopName, seq = 0)
            startTrip(single.routeId, direction, boarding, destination, single, placeName,
                delayed = view.maybeDelayed)
            return
        }
        val plan = JourneyPlanner.plan(repo, view.itinerary, settings, simulated = false)?.copy(placeName = placeName)
        if (plan == null) {
            tripMessage = context.getString(R.string.trip_no_trip_today)
            return
        }
        confirmAndLaunch(plan)
    }

    tripChoice?.let { (direct, seated) ->
        TripChoiceDialog(
            direct = direct,
            seated = seated,
            onPick = { plan ->
                tripChoice = null
                confirmAndLaunch(plan)
            },
            onDismiss = { tripChoice = null },
        )
    }

    farTrip?.let { (plan, distance) ->
        AlertDialog(
            onDismissRequest = { farTrip = null },
            title = { Text(stringResource(R.string.trip_far_title)) },
            text = { Text(stringResource(R.string.trip_far_warning, formatKm(distance), plan.origin.name)) },
            // Simular: só pela tabela, marcado "Simulação" (os trechos seguintes de um roteiro
            // também). Esperar o GPS: a viagem de verdade, que começa quando ele achar a pessoa.
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        farTrip = null
                        launchTrip(plan.copy(simulated = true))
                    }) { Text(stringResource(R.string.trip_far_simulate)) }
                    TextButton(onClick = {
                        farTrip = null
                        launchTrip(plan)
                    }) { Text(stringResource(R.string.trip_far_wait)) }
                    TextButton(onClick = { farTrip = null }) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
    }

    tripMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { tripMessage = null },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { tripMessage = null }) { Text("OK") } },
        )
    }

    // (linha, estação) onde dá para trocar de linha, para o "via" de cada sentido.
    val transferStops = remember(repo) { repo.transferLinks().map { it.fromRoute to it.fromStop }.toSet() }

    fun departuresAt(station: Station): List<HomeDeparture> =
        repo.boardingDirections(station.stopId, station.routeId).map { direction ->
            val departure = nextDepartures(
                repo.departures(station.stopId, station.routeId, direction.id),
                now,
                count = 1,
                tomorrow = repo.departuresTomorrow(station.stopId, station.routeId, direction.id),
            ).firstOrNull()
            val stops = repo.stops(station.routeId, direction.id)
            HomeDeparture(
                headsign = direction.headsign,
                directionId = direction.id,
                departure = departure,
                dayEnd = if (departure == null) repo.dayEnd(station.stopId, station.routeId, direction.id) else null,
                published = direction.published,
                via = viaStation(stops.drop(stops.indexOfFirst { it.id == station.stopId } + 1)) { (station.routeId to it.id) in transferStops }
                    ?.let { JourneyPlanner.plainName(it.name) },
            )
        }

    val homeDepartures = remember(repo, homeState, now) {
        homeState.station?.let(::departuresAt).orEmpty()
    }
    val otherDepartures = remember(repo, homeState, now) {
        otherLines.map { (station, _) -> departuresAt(station) }
    }

    // Com GPS, o Bicicletar mais perto da pessoa; com estação fixada, o da estação.
    val homeBike = remember(homeState, bikeStations, settings) {
        when (val state = homeState) {
            is HomeStation.Nearby -> bikeStations
                .nearestBikeTo(state.userLat, state.userLon, settings.bikeNearYouMeters.toDouble())
                ?.let { (bike, distance) -> NearbyBike(bike, distance) }
                ?.let { HomeBike(it, fromYou = true) }

            is HomeStation.Pinned -> bikeStations
                .nearestBikeTo(state.station.lat, state.station.lon, settings.bikeNearStationMeters.toDouble())
                ?.let { (bike, distance) -> NearbyBike(bike, distance) }
                ?.let { HomeBike(it, fromYou = false) }

            else -> null
        }
    }

    fun openStation(station: Station) {
        openDirectionId = null
        routeId = station.routeId
        stopId = station.stopId
    }

    if (askExactForRoutine) {
        AlertDialog(
            onDismissRequest = { askExactForRoutine = false },
            title = { Text(stringResource(R.string.leave_exact_title)) },
            text = { Text(stringResource(R.string.leave_exact_text)) },
            confirmButton = {
                TextButton(onClick = {
                    askExactForRoutine = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                            )
                        }
                    }
                }) { Text(stringResource(R.string.leave_exact_allow)) }
            },
            dismissButton = { TextButton(onClick = { askExactForRoutine = false }) { Text(stringResource(R.string.leave_exact_later)) } },
        )
    }

    placeEditing?.let { place ->
        StationPickerDialog(
            stations = remember(repo) { repo.stations() },
            title = stringResource(
                when {
                    place == Place.HOME -> R.string.place_pick_home
                    commuteKind == CommuteKind.SCHOOL -> R.string.place_pick_school
                    else -> R.string.place_pick_work
                },
            ),
            note = stringResource(R.string.place_pick_note),
            onPick = {
                Places.set(context, place, it.stopId to it.routeId)
                placeEditing = null
            },
            onDismiss = { placeEditing = null },
            onNone = if (places?.get(place) == null) null else ({
                Places.set(context, place, null)
                placeEditing = null
            }),
        )
    }

    if (pickingStation) {
        StationPickerDialog(
            stations = remember(repo) { repo.stations() },
            title = stringResource(R.string.home_pick_title),
            note = stringResource(R.string.home_pick_note),
            onPick = {
                pinned.set(it.stopId, it.routeId)
                StationWidget.update(context)
                pickingStation = false
                refreshHome()
            },
            onDismiss = { pickingStation = false },
        )
    }

    // ------------------------------------------------- blocos da tela inicial --
    /** A localização no lugar da estação escolhida à mão (que só sai se ela for liberada). */
    fun useLocation() {
        if (locationSource.hasPermission()) {
            pinned.clear()
            scope.launch { locate("tap") }
        } else {
            permissionLauncher.launch(LocationSource.PERMISSIONS)
        }
    }

    // As linhas da pessoa: das estações perto (ou da escolhida), de Casa e de Trabalho.
    // Longe de tudo, null (aviso inteiro): num dia sem VLT, a grade pode vir sem as estações
    // de Sobral e do Cariri, e a mais perto de quem está lá seria uma de Fortaleza.
    val myLines = if (((homeState as? HomeStation.Nearby)?.distanceMeters ?: 0.0) > FAR_FROM_RAILS_METERS) null
    else remember(repo, homeState, places) {
        (listOfNotNull(homeState.station) + otherLines.map { it.first } +
            places.orEmpty().values.mapNotNull { (stop, route) -> repo.station(stop, route) })
            .map { it.routeName }.toSet()
    }

    // Cada bloco na ordem que a pessoa escolheu (padrão: avisos, Trabalho e Casa,
    // as duas estações, rotinas, Bicicletar).
    val trip = activeTrip
    // Terminada a viagem, volta-se ao Início, seja de onde ela tenha começado.
    LaunchedEffect(trip != null) { if (trip != null) homeTab = HomeTab.HOME }
    // A última viagem saiu da tela inicial (03/12): as recentes ficam em Planeje sua viagem.
    fun homeBlocks(layout: HomeLayout): List<HomeBlock> = layout.homeOrder.filter { b ->
        layout.shows(b) && when (b) {
            HomeBlock.PLACES -> true
            HomeBlock.STATIONS, HomeBlock.SEARCH -> true
            HomeBlock.ROUTINES -> !routinesList.isNullOrEmpty()
            HomeBlock.NOTICES -> notices.isNotEmpty() || shownNews.isNotEmpty()
            HomeBlock.BIKE -> homeBike != null
            HomeBlock.LINES -> false
        }
    }

    // A aba "Planeje sua viagem": "Para onde você vai?", Trabalho e Casa. Sempre,
    // como na lite: no padrão eles não estão na tela inicial, e aqui dá para definir.
    val routeBlocks = listOf(HomeBlock.SEARCH, HomeBlock.PLACES)

    val homeSnackbar = remember { SnackbarHostState() }

    /** Grava a tela inicial sem o que a pessoa escondeu e mostra o aviso com "Desfazer". */
    fun hideFromHome(message: String, hidden: HomeLayout, restore: (HomeLayout) -> HomeLayout) {
        HomeLayoutStore.save(context, hidden)
        scope.launch {
            homeSnackbar.currentSnackbarData?.dismiss()
            val result = homeSnackbar.showSnackbar(message, context.getString(R.string.order_undo), duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) {
                HomeLayoutStore.save(context, restore(HomeLayoutStore.flow(context).value ?: hidden))
            }
        }
    }

    @Composable
    fun HomeBlockContent(block: HomeBlock, layout: HomeLayout, inRoutes: Boolean = false) {
        when (block) {
            HomeBlock.PLACES -> Column {
                val view = commuteView
                // Na tela inicial, Casa e Trabalho podem ficar recolhidos numa linha
                // "Mostrar" (como o saldo dos bancos); a escolha fica guardada.
                if (!inRoutes) {
                    val first = stringResource(placeLabel(Place.HOME, commuteKind))
                    val second = stringResource(placeLabel(Place.WORK, commuteKind))
                    val collapsed = layout.placesCollapsed
                    CollapseToggle(
                        title = if (collapsed) {
                            placeEmoji(Place.HOME, commuteKind) + " " + placeEmoji(Place.WORK, commuteKind) + "  " +
                                stringResource(R.string.home_places_collapsed, first, second)
                        } else stringResource(R.string.home_places_title),
                        collapsed = collapsed,
                        onToggle = { HomeLayoutStore.save(context, layout.copy(placesCollapsed = !collapsed)) },
                        modifier = Modifier.padding(bottom = if (collapsed) 0.dp else 4.dp),
                    )
                    if (collapsed) return@Column
                }
                when {
                    !inRoutes && commuteReady && !commuteMissing -> view?.let {
                        CommuteCard(
                            view = it,
                            now = now,
                            canStart = !sundayOff && tripAllowedFrom(it.origin.stopName, it.origin.lat, it.origin.lon),
                            onOpen = {
                                journeyLandmark = null
                                journeyFrom = it.origin
                                journeyDest = it.destinationRoute to it.destinationStop
                                journeyOpen = true
                            },
                            onFlip = { commuteFlippedFrom = if (commuteFlippedFrom == it.automatic) null else it.automatic },
                            onStart = { it.route?.let { route -> startJourney(it.origin, route, null) } },
                        )
                    }
                    else -> PlaceShortcuts(
                        shortcuts = placeShortcuts,
                        kind = commuteKind,
                        onOpen = ::openPlace,
                        onEdit = { placeEditing = it },
                    )
                }
            }

            HomeBlock.STATIONS -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Com os avisos escondidos, o de hoje continua: os horários do dia são outros.
                if (!layout.shows(HomeBlock.NOTICES)) MetroforNotices(notices.filter { it.isToday }, ::openSpecialDays, myLines = myLines)
                val extras = HomeCardExtras(
                    bike = layout.bikeRule,
                    halfFare = layout.halfFare,
                    access = layout.access,
                    onOpenFareGuide = { fareGuideOpen = true },
                    onHideBikeRule = { line ->
                        hideFromHome(context.getString(R.string.bike_rule_hidden, vehicleName(line)), layout.copy(bike = false)) { l ->
                            l.copy(bike = layout.bike)
                        }
                    },
                    mondayReturn = { repo.mondayReturn(it.stopId, it.routeId) },
                    stopReturn = { repo.stopReturn(it.stopId, it.routeId) },
                    offToday = { repo.offToday(it.routeId) },
                    hereMeters = settings.tripMaxMeters,
                )
                // Como os cartões da viagem: uma estação aberta (no começo, a mais perto)
                // e as outras compactas; tocar numa compacta abre ela.
                val expandedKey = expandedStation?.takeIf { key -> otherLines.any { it.first.stopId + it.first.routeId == key } }
                val live = rememberLivePassages(
                    listOfNotNull(homeState.station).plus(otherLines.map { it.first }).any { LiveDelays.covers(it.routeName) },
                )
                val styled = StationStyle(
                    style = layout.style,
                    hasPlaces = !places.isNullOrEmpty(),
                    onOther = { station ->
                        journeyFrom = station
                        journeyDest = null
                        journeyLandmark = null
                        journeyOpen = true
                    },
                )
                HomeStationCard(
                    styled = styled,
                    state = homeState,
                    departures = rememberDelays(repo, homeState.station, homeDepartures, live, now),
                    now = now,
                    compact = expandedKey != null,
                    onExpand = { expandedStation = null },
                    onUseLocation = ::useLocation,
                    onOpenStation = ::openStation,
                    onPickStation = { pickingStation = true },
                    extras = extras,
                )
                if (homeState is HomeStation.Pinned) {
                    TextButton(onClick = ::useLocation) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.home_use_location), modifier = Modifier.padding(start = 8.dp))
                    }
                }
                otherLines.forEachIndexed { i, (station, distance) ->
                    val nearby = homeState as HomeStation.Nearby
                    HomeStationCard(
                        state = HomeStation.Nearby(station, distance, nearby.userLat, nearby.userLon),
                        departures = rememberDelays(repo, station, otherDepartures.getOrElse(i) { emptyList() }, live, now),
                        now = now,
                        onUseLocation = {},
                        onOpenStation = ::openStation,
                        showRefresh = false,
                        compact = expandedKey != station.stopId + station.routeId,
                        onExpand = { expandedStation = station.stopId + station.routeId },
                        styled = styled,
                        // A passagem é por linha: na mesma linha do primeiro cartão, não repete.
                        extras = extras.copy(halfFare = extras.halfFare && station.routeName != homeState.station?.routeName),
                    )
                }
            }

            HomeBlock.NOTICES -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MetroforNotices(notices, ::openSpecialDays, myLines = myLines)
                MetroforNewsList(shownNews)
            }

            // "Para onde você vai?", saindo da estação em destaque.
            HomeBlock.SEARCH -> JourneySearchBar(onClick = {
                journeyFrom = homeState.station
                journeyDest = null
                journeyLandmark = null
                journeyOpen = true
            })

            // As rotinas: um toque abre a lista.
            HomeBlock.ROUTINES -> routinesList?.takeIf { it.isNotEmpty() }?.let { list ->
                TextButton(onClick = { routinesOpen = true }) {
                    Icon(Icons.Filled.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        stringResource(R.string.routines_home, list.joinToString(", ") { it.name }),
                        modifier = Modifier.padding(start = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HomeBlock.BIKE -> homeBike?.let {
                HomeBikeCard(it, onHide = {
                    hideFromHome(context.getString(R.string.bike_share_hidden), layout.withVisible(HomeBlock.BIKE, false)) { l ->
                        l.withVisible(HomeBlock.BIKE, true)
                    }
                })
            }
            HomeBlock.LINES -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                routes.forEach { route ->
                    RouteCard(route = route, stationCount = repo.stationCount(route.id), onClick = { routeId = route.id })
                }
            }
        }
    }

    // Dia sem metrô (domingo comum, Natal, Ano-Novo ou outro em que o aviso para tudo): a tela
    // inicial é outra (27/12/2026). Primeiro a resposta e quando volta, depois planejar esse dia
    // e, só no domingo, o que muda na semana.
    val allRoutes = remember(repo) { repo.routesAnyDay() }
    val weekLines = remember(allRoutes) { allRoutes.map { WeekPlan.Line(it.id, it.name) } }
    // Sem guardar a conta (é leve): guardada, um aviso que chegava com o app aberto só valia na virada do minuto.
    val noService = sundayOff || (weekLines.isNotEmpty() && weekLines.all { Regras.current.stopped(today, it.name) })
    // A estação da pessoa; longe de tudo ou sem saber, a de Casa.
    val weekStation = remember(repo, homeState, places) {
        homeState.station?.takeIf { ((homeState as? HomeStation.Nearby)?.distanceMeters ?: 0.0) <= FAR_FROM_RAILS_METERS }
            ?: places?.get(Place.HOME)?.let { (stop, route) -> repo.station(stop, route) }
    }
    fun plainStation(station: Station) = JourneyPlanner.plainName(station.stopName)
    val noServiceView by produceState<NoServiceView?>(null, repo, noService, today, notices, weekStation, places, commute) {
        value = if (!noService) null else withContext(Dispatchers.IO) {
            val plan = repo.weekPlan()
            val mine = weekStation?.let { WeekPlan.Line(it.routeId, it.routeName) }
            val back = if (mine != null) plan.nextRun(mine, weekStation.stopId, today) else plan.nextRun(weekLines, today)
            val backText = WeekPlan.returnText(mine?.name, back)
            // Casa e Trabalho guardados: a ida já vem pronta, se for dia de ir e as duas linhas voltarem nele.
            val home = places?.get(Place.HOME)?.let { (stop, route) -> repo.station(stop, route) }
            val work = places?.get(Place.WORK)?.let { (stop, route) -> repo.station(stop, route) }
            val goes = back != null && !back.awaiting && home != null && work != null && home != work &&
                (WeekPlan.dayOfWeek(back.date) + 1) in (commute?.days ?: Routine.WEEKDAYS) &&
                listOf(home, work).all { plan.nextRun(WeekPlan.Line(it.routeId, it.routeName), it.stopId, today)?.date == back.date }
            val holiday = WeekPlan.holiday(today).takeUnless { sundayOff }
            NoServiceView(
                today = today,
                back = backText,
                // Feriado sem aviso: não há horário para planejar ainda.
                backDate = back?.date?.takeUnless { back.awaiting },
                reason = Regras.current.operations[today]?.title.takeIf { !sundayOff && holiday == null },
                trip = if (!goes) null else NoServiceTrip(
                    title = if (holiday != null) context.getString(R.string.no_service_trip_next)
                    else context.getString(R.string.no_service_trip_title, WeekPlan.dayName(back.date)),
                    text = placeEmoji(Place.WORK, commuteKind) + " " +
                        context.getString(if (commuteKind == CommuteKind.SCHOOL) R.string.commute_to_school else R.string.commute_to_work) +
                        ": ${plainStation(home)} → ${plainStation(work)}",
                ),
                week = when {
                    !sundayOff -> emptyList()
                    mine != null -> plan.week(mine, weekStation.stopId, today)
                    else -> plan.week(weekLines, today)
                },
                news = plan.hasNews(today),
                shareWeek = plan.shareText(weekLines, today, mine),
                shareToday = WeekPlan.noServiceText(today, backText, weekStation?.let { "${plainStation(it)}, ${it.routeName}" }),
            )
        }
    }
    val weekView by produceState<WeekView?>(null, repo, weekOpen, today, notices, weekStation) {
        value = if (!weekOpen) null else withContext(Dispatchers.IO) {
            val plan = repo.weekPlan()
            WeekView(
                today, plan.week(weekLines, today), weekStation?.routeId, weekStation?.let(::plainStation),
                weekStation?.let { plan.saturdayIntervals(it.routeId, it.stopId) },
                plan.shareText(weekLines, today, weekStation?.let { WeekPlan.Line(it.routeId, it.routeName) }),
            )
        }
    }

    @Composable
    fun NoServiceHome(view: NoServiceView, layout: HomeLayout) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NoServiceCard(
            view = view,
            station = weekStation?.let { "${plainStation(it)} · ${it.routeName}" },
            stationColor = weekStation?.routeColor,
            onPickStation = { pickingStation = true }.takeIf { weekStation == null || homeState is HomeStation.Pinned },
            onOpenNotice = { openSpecialDays(today) },
            onPlan = {
                fun saved(place: Place) = places?.get(place)?.let { (stop, route) -> repo.station(stop, route) }
                journeyFrom = if (view.trip != null) saved(Place.HOME) else weekStation
                journeyDest = if (view.trip != null) saved(Place.WORK)?.let { it.routeId to it.stopId } else null
                journeyLandmark = null
                journeyOpen = true
            },
        )
        if (view.week.isNotEmpty()) {
            WeekCard(view, weekStation?.routeName, onOpenDay = { day ->
                weekDay = day
                weekOpen = true
            })
        }
        if (layout.shows(HomeBlock.NOTICES)) {
            // Só o que a tela ainda não disse: no domingo, o de depois da semana; no resto, os outros dias.
            val until = if (sundayOff) WeekPlan.plusDays(today, 7) else today
            MetroforNotices(
                notices.filter { it.days.first() > until }, ::openSpecialDays, myLines = myLines,
            )
            MetroforNewsList(shownNews)
        }
        if (HomeBlock.ROUTINES in homeBlocks(layout)) HomeBlockContent(HomeBlock.ROUTINES, layout)
        ForTodayCard(
            bike = homeBike?.takeIf { layout.shows(HomeBlock.BIKE) },
            onHideBike = {
                hideFromHome(context.getString(R.string.bike_share_hidden), layout.withVisible(HomeBlock.BIKE, false)) { l ->
                    l.withVisible(HomeBlock.BIKE, true)
                }
            },
            onPastimes = { passatemposOpen = true },
        )
        if (!sundayOff) {
            NoServiceShare(stringResource(R.string.no_service_tell), onClick = { shareArrival(context, view.shareToday) })
        } else if (!view.news) {
            NoServiceShare(stringResource(R.string.menu_share), onClick = { passAppOpen = true })
        }
        NoServiceLocation(homeState, ::useLocation)
    }

    // Por cima dos blocos, de quando são os horários (data e hora da última vez que
    // vieram do Metrofor): só se a grade foi baixada há mais de uma hora, ou se os
    // horários pedem atenção (em vermelho: os do APK, ou dia especial sem a grade do dia).
    // Lê [now] para reavaliar a cada minuto com o app aberto.
    val syncedAt = repo.source.syncedAt
    val staleSchedule = now >= 0 && syncedAt > 0 && System.currentTimeMillis() - syncedAt > STALE_SCHEDULE_MILLIS
    // Desligável pelo regras.json (download_grade > mostrar_situacao); as notícias seguem.
    // Num dia sem metrô não há horário de hoje para explicar.
    val showStatus = !noService && Regras.current.showScheduleStatus && (staleSchedule || scheduleStatusIsWarning(repo.source))
    // O aviso de descer ligado, ou a pergunta da segunda olhada.
    // Com o trajeto recolhido, o aviso ligado aparece aqui; aberto, a tela é a do trilho.
    val cardTrip = trip?.takeIf { !it.arrived && tripExpanded != true }
    val question = alarmQuestion?.takeIf { trip == null && !noService }
    val homeAlarm: (@Composable () -> Unit)? = if (cardTrip == null && question == null) null else ({
        Column {
            cardTrip?.let {
                TripCard(it, voice = tripVoice == true, onOpen = { TripTracker.setExpanded(context, true) }, onStop = { TripTracker.stop(context) })
            }
            if (question != null) AlarmQuestionCard(
                onYes = { alarmTargetsFrom = question },
                onNo = {
                    DevLog.log("second_look_no")
                    StationVisits.dismiss(context, dateOf())
                    alarmQuestion = null
                },
            )
        }
    })
    val homeHeader: (@Composable () -> Unit)? = if (!showStatus) null else ({
        ScheduleStatus(source = repo.source, syncing = scheduleSyncing)
    })
    alarmTargetsFrom?.let { origin ->
        val targets by produceState<List<AlarmTarget>?>(null, origin, places, recentTrips, repo) {
            value = withContext(Dispatchers.IO) { alarmTargets(origin) }
        }
        AlarmTargetSheet(
            from = JourneyPlanner.plainName(origin.stopName),
            targets = targets,
            onPick = { start, view ->
                alarmTargetsFrom = null
                alarmQuestion = null
                startJourney(start, view, null)
            },
            onOther = {
                alarmTargetsFrom = null
                journeyFrom = origin
                journeyDest = null
                journeyLandmark = null
                journeyOpen = true
            },
            onDismiss = { alarmTargetsFrom = null },
        )
    }

    // O WhatsApp da Super NINA, onde ela atende. Nada de DevLog aqui: o toque na
    // Nina não fica registrado em lugar nenhum.
    fun ninaOpener(routeName: String?): (() -> Unit)? = Regras.current.nina
        ?.takeIf { nina -> nina.serves(routeName) }
        ?.let { nina ->
            {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(nina.link))) }
                Unit
            }
        }
    // O mesmo WhatsApp no atalho do ícone do app (segurar o dedo no ícone).
    val ninaRoute = homeState.station?.routeName
    LaunchedEffect(Regras.current.nina, ninaRoute) {
        NinaShortcut.update(context, Regras.current.nina?.takeIf { it.serves(ninaRoute) })
    }

    // A prévia de "Ordem da tela inicial": os mesmos blocos, com o cabeçalho do app.
    @Composable
    fun HomePreviewContent(layout: HomeLayout) {
        Column {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
            Text(
                text = stringResource(R.string.subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        homeBlocks(layout).forEach { HomeBlockContent(it, layout) }
    }

    // --------------------------------------------------------------- telas ----
    // Em silêncio a viagem acaba em silêncio: o resumo da chegada é de quem deixou o trajeto aberto.
    val arrived = tripArrival?.takeIf { tripExpanded == true && it.isRecent(System.currentTimeMillis()) }
    if (passAppOpen) {
        PassAppDialog(
            onDismiss = { passAppOpen = false },
            onSendLink = {
                passAppOpen = false
                shareApp(context)
            },
        )
    }
    // Fora do Início, que já tem o cartão, uma faixa no topo leva ao trajeto.
    var onHome by remember { mutableStateOf(false) }
    val bannerTrip = cardTrip?.takeIf { !onHome }
    Column(Modifier.fillMaxSize()) {
        bannerTrip?.let { TripBanner(it, lineColorHex = repo.route(it.plan.routeId)?.colorHex.orEmpty(), onOpen = { TripTracker.setExpanded(context, true) }) }
        Box(Modifier.weight(1f).then(if (bannerTrip != null) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)) {
        when {
            // Chegou: o resumo, antes de voltar ao app.
            arrived != null -> TripArrivalScreen(
                arrival = arrived,
                lineColorHex = repo.route(arrived.routeId)?.colorHex.orEmpty(),
                onDone = { TripTracker.dismissArrival() },
            )

            // O trajeto aberto; "Recolher" deixa a viagem seguindo e mostra o resto.
            trip != null && !trip.arrived && tripExpanded == true -> TripRailScreen(
                trip = trip,
                lineColorHex = repo.route(trip.plan.routeId)?.colorHex.orEmpty(),
                voice = tripVoice == true,
                onToggleVoice = { TripTracker.setVoice(context, it) },
                onNina = ninaOpener(trip.plan.routeName),
                onStop = { TripTracker.stop(context) },
                onCollapse = { TripTracker.setExpanded(context, false) },
            )

            firstTour -> FirstRunGuide(
                page = tourPage,
                onPage = { tourPage = it },
                showNina = Regras.current.nina != null,
                locationGranted = locationSource.hasPermission(),
                onAskLocation = { permissionLauncher.launch(LocationSource.PERMISSIONS) },
                stationChosen = homeState is HomeStation.Pinned,
                onPickStation = { pickingStation = true },
                onCustomize = {
                    profileStart = 1
                    firstTour = false
                },
                onSkipAll = {
                    HomeLayoutStore.markProfileSeen(context)
                    profileQuestions = false
                    firstTour = false
                },
            )

            profileQuestions -> ProfileQuestionsScreen(
                layout = homeLayout,
                startStep = profileStart,
                // Começou pelo tour: o voltar na primeira pergunta volta à última tela dele.
                onBackAtStart = if (profileStart == 1) {
                    {
                        tourPage = Int.MAX_VALUE
                        firstTour = true
                    }
                } else null,
                homeName = places?.get(Place.HOME)?.let(::placeName),
                workName = places?.get(Place.WORK)?.let(::placeName),
                onChange = { HomeLayoutStore.save(context, it) },
                onPickPlace = { placeEditing = it },
                onSkip = {
                    HomeLayoutStore.markProfileSeen(context)
                    profileQuestions = false
                },
                onFinish = {
                    HomeLayoutStore.markProfileSeen(context)
                    profileQuestions = false
                    profileJustFinished = true
                    profileOpen = true
                },
            )

            orderOpen -> {
                BackHandler { orderOpen = false }
                HomeOrderScreen(
                    layout = homeLayout,
                    onChange = { HomeLayoutStore.save(context, it) },
                    onBack = { orderOpen = false },
                    preview = { layout -> HomePreviewContent(layout) },
                )
            }

            styleOpen -> {
                BackHandler { styleOpen = false }
                HomeStyleScreen(
                    layout = homeLayout,
                    onChange = { HomeLayoutStore.save(context, it) },
                    onBack = { styleOpen = false },
                )
            }

            profileOpen -> {
                fun close() {
                    profileOpen = false
                    profileJustFinished = false
                }
                BackHandler { close() }
                ProfileScreen(
                    layout = homeLayout,
                    homeName = places?.get(Place.HOME)?.let(::placeName),
                    workName = places?.get(Place.WORK)?.let(::placeName),
                    justFinished = profileJustFinished,
                    onChange = { HomeLayoutStore.save(context, it) },
                    onPickPlace = { placeEditing = it },
                    onOpenStyle = { styleOpen = true },
                    onOpenOrder = { orderOpen = true },
                    onBack = ::close,
                )
            }

            fineSettingsOpen && finePage != null -> {
                BackHandler { finePage = null }
                FineSettingsPage(
                    page = FinePage.valueOf(finePage!!),
                    settings = settings,
                    onChange = { SettingsStore.save(context, it) },
                    onBack = { finePage = null },
                )
            }

            fineSettingsOpen -> {
                BackHandler { fineSettingsOpen = false }
                FineSettingsScreen(
                    onOpen = { finePage = it.name },
                    onReset = { SettingsStore.reset(context) },
                    onBack = { fineSettingsOpen = false },
                )
            }

            showSettings -> {
                BackHandler { showSettings = false }
                SettingsScreen(
                    settings = settings,
                    onChange = { SettingsStore.save(context, it) },
                    onBack = { showSettings = false },
                    recentCount = recentTrips.orEmpty().size,
                    onClearRecent = { RecentTrips.clear(context) },
                    onOpenFine = { fineSettingsOpen = true },
                    // Permitiu em Configurações: a tela inicial já procura, sem soltar a estação escolhida.
                    onLocationGranted = { if (homeState !is HomeStation.Pinned) scope.launch { locate() } },
                )
            }

            passatemposOpen -> {
                // O voltar é do WebView (página anterior, depois sai); ver PassatemposScreen.
                PassatemposScreen(onBack = { passatemposOpen = false })
            }

            specialDaysOpen -> {
                BackHandler { specialDaysOpen = false }
                SpecialDaysScreen(routes = routes, startAt = specialDay, onBack = { specialDaysOpen = false })
            }

            weekOpen -> {
                BackHandler { weekOpen = false }
                weekView?.let { WeekScreen(it, allRoutes, startAt = weekDay, onBack = { weekOpen = false }) }
                    ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }

            sourcesOpen -> {
                BackHandler { sourcesOpen = false }
                SourcesScreen(schedule = repo.source, onBack = { sourcesOpen = false })
            }

            showAbout -> {
                BackHandler { showAbout = false }
                AboutScreen(
                    onBack = { showAbout = false },
                    onOpenSources = { sourcesOpen = true },
                    onOpenSite = { openSiteTour(context, "sobre") },
                )
            }

            fareGuideOpen && Regras.current.fareGuide != null -> {
                BackHandler { fareGuideOpen = false }
                FareGuideScreen(
                    guide = Regras.current.fareGuide!!,
                    fares = Regras.current.fareLines,
                    onBack = { fareGuideOpen = false },
                )
            }

            accessOpen && route != null && stop != null -> {
                BackHandler { accessOpen = false }
                AccessScreen(
                    stationName = JourneyPlanner.plainName(stop.name),
                    lineName = route.name,
                    access = Regras.current.station(stop.id, stop.name)?.access,
                    onBack = { accessOpen = false },
                )
            }

            routineEditing != null -> {
                val (routine, isNew) = routineEditing!!
                BackHandler { routineEditing = null }
                RoutineEditScreen(
                    initial = routine,
                    isNew = isNew,
                    stations = remember(repo) { repo.stations() },
                    onSave = {
                        saveRoutine(it)
                        routineEditing = null
                        journeyOpen = false
                        routinesOpen = true
                    },
                    onDelete = {
                        LeaveScheduler.cancelRoutine(context, routine)
                        LeaveStore.removeRoutine(context, routine.id)
                        routineEditing = null
                    },
                    onBack = { routineEditing = null },
                )
            }

            commuteOpen -> {
                BackHandler { commuteOpen = false }
                CommuteScreen(
                    schedule = commute ?: CommuteSchedule(),
                    homeName = places?.get(Place.HOME)?.let(::placeName),
                    workName = places?.get(Place.WORK)?.let(::placeName),
                    onChange = { CommuteStore.save(context, it) },
                    onPickStation = { placeEditing = it },
                    onBack = { commuteOpen = false },
                )
            }

            routinesOpen -> {
                BackHandler { routinesOpen = false }
                RoutinesScreen(
                    routines = routinesList.orEmpty(),
                    alerts = leaveAlerts.orEmpty(),
                    onToggle = { r, on ->
                        if (on) saveRoutine(r.copy(enabled = true)) else {
                            LeaveScheduler.cancelRoutine(context, r)
                            LeaveStore.putRoutine(context, r.copy(enabled = false))
                        }
                    },
                    onEdit = { routineEditing = it to false },
                    onNew = {
                        routineEditing = Routine(
                            id = Routine.newId(), name = "",
                            originStopId = homeState.station?.stopId.orEmpty(), originRouteId = homeState.station?.routeId.orEmpty(),
                            originName = homeState.station?.let { JourneyPlanner.plainName(it.stopName) }.orEmpty(),
                            destStopId = "", destRouteId = "", destName = "",
                            days = Routine.WEEKDAYS, arriveBy = true, minutes = 8 * 60, before = settings.leaveBeforeMinutes,
                        ) to true
                    },
                    onBack = { routinesOpen = false },
                )
            }

            journeyOpen -> {
                BackHandler {
                    journeyOpen = false
                    journeyDest = null
                }
                key(journeyFrom, journeyDest, journeyLandmark) {
                    JourneyScreen(
                        initialOrigin = journeyFrom,
                        stations = remember(repo) { repo.stationsAnyDay() },
                        linesFor = ::journeyLines,
                        arrivalsFor = ::journeyArrivals,
                        plan = { o, t, f, tm -> planJourney(o, t, f, tm, withDelayed = true) },
                        nextDay = { o, t ->
                            val day = repo.nextServiceDay(setOf(o.routeId, t.routeId))
                            val ahead = when (day) {
                                is ServiceDay.Forecast -> day.ahead
                                is ServiceDay.Special -> day.ahead
                                is ServiceDay.Unknown -> day.ahead
                                ServiceDay.None -> 1
                            }
                            val todayOff = sundayOff || listOf(o.routeId, t.routeId).any { it in stoppedRoutes || repo.offToday(it) }
                            NextDay(nextDayLabel(context, ahead), blocked = day !is ServiceDay.Forecast, todayOff = todayOff, ahead = ahead)
                        },
                        // O aviso de descer só com metrô hoje e perto o bastante da estação.
                        canStartTrip = { !sundayOff && tripAllowedFrom(it.stopName, it.lat, it.lon) },
                        onStartTrip = ::startJourney,
                        activeTrip = trip,
                        onSeeTrip = { TripTracker.setExpanded(context, true) },
                        onRepeat = { origin, line, dest, view ->
                            // O trajeto vira rotina: chegar até a hora deste roteiro, de segunda a sexta.
                            routineEditing = Routine(
                                id = Routine.newId(), name = "",
                                originStopId = origin.stopId, originRouteId = origin.routeId,
                                originName = JourneyPlanner.plainName(origin.stopName),
                                destStopId = dest.id, destRouteId = line.routeId, destName = JourneyPlanner.plainName(dest.name),
                                days = Routine.WEEKDAYS, arriveBy = true,
                                minutes = view?.itinerary?.arrival?.let { (it + 4) / 5 * 5 } ?: (8 * 60),
                                before = settings.leaveBeforeMinutes,
                            ) to true
                        },
                        onBack = {
                            journeyOpen = false
                            journeyDest = null
                        },
                        initialDestination = journeyDest,
                        places = Place.entries.mapNotNull { place -> places?.get(place)?.let { place to it } },
                        landmarks = Regras.current.landmarks,
                        walkMinutes = ::landmarkWalkMinutes,
                        initialLandmark = journeyLandmark,
                        recents = recentTrips.orEmpty(),
                        onResult = { origin, line, dest, place ->
                            RecentTrips.add(context, RecentTrip(origin.stopId, origin.routeId, dest.id, line.routeId, place?.name))
                        },
                    )
                }
            }

            tourOpen -> {
                BackHandler { tourOpen = false }
                TourScreen(
                    page = tourPage,
                    onPage = { tourPage = it },
                    actions = TourActions(
                        onCommute = { commuteOpen = true },
                        onJourney = {
                            journeyFrom = homeState.station
                            journeyDest = null
                            journeyLandmark = null
                            journeyOpen = true
                        },
                        onRoutines = { routinesOpen = true },
                        onSite = { openSiteTour(context, "app") },
                    ),
                    onBack = { tourOpen = false },
                )
            }

            route != null && stop != null -> {
                // Sem estação fixada, o widget mostra a última aberta.
                LaunchedEffect(stop.id, route.id) {
                    pinned.setLastOpened(stop.id, route.id)
                    StationWidget.update(context)
                }
                // No terminal, o sentido que acaba nele só tem chegadas: a aba some.
                val directions = remember(route.id, stop.id, repo) { repo.boardingDirections(stop.id, route.id) }
                val isPinned = pinned.get() == (stop.id to route.id)
                // O Stop da navegação não carrega coordenadas; o Station sim.
                val bike = remember(stop.id, route.id, bikeStations, settings) {
                    repo.station(stop.id, route.id)
                        ?.let { bikeStations.nearestBikeTo(it.lat, it.lon, settings.bikeNearStationMeters.toDouble()) }
                        ?.let { (station, distance) -> NearbyBike(station, distance) }
                }
                BackHandler { stopId = null }
                DeparturesScreen(
                    route = route,
                    stop = stop,
                    directions = directions,
                    departuresFor = { direction ->
                        repo.departures(stop.id, route.id, direction.id)
                    },
                    tomorrowFor = { direction ->
                        repo.departuresTomorrow(stop.id, route.id, direction.id)
                    },
                    dayEndFor = { direction -> repo.dayEnd(stop.id, route.id, direction.id) },
                    mondayReturn = { repo.mondayReturn(stop.id, route.id) },
                    stopReturn = { repo.stopReturn(stop.id, route.id) },
                    offToday = { repo.offToday(route.id) },
                    viaFor = { direction -> repo.via(stop.id, route.id, direction) },
                    onPlanJourney = {
                        journeyFrom = repo.station(stop.id, route.id)
                        journeyOpen = true
                    },
                    transfers = remember(stop.id, repo) { repo.transfersFrom(stop.id) },
                    transferDepartures = { target, fromMinutes ->
                        nextDepartures(
                            repo.departures(target.stopId, target.routeId, target.direction.id),
                            fromMinutes,
                            count = 1,
                            tomorrow = repo.departuresTomorrow(target.stopId, target.routeId, target.direction.id),
                        ).firstOrNull()
                    },
                    onOpenTransfer = { target ->
                        openDirectionId = target.direction.id
                        routeId = target.routeId
                        stopId = target.stopId
                    },
                    // Pedido por uma integração; senão, o primeiro sentido.
                    initialDirectionId = openDirectionId,
                    schedule = repo.source,
                    bike = bike,
                    nearby = remember(stop.id, route.id) {
                        repo.station(stop.id, route.id)?.let { Regras.current.landmarks.near(stop.name, it.lat, it.lon) }.orEmpty()
                    },
                    walkMinutes = ::landmarkWalkMinutes,
                    isPinned = isPinned,
                    onTogglePin = {
                        if (isPinned) pinned.clear() else pinned.set(stop.id, route.id)
                        StationWidget.update(context)
                        refreshHome()
                    },
                    onOpenFareGuide = { fareGuideOpen = true },
                    onOpenDay = ::openSpecialDays,
                    onOpenAccess = { accessOpen = true },
                    onBack = { stopId = null },
                )
            }

            route != null -> {
                // O sentido 0 define a ordem em que a lista de estações é mostrada.
                val stops = remember(route.id, repo) { repo.stops(route.id, directionId = 0) }
                BackHandler { routeId = null }
                StopsScreen(
                    route = route,
                    stops = stops,
                    onBack = { routeId = null },
                    onStopClick = {
                        openDirectionId = null
                        stopId = it.id
                    },
                )
            }

            else -> RoutesScreen(
                routes = routes,
                stationCount = { repo.stationCount(it.id) },
                onRouteClick = { routeId = it.id },
                tab = homeTab,
                onTab = { homeTab = it },
                routeBlocks = routeBlocks,
                snackbar = homeSnackbar,
                // A pergunta da notificação depois do horário, não antes.
                homeFooter = if (HomeBlock.NOTICES in homeBlocks(homeLayout)) ({ OperationNotificationOffer() }) else null,
                routeBlock = { HomeBlockContent(it, homeLayout, inRoutes = true) },
                routesExtra = {
                    RecentTripsBlock(recentRows, recentTimes, onOpen = ::openRecent, onRemove = { RecentTrips.remove(context, it) })
                },
                menu = HomeMenuActions(
                    onPassatempos = { passatemposOpen = true },
                    onFareGuide = Regras.current.fareGuide?.let { { fareGuideOpen = true } },

                    onNina = ninaOpener(homeState.station?.routeName),
                    onSpecialDays = { openSpecialDays(null) },
                    onRoutines = { routinesOpen = true },
                    onCommute = { commuteOpen = true },
                    onProfile = { profileOpen = true },
                    onSettings = { showSettings = true },
                    onSources = { sourcesOpen = true },
                    onAbout = { showAbout = true },
                    onShare = { passAppOpen = true },
                    onTour = {
                        tourPage = 0
                        tourOpen = true
                    },
                ),
                blocks = if (noService) listOf(HomeBlock.STATIONS) else homeBlocks(homeLayout),
                block = { if (noService) noServiceView?.let { v -> NoServiceHome(v, homeLayout) } else HomeBlockContent(it, homeLayout) },
                header = homeHeader,
                alarm = homeAlarm,
                onShown = { onHome = it },
            )
        }
        }
    }
}

/** O Passeio pelo site, no navegador; [from] diz de onde veio (fim do Conheça o app ou Sobre). */
private fun openSiteTour(context: android.content.Context, from: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ShareArrival.SITE + "passeio/?de=" + from)))
    }
}
