package io.github.giova.metroceara.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import io.github.giova.metroceara.data.DevLog
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.bikeRuleFor
import io.github.giova.metroceara.data.BikeBoarding
import io.github.giova.metroceara.data.bikeBoarding
import io.github.giova.metroceara.data.nowDayOfWeek
import io.github.giova.metroceara.data.Regras
import io.github.giova.metroceara.data.ScheduleStore
import io.github.giova.metroceara.data.MondayReturn
import io.github.giova.metroceara.data.StopReturn
import io.github.giova.metroceara.data.Station
import io.github.giova.metroceara.data.formatTime
import io.github.giova.metroceara.data.vehicleName
import io.github.giova.metroceara.data.isSundayToday
import io.github.giova.metroceara.data.minutesUntil
import io.github.giova.metroceara.ui.theme.routeColor
import kotlin.math.roundToInt

@Composable
fun HomeStationCard(
    state: HomeStation,
    departures: List<HomeDeparture>,
    now: Int,
    onUseLocation: () -> Unit,
    onOpenStation: (Station) -> Unit,
    /** "Escolher minha estação", sem a localização, e "Trocar", na escolhida. */
    onPickStation: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    showRefresh: Boolean = true,
    /** O que a pessoa ligou em "Conte sobre você": bike, meia, acessibilidade. */
    extras: HomeCardExtras = HomeCardExtras(),
    /** Compacto: só nome, linha e distância; tocar abre ([onExpand]). */
    compact: Boolean = false,
    onExpand: () -> Unit = {},
    /** Sem estação conhecida, debaixo do convite: a última viagem. */
    footer: (@Composable () -> Unit)? = null,
    /** O jeito de mostrar os horários e a viagem da pessoa na estação aberta. */
    styled: StationStyle = StationStyle(),
) {
    val showSource by DevLog.showSource.collectAsState()
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        when (state) {
            is HomeStation.Idle -> Invitation(
                message = stringResource(R.string.home_invite),
                actionLabel = stringResource(R.string.home_use_location),
                onAction = onUseLocation,
                onPickStation = onPickStation,
            )

            is HomeStation.Locating -> Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(16.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(
                    text = stringResource(R.string.home_locating),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }

            is HomeStation.Nearby -> StationSummary(
                station = state.station,
                subtitle = if (state.byWifi) {
                    stringResource(if (showSource) R.string.home_by_wifi else R.string.home_at_station)
                } else {
                    stringResource(
                        if (compact) R.string.distance_straight else R.string.home_distance,
                        formatDistance(state.distanceMeters),
                    )
                },
                icon = Icons.Filled.MyLocation,
                departures = departures,
                now = now,
                onRefresh = onUseLocation.takeIf { showRefresh },
                onClick = { if (compact) onExpand() else onOpenStation(state.station) },
                extras = extras,
                compact = compact,
                styled = styled,
                hereLabel = stringResource(R.string.station_here).takeIf { state.byWifi || state.distanceMeters <= extras.hereMeters },
            )

            is HomeStation.Pinned -> StationSummary(
                station = state.station,
                subtitle = stringResource(R.string.home_your_station),
                onChange = onPickStation,
                icon = Icons.Filled.Star,
                departures = departures,
                now = now,
                onRefresh = null,
                onClick = { if (compact) onExpand() else onOpenStation(state.station) },
                extras = extras,
                compact = compact,
                styled = styled,
            )

            is HomeStation.Unavailable -> Invitation(
                message = when (state.reason) {
                    HomeStation.Reason.PERMISSION_DENIED -> stringResource(R.string.home_denied)
                    HomeStation.Reason.NO_FIX -> stringResource(R.string.home_no_fix)
                },
                actionLabel = stringResource(R.string.home_try_again),
                onAction = onUseLocation,
                onPickStation = onPickStation,
            )
        }
        footer?.let { Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { it() } }
    }
}

@Composable
private fun Invitation(message: String, actionLabel: String, onAction: () -> Unit, onPickStation: (() -> Unit)?) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(text = message, style = MaterialTheme.typography.bodyMedium)
        Button(
            onClick = onAction,
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(text = actionLabel, modifier = Modifier.padding(start = 8.dp))
        }
        // Quem não quer dar a localização também vê horário.
        onPickStation?.let {
            Text(
                text = stringResource(R.string.home_pick_station),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp).clickable(onClick = it).padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun StationSummary(
    station: Station,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    departures: List<HomeDeparture>,
    now: Int,
    onRefresh: (() -> Unit)?,
    onClick: () -> Unit,
    extras: HomeCardExtras,
    compact: Boolean = false,
    styled: StationStyle = StationStyle(),
    /** "Você está aqui" no trilho, só de quem está perto; senão, o nome da estação. */
    hereLabel: String? = null,
    /** "Trocar", ao lado de "Sua estação". */
    onChange: (() -> Unit)? = null,
) {
    if (compact) {
        CompactSummary(station, subtitle, icon, onRefresh, onClick)
        return
    }
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            // Com peso, o texto nunca toma o lugar do botão de atualizar (com a letra em 130% ele sumia).
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                // Nome comprido ou letra grande: a linha passa para baixo, inteira.
                FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = station.stopName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 8.dp).asHeading(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(
                            Modifier
                                .padding(end = 8.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(routeColor(station.routeColor)),
                        )
                        Text(text = station.routeName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    onChange?.let {
                        Text(
                            text = stringResource(R.string.home_change_station),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = it).padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            if (onRefresh != null) {
                IconButton(onClick = onRefresh, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.widget_refresh),
                    )
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 12.dp),
        ) {
            val sunday = remember(now) { isSundayToday() }
            val day = remember(now) { ScheduleStore.today() }
            // Domingo com operação anunciada pelo Metrofor: a notícia dela, no topo, já explica.
            // Sem ela, nenhum horário: só o aviso e a hora em que o metrô volta na segunda.
            val sundayOff = sunday && Regras.current.operations[day] == null
            if (sundayOff) {
                val monday = remember(station.stopId, station.routeId, day) { extras.mondayReturn(station) }
                SundayNotice(modifier = Modifier.padding(bottom = 6.dp), text = sundayOffText(LocalContext.current, monday))
            }
            val announced = Regras.current.stopped(day, station.routeName)
            // Sem aviso, mas sem viagem nenhuma da linha na grade de hoje: também só a volta.
            val offInGrade = remember(station.routeId, day) { extras.offToday(station) }
            val lineOff = !sundayOff && !announced && offInGrade
            val stopped = announced || lineOff
            if (stopped) {
                // Linha parada hoje: sem horário de hoje, só quando ela volta (25/12/2026).
                val back = remember(station.stopId, station.routeId, day) { extras.stopReturn(station) }
                SundayNotice(modifier = Modifier.padding(bottom = 6.dp), text = stopReturnText(LocalContext.current, back, announced))
            }
            StyledDepartures(
                styled = styled,
                station = station,
                hereLabel = hereLabel ?: station.stopName,
                // Domingo sem operação: nenhum horário, só a viagem, sem previsão.
                departures = if (sundayOff || stopped) emptyList() else departures,
                now = now,
            )
            // No domingo há só operação especial: com ela anunciada mas sem regra de bike,
            // o aviso diz que não se sabe; sem operação anunciada, já há o aviso de domingo
            // (a grade de domingo comum vem igual à de dia útil). Sem mais partidas hoje,
            // "pode embarcar" não faria sentido.
            val runningToday = departures.any { it.departure?.tomorrow == false }
            val bikeRule = bikeRuleFor(station.stopName, station.routeName)
            val known = !sunday || bikeRule?.special == true
            if (extras.bike && runningToday && !stopped && bikeRule != null && (known || Regras.current.operations[day] != null)) {
                val boarding = remember(now, bikeRule, known) {
                    if (known) bikeBoarding(bikeRule, nowDayOfWeek(), now) else BikeBoarding.UNKNOWN
                }
                var week by rememberSaveable { mutableStateOf(false) }
                BikeBoardingNotice(
                    rule = boarding,
                    vehicle = vehicleName(station.routeName),
                    modifier = Modifier.clickable { week = true }.padding(top = 6.dp, bottom = 4.dp),
                    opens = true,
                )
                if (week) {
                    BikeRuleDialog(
                        station = station,
                        // Num dia especial, a regra da semana não vale: diz a de hoje.
                        today = boarding.takeIf { bikeRule.special || !known },
                        onHide = { extras.onHideBikeRule(station.routeName) },
                        onDismiss = { week = false },
                    )
                }
            }
            if (extras.halfFare) {
                Regras.current.fare(station.routeName)?.let { fare ->
                    Text(
                        text = "🎫 " + stringResource(R.string.station_fare, fare),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    if (Regras.current.fareGuide != null) {
                        Text(
                            text = stringResource(R.string.station_fare_guide),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = extras.onOpenFareGuide).padding(vertical = 4.dp),
                        )
                    }
                }
            }
            if (extras.access) {
                // Tocar abre a estação, onde estão o elevador, a rampa e o "Conte pra gente".
                StationAccessLine(
                    access = Regras.current.station(station.stopId, station.stopName)?.access,
                    wheelchair = true,
                    onOpen = onClick,
                )
            }
        }
    }
}

/**
 * A estação compacta (2ª e 3ª da tela inicial): nome, linha e distância numa linha,
 * e cada sentido numa linha curta com o tempo que falta. Domingo sem operação,
 * nenhum horário: só "Voltam segunda às HH:MM".
 */
@Composable
private fun CompactSummary(
    station: Station,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onRefresh: (() -> Unit)?,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            val name = @Composable { modifier: Modifier ->
                Text(
                    text = station.stopName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = modifier.asHeading(),
                )
            }
            val dot = @Composable { modifier: Modifier ->
                Spacer(modifier.size(8.dp).clip(CircleShape).background(routeColor(station.routeColor)))
            }
            val big = bigText()
            val line = @Composable { modifier: Modifier ->
                Text(
                    text = "${station.routeName} · $subtitle",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = modifier,
                    maxLines = if (big) Int.MAX_VALUE else 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            if (big) {
                // Letra grande: a linha e a distância embaixo do nome; ao lado, viravam "Linha Nordest…".
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    name(Modifier)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        dot(Modifier.padding(end = 8.dp))
                        line(Modifier.weight(1f))
                    }
                }
            } else {
                name(Modifier.padding(start = 8.dp))
                dot(Modifier.padding(horizontal = 6.dp))
                line(Modifier.weight(1f))
            }
            if (onRefresh != null) {
                IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.widget_refresh), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/** O que entra no cartão da estação conforme "Conte sobre você". */
data class HomeCardExtras(
    val bike: Boolean = false,
    val halfFare: Boolean = false,
    val access: Boolean = false,
    val onOpenFareGuide: () -> Unit = {},
    /** "Não levo bike", na janela da regra; recebe a linha, para o aviso dizer metrô ou VLT. */
    val onHideBikeRule: (String) -> Unit = {},
    /** Como a linha volta na segunda, para o aviso de domingo. */
    val mondayReturn: (Station) -> MondayReturn = { MondayReturn.Unknown },
    /** Linha parada hoje: quando ela volta. */
    val stopReturn: (Station) -> StopReturn = { StopReturn.Unknown },
    /** A grade de hoje não tem viagem nenhuma da linha (o VLT Aeroporto, no sábado). */
    val offToday: (Station) -> Boolean = { false },
    /** Até esta distância, o trilho diz "Você está aqui". */
    val hereMeters: Int = 0,
)

private fun formatDistance(meters: Double): String =
    if (meters < 1000) "${meters.roundToInt()} m" else "%.1f km".format(meters / 1000)
