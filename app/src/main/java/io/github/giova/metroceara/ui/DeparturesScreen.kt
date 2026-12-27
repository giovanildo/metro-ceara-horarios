package io.github.giova.metroceara.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Share
import io.github.giova.metroceara.data.normalBikeRule
import io.github.giova.metroceara.data.volumeBoarding
import io.github.giova.metroceara.data.ShareTexts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.R
import io.github.giova.metroceara.ui.theme.routeColor
import io.github.giova.metroceara.data.bikeRuleFor
import io.github.giova.metroceara.data.BikeBoarding
import io.github.giova.metroceara.data.bikeBoarding
import io.github.giova.metroceara.data.nowDayOfWeek
import io.github.giova.metroceara.data.DayEnd
import io.github.giova.metroceara.data.Regras
import io.github.giova.metroceara.data.Landmark
import io.github.giova.metroceara.data.Departure
import io.github.giova.metroceara.data.Direction
import io.github.giova.metroceara.data.DirectionVia
import io.github.giova.metroceara.data.Route
import io.github.giova.metroceara.data.TransferTarget
import io.github.giova.metroceara.data.ScheduleSource
import io.github.giova.metroceara.data.ScheduleStore
import io.github.giova.metroceara.data.Stop
import io.github.giova.metroceara.data.formatTime
import io.github.giova.metroceara.data.formatGap
import io.github.giova.metroceara.data.longGaps
import io.github.giova.metroceara.data.vehicleName
import io.github.giova.metroceara.data.isSundayToday
import io.github.giova.metroceara.data.MondayReturn
import io.github.giova.metroceara.data.StopReturn
import io.github.giova.metroceara.data.isSundayWithoutService
import io.github.giova.metroceara.data.minutesUntil
import io.github.giova.metroceara.data.nextDepartures
import io.github.giova.metroceara.data.nowMinutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.giova.metroceara.data.SettingsStore
import io.github.giova.metroceara.data.Mobility
import io.github.giova.metroceara.data.LeaveStore
import io.github.giova.metroceara.data.LeaveAlert
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState

private const val NEXT_COUNT = 4
private const val NEARBY_COUNT = 8
private const val TICK_MILLIS = 15_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeparturesScreen(
    route: Route,
    stop: Stop,
    directions: List<Direction>,
    departuresFor: (Direction) -> List<Int>,
    tomorrowFor: (Direction) -> List<Int>?,
    dayEndFor: (Direction) -> DayEnd,
    /** Como a linha volta na segunda, para o aviso de domingo. */
    mondayReturn: () -> MondayReturn,
    /** Linha parada hoje: quando ela volta (25/12/2026). */
    stopReturn: () -> StopReturn = { StopReturn.Unknown },
    /** A grade de hoje não tem viagem nenhuma da linha (o VLT Aeroporto, no sábado). */
    offToday: () -> Boolean = { false },
    /** Por onde o sentido passa a partir desta estação. */
    viaFor: (Direction) -> DirectionVia?,
    onPlanJourney: () -> Unit,
    transfers: List<TransferTarget>,
    transferDepartures: (TransferTarget, Int) -> Departure?,
    onOpenTransfer: (TransferTarget) -> Unit,
    initialDirectionId: Int? = null,
    schedule: ScheduleSource,
    bike: NearbyBike?,
    /** Lugares a uma caminhada curta (regras.json), do mais perto ao mais longe. */
    nearby: List<Landmark>,
    walkMinutes: (Landmark) -> Int,
    isPinned: Boolean,
    onTogglePin: () -> Unit,
    onOpenFareGuide: () -> Unit,
    onOpenAccess: () -> Unit,
    /** O aviso do Metrofor: abre o dia em Feriados e dias especiais. */
    onOpenDay: (String) -> Unit,
    onBack: () -> Unit,
) {
    // A aba é da estação: ao abrir outra, volta para o sentido pedido (ou o primeiro).
    var selectedTab by rememberSaveable(stop.id, route.id) {
        mutableIntStateOf(directions.indexOfFirst { it.id == initialDirectionId }.coerceAtLeast(0))
    }
    var now by remember { mutableIntStateOf(nowMinutes()) }

    // O relógio do app precisa andar sozinho para a contagem regressiva não travar.
    LaunchedEffect(Unit) {
        while (true) {
            delay(TICK_MILLIS)
            now = nowMinutes()
        }
    }

    val direction = directions.getOrNull(selectedTab) ?: directions.firstOrNull()
    // Com [schedule] na chave: a grade muda durante o dia, e a tela aberta relê os
    // horários quando chega uma nova (18/12: ficava com os velhos até sair da estação).
    // Com o aviso de hoje também: ele pode chegar com a tela aberta e dizer que tem metrô (ou que parou).
    val operationToday = Regras.current.operations[ScheduleStore.today()]
    val all = remember(direction, schedule, operationToday) { direction?.let(departuresFor).orEmpty() }
    val tomorrow = remember(direction, schedule) { direction?.let(tomorrowFor) }
    val next = remember(all, tomorrow, now) { nextDepartures(all, now, NEXT_COUNT, tomorrow) }
    // Esperas longas na grade de hoje (a Linha Oeste fica até 2h30 sem VLT no meio do dia).
    val longGapMinutes = SettingsStore.get(LocalContext.current).longGapMinutes
    val gaps = remember(all, longGapMinutes) { longGaps(all, longGapMinutes) }
    val vehicle = vehicleName(route.name)
    val sunday = remember(now) { isSundayToday() }
    // Domingo comum: nenhum horário na tela, só o aviso e a hora em que o metrô volta.
    val sundayOff = remember(now, operationToday) { isSundayWithoutService() }
    val monday = remember(stop.id, route.id, sundayOff, schedule) { if (sundayOff) mondayReturn() else MondayReturn.Unknown }
    // Linha parada hoje pelo aviso do Metrofor: como no domingo, nenhum horário de hoje, só a volta.
    val stoppedToday = remember(now, operationToday) { Regras.current.stopped(ScheduleStore.today(), route.name) }
    // Sem aviso, mas sem nenhuma viagem da linha na grade de hoje: também só a volta.
    val lineOff = remember(route.id, now, schedule, operationToday) { !sundayOff && !stoppedToday && offToday() }
    val back = remember(stop.id, route.id, stoppedToday, lineOff, schedule) {
        if (stoppedToday || lineOff) stopReturn() else StopReturn.Unknown
    }
    val noService = sundayOff || stoppedToday || lineOff
    // Tocar num horário: o aviso do app, num toque só depois da primeira vez.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val leaveToggle = remember {
        LeaveToggle { message ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }
    LeaveToggleHost(leaveToggle)
    fun reminderFor(departure: Departure) = LeaveReminder(
        departure, stop.name, route.name, direction?.headsign.orEmpty(), vehicleName(route.name),
        stopId = stop.id, routeId = route.id, directionId = direction?.id,
    )
    // Tocar marca o aviso; tocar de novo num horário marcado tira.
    fun onPick(departure: Departure) { scope.launch { leaveToggle.toggle(context, reminderFor(departure)) } }
    // Os horários com aviso marcado ganham o sininho (com a hora do aviso).
    val leaveAlerts by LeaveStore.alerts(context).collectAsState()
    val today = ScheduleStore.today()
    fun alertAt(departure: Departure): LeaveAlert? = leaveAlerts.orEmpty().firstOrNull {
        it.stopId == stop.id && it.routeId == route.id && it.directionId == direction?.id &&
            it.departure == departure.minutes && (it.date == today) != departure.tomorrow
    }
    // No domingo há só operação especial: com ela anunciada mas sem regra de bike,
    // o aviso diz que não se sabe; sem operação anunciada, já há o aviso de domingo
    // (a grade de domingo comum vem igual à de dia útil, então ter a grade do dia não
    // indica operação). Sem mais partidas hoje nesta estação, não há o que embarcar.
    val runningToday = remember(directions, now, schedule, operationToday) {
        directions.any { d -> departuresFor(d).any { it >= now } }
    }
    // Linha parada hoje (Natal, Ano-Novo) ou domingo sem operação: nada de "pode embarcar com
    // bike agora", mesmo com a grade do dia guardada (25/12/2026).
    val bikeRule = remember(route.id, now, runningToday, noService, operationToday) {
        bikeRuleFor(stop.name, route.name)?.takeIf { runningToday && !noService }?.let { rule ->
            when {
                !sunday || rule.special -> bikeBoarding(rule, nowDayOfWeek(), now)
                Regras.current.operations[ScheduleStore.today()] != null -> BikeBoarding.UNKNOWN
                else -> null
            }
        }
    }
    // Compras e volumes grandes: o mesmo horário em todas as linhas, menos domingo e dia especial.
    val volumeRule = remember(route.id, now, runningToday, operationToday) {
        volumeBoarding(
            Regras.current.volumes, runningToday,
            specialToday = Regras.current.operations[ScheduleStore.today()] != null,
            dayOfWeek = nowDayOfWeek(), minutes = now,
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stop.name, modifier = Modifier.asHeading())
                        Text(
                            text = route.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    // Os próximos horários de cada sentido, prontos para mandar (só com metrô ainda hoje).
                    if (!noService && runningToday) {
                        IconButton(onClick = {
                            shareArrival(context, ShareTexts.station(
                                stop.name, route.name, ScheduleStore.today(), nowMinutes(),
                                directions.filter { it.published }.map { ShareTexts.DirectionTimes(it.headsign, departuresFor(it)) },
                            ))
                        }) {
                            Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.share_station_times))
                        }
                    }
                    IconButton(onClick = onTogglePin) {
                        Icon(
                            imageVector = if (isPinned) Icons.Filled.Star else Icons.Filled.StarBorder,
                            contentDescription = stringResource(
                                if (isPinned) R.string.unpin_station else R.string.pin_station,
                            ),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            DirectionTrack(
                directions = directions,
                selected = selectedTab,
                onSelect = { selectedTab = it },
                lineColor = routeColor(route.colorHex),
            )

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Por onde o sentido passa: quem não conhece a ponta da linha reconhece o caminho.
                direction?.let(viaFor)?.let { via ->
                    item(key = "via-${direction.id}") {
                        Text(
                            text = directionViaText(via),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val info = Regras.current.station(stop.id, stop.name)
                val address = info?.address
                val fare = Regras.current.fare(route.name)
                val wheelchair = SettingsStore.get(context).mobility == Mobility.WHEELCHAIR
                val lineNotices = Regras.current.lineNotices(route.name)
                if (address != null || fare != null || info?.notice != null || info?.access != null || wheelchair ||
                    lineNotices.isNotEmpty()
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            listOfNotNull(address, fare?.let { stringResource(R.string.station_fare, it) }).forEach {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            // De onde vêm o endereço e a passagem, e até quando foram conferidos.
                            if (address != null || fare != null) SourceLine("passagem")
                            // Meia, gratuidade e onde tirar o cartão: o guia do regras.json.
                            if (fare != null && Regras.current.fareGuide != null) {
                                Text(
                                    text = stringResource(R.string.station_fare_guide),
                                    modifier = Modifier
                                        .clickable(onClick = onOpenFareGuide)
                                        .padding(vertical = 4.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            // Aviso da estação (regras.json), como o de estação subterrânea:
                            // destacado, porque pede uma ação antes de chegar.
                            info?.notice?.let {
                                Text(
                                    text = it,
                                    modifier = Modifier.padding(top = 4.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (info?.notice != null && info.underground) SourceLine("subterranea")
                            // Avisos da linha toda (regras.json), como o do vagão feminino da Linha Sul.
                            lineNotices.forEach { notice ->
                                Text(
                                    text = notice.text,
                                    modifier = Modifier.padding(top = 4.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                SourceLine(notice.source)
                            }
                            StationAccessLine(info?.access, wheelchair, onOpen = onOpenAccess)
                        }
                    }
                }

                // Dia de operação anunciada pelo Metrofor: a notícia dela explica o horário
                // diferente; num domingo sem ela, o aviso de que normalmente não há metrô.
                val day = ScheduleStore.today()
                val operation = Regras.current.operations[day]
                if (operation != null) {
                    item { MetroforNotices(listOf(ScheduleStore.Notice(operation.title, operation.link, listOf(day))), onOpenDay) }
                } else if (sunday) {
                    item { SundayNotice(text = sundayOffText(context, monday)) }
                    // O metrô volta na segunda: vale também a notícia de amanhã.
                    Regras.current.operations[ScheduleStore.tomorrow()]?.let { next ->
                        item { MetroforNotices(listOf(ScheduleStore.Notice(next.title, next.link, listOf(ScheduleStore.tomorrow()))), onOpenDay) }
                    }
                }
                if (stoppedToday || lineOff) {
                    item { SundayNotice(text = stopReturnText(context, back, announced = stoppedToday)) }
                }

                if (noService) {
                    // Sem horário nenhum: qualquer hora na tela daria a impressão de que hoje tem.
                } else {
                item {
                    Text(
                        text = stringResource(R.string.next_departures),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.asHeading(),
                    )
                }

                if (next.isEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                stringResource(
                                    when {
                                        direction?.published == false -> R.string.direction_unpublished
                                        else -> R.string.no_more_today
                                    },
                                ),
                            )
                            direction?.let { d ->
                                dayEndText(remember(d, schedule) { dayEndFor(d) })?.let {
                                    Text(
                                        text = it,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                next.forEachIndexed { index, departure ->
                                    if (index > 0) HorizontalDivider()
                                    DepartureRow(
                                        departure, now, highlighted = index == 0,
                                        alert = alertAt(departure),
                                        gapNext = if (departure.tomorrow) null else gaps[departure.minutes],
                                        onClick = { onPick(departure) },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Text(
                            text = stringResource(R.string.leave_hint, SettingsStore.get(context).leaveBeforeMinutes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                }

                // Daqui para qualquer estação, na mesma linha ou com integração (e daí o modo viagem).
                item {
                    OutlinedButton(onClick = onPlanJourney, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Search, contentDescription = null)
                        Text(stringResource(R.string.journey_from_here), modifier = Modifier.padding(start = 8.dp))
                    }
                }

                if (bikeRule != null) {
                    item {
                        // Dá para embarcar com bike hoje: o limite por viagem e as bikes que não entram.
                        val rules = if (bikeRule.allowed || bikeRule.boundary != null) {
                            listOfNotNull(
                                bikeRuleFor(stop.name, route.name)?.perTrip?.let { stringResource(R.string.bike_per_trip, it) },
                                Regras.current.bikeForbidden,
                            ).joinToString(" ").ifEmpty { null }
                        } else {
                            null
                        }
                        Column {
                        BikeBoardingNotice(bikeRule, vehicle = vehicleName(route.name), rules = rules)
                        // A regra vem do regulamento ou, num dia especial, da notícia do dia.
                        val base = bikeRuleFor(stop.name, route.name)
                        val sourcePadding = Modifier.padding(start = 24.dp)
                        if (base?.special == true) {
                            SourceLink(
                                label = stringResource(R.string.source_label),
                                title = stringResource(R.string.bike_source_today_title),
                                facts = listOf(stringResource(R.string.bike_source_today)),
                                detail = null,
                                link = Regras.current.operations[ScheduleStore.today()]?.link,
                                modifier = sourcePadding,
                            )
                        } else {
                            SourceLine(base?.sourceId, sourcePadding)
                        }
                        // A regra da semana e a de hoje, prontas para mandar.
                        val normal = normalBikeRule(stop.name, route.name)
                        if (normal != null && !bikeRule.unknown) {
                            val todayText = bikeBoardingText(bikeRule, vehicleName(route.name))
                            ShareTextButton(
                                text = {
                                    ShareTexts.bike(route.name, normal, Regras.current.bikeForbidden, ScheduleStore.today(),
                                        todayText, Regras.current.source(normal.sourceId)?.origin)
                                },
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                        }
                    }
                }

                if (volumeRule != null) {
                    item {
                        Column {
                            VolumeBoardingNotice(
                                volumeRule, vehicle = vehicleName(route.name),
                                // As medidas só quando ainda dá para levar hoje.
                                sizes = Regras.current.volumes?.sizes?.takeIf { volumeRule.allowed || volumeRule.boundary != null },
                            )
                            SourceLine(Regras.current.volumes?.rule?.sourceId, Modifier.padding(start = 24.dp))
                        }
                    }
                }

                // Baldeação: o primeiro trem da outra linha que ainda dá para pegar a pé.
                if (transfers.isNotEmpty() && !noService) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TransferBlock(
                                targets = transfers,
                                nextCatchable = { transferDepartures(it, now + it.walkMinutes) },
                                now = now,
                                onOpen = onOpenTransfer,
                            )
                        }
                    }
                }

                if (bike != null) {
                    item {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            Text(
                                text = stringResource(R.string.bike_title),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.asHeading(),
                            )
                            BikeStationRow(
                                bike = bike,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                            SourceLine("bicicletar")
                        }
                    }
                }

                // O que tem perto: hospital, universidade, shopping (o "entorno" da estação).
                if (nearby.isNotEmpty()) {
                    item {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            Text(
                                text = stringResource(R.string.landmarks_near_title),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.asHeading(),
                            )
                            nearby.take(NEARBY_COUNT).forEach { l ->
                                LandmarkRow(landmark = l, detail = null,
                                    trailing = landmarkWalk(l, walkMinutes(l)), onClick = null)
                                HorizontalDivider()
                            }
                            Text(
                                text = stringResource(R.string.landmarks_walk_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            SourceLine("lugares")
                        }
                    }
                }

                if (!noService) {
                    item {
                        Text(
                            text = stringResource(R.string.all_departures),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 8.dp).asHeading(),
                        )
                    }
                    item {
                        AllDepartures(all, now, gaps = gaps, vehicle = vehicle, marked = { alertAt(Departure(it, tomorrow = false)) != null },
                            onPick = { m: Int -> onPick(Departure(m, tomorrow = false)) })
                    }
                }

                // Por que a estação tem esse nome (a mesma pesquisa do site), com o cartão para mandar.
                Regras.current.nameStory(stop.name)?.let { story ->
                    item { NameStorySection(stop.name, story, modifier = Modifier.padding(top = 12.dp)) }
                }

                if (!noService && Regras.current.showScheduleStatus) item {
                    Text(
                        text = scheduleStatusText(schedule, syncing = false),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DepartureRow(
    departure: Departure,
    now: Int,
    highlighted: Boolean,
    alert: LeaveAlert?,
    /** A partida seguinte, quando a espera até ela é longa. */
    gapNext: Int? = null,
    onClick: (() -> Unit)?,
) {
    val remaining = minutesUntil(departure, now)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = formatTime(departure.minutes),
                style = if (highlighted) {
                    MaterialTheme.typography.headlineMedium
                } else {
                    MaterialTheme.typography.titleMedium
                },
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal,
            )
            alert?.let { LeaveBell(it) }
            gapNext?.let {
                Text(
                    text = stringResource(R.string.long_gap_next, formatTime(it)),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (departure.tomorrow) {
                Text(
                    text = stringResource(R.string.tomorrow),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = relativeLabel(remaining),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** "🔔 07:35": o aviso marcado para esta partida. */
@Composable
private fun LeaveBell(alert: LeaveAlert) {
    Text(
        text = "🔔 " + formatTime(alert.departure - alert.before),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
internal fun relativeLabel(remaining: Int): String = when {
    remaining <= 0 -> stringResource(R.string.now)
    remaining < 60 -> stringResource(R.string.in_minutes, remaining)
    else -> stringResource(R.string.in_hours, remaining / 60, remaining % 60)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AllDepartures(
    all: List<Int>,
    now: Int,
    /** Partida → a seguinte, quando a espera entre elas é longa: vira um marcador entre as duas. */
    gaps: Map<Int, Int> = emptyMap(),
    vehicle: String = "metrô",
    marked: (Int) -> Boolean = { false },
    onPick: ((Int) -> Unit)?,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        all.forEach { minutes ->
            // Os que ainda não passaram ficam em destaque (e abrem o lembrete
            // na agenda); os que passaram ficam apagados.
            val upcoming = minutes >= now
            val bell = upcoming && marked(minutes)
            Surface(
                color = when {
                    bell -> MaterialTheme.colorScheme.primary
                    upcoming -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                shape = MaterialTheme.shapes.small,
                modifier = if (upcoming && onPick != null) Modifier.clickable { onPick(minutes) } else Modifier,
            ) {
                Text(
                    text = if (bell) "🔔 ${formatTime(minutes)}" else formatTime(minutes),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (upcoming) FontWeight.Medium else FontWeight.Normal,
                    color = if (bell) {
                        MaterialTheme.colorScheme.onPrimary
                    } else if (upcoming) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            gaps[minutes]?.let { following ->
                Text(
                    text = "⏳ " + stringResource(R.string.long_gap_chip, formatGap(following - minutes), vehicle),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (following >= now) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.CenterVertically).padding(horizontal = 2.dp),
                )
            }
        }
    }
}
