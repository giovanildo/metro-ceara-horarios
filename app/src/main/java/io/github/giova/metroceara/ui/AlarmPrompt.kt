package io.github.giova.metroceara.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.JourneyPlanner
import io.github.giova.metroceara.data.Place
import io.github.giova.metroceara.data.Station
import io.github.giova.metroceara.data.formatTime
import io.github.giova.metroceara.trip.ActiveTrip
import io.github.giova.metroceara.trip.TripNotifications
import kotlin.math.roundToInt

/** "Quer que eu avise a hora de descer?": na segunda olhada do dia na mesma estação. */
@Composable
fun AlarmQuestionCard(onYes: () -> Unit, onNo: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.ask_alarm_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.ask_alarm_text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Button(onClick = onYes) { Text(stringResource(R.string.ask_alarm_yes)) }
                TextButton(onClick = onNo) { Text(stringResource(R.string.not_now)) }
            }
        }
    }
}

/** O aviso está ligado, com o trajeto recolhido: o resto do app fica livre. */
@Composable
fun TripCard(trip: ActiveTrip, voice: Boolean, onOpen: () -> Unit, onStop: () -> Unit) {
    val context = LocalContext.current
    val plan = trip.plan
    val name = plan.journey?.finalName ?: JourneyPlanner.plainName(plan.destination.name)
    val arrival = if (plan.transfer == null) trip.progress.arrivalMinutes.roundToInt() else plan.journey?.arrival ?: plan.destination.scheduled
    var confirmStop by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Alarm, contentDescription = null)
                Text(
                    (if (plan.simulated) stringResource(R.string.trip_sim) + " · " else "") + stringResource(R.string.trip_card_title, name),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = listOfNotNull(
                    stringResource(R.string.trip_card_arrival, formatTime(arrival)),
                    TripNotifications.quietState(context, trip),
                    stringResource(if (voice) R.string.trip_card_voice else R.string.trip_card_quiet),
                ).joinToString(" "),
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpen) { Text(stringResource(R.string.trip_see_route)) }
                TextButton(onClick = { confirmStop = true }) { Text(stringResource(R.string.trip_stop_short)) }
            }
        }
    }
    if (confirmStop) StopTripDialog(onStop = onStop, onDismiss = { confirmStop = false })
}

/** "Encerrar?": sem ela, um toque sem querer tira o aviso de descer. */
@Composable
fun StopTripDialog(onStop: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_stop_title)) },
        text = { Text(stringResource(R.string.trip_stop_text)) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onStop()
            }) { Text(stringResource(R.string.trip_stop_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.trip_stop_keep)) } },
    )
}

/** Um destino provável para o aviso: um lugar guardado ([place]) ou uma viagem recente. */
class AlarmTarget(val origin: Station, val view: RouteView, val place: Place?)

/** "Onde você vai descer?": os destinos prováveis e "Outra estação". [targets] nulo = procurando. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmTargetSheet(
    from: String,
    targets: List<AlarmTarget>?,
    onPick: (Station, RouteView) -> Unit,
    onOther: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
        ) {
            Text(stringResource(R.string.alarm_where_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.asHeading())
            Text(stringResource(R.string.alarm_where_from, from), style = MaterialTheme.typography.bodyMedium)
            targets.orEmpty().forEach { target ->
                val arrival = formatTime(target.view.itinerary.legs.last().arrival)
                val what = when (target.place) {
                    Place.WORK -> R.string.alarm_where_work
                    Place.HOME -> R.string.alarm_where_home
                    null -> R.string.alarm_where_recent
                }
                TargetRow(
                    icon = when (target.place) {
                        Place.WORK -> Icons.Outlined.Work
                        Place.HOME -> Icons.Outlined.Home
                        null -> Icons.Outlined.History
                    },
                    title = target.view.destinationName,
                    // Com integração, avisa em cada descida.
                    text = stringResource(what, arrival) + if (target.view.legs.size > 1) {
                        " · " + stringResource(R.string.alarm_where_transfer, target.view.legs.first().toName)
                    } else "",
                ) { onPick(target.origin, target.view) }
            }
            TargetRow(Icons.Outlined.Search, stringResource(R.string.alarm_where_other), null, onOther)
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.alarm_where_cancel)) }
        }
    }
}

@Composable
private fun TargetRow(icon: ImageVector, title: String, text: String?, onClick: () -> Unit) {
    Surface(onClick = onClick, tonalElevation = 2.dp, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(16.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                text?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
