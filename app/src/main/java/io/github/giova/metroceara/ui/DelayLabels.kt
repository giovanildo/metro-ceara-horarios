package io.github.giova.metroceara.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.DelayNote
import io.github.giova.metroceara.data.DelayNotes
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.LivePassage
import io.github.giova.metroceara.data.ScheduleRepository
import io.github.giova.metroceara.data.Station
import io.github.giova.metroceara.data.formatTime
import io.github.giova.metroceara.trip.LiveDelays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** As passagens medidas agora, só com a tela inicial aberta e uma estação da Linha Sul nela. */
@Composable
internal fun rememberLivePassages(covered: Boolean): List<LivePassage> {
    val testing by DevLog.showDelays.collectAsState()
    val on = covered && LiveDelays.shown(testing)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val passages by produceState(emptyList<LivePassage>(), on, lifecycle) {
        value = emptyList()
        if (!on) return@produceState
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                // Sem internet, a última resposta continua até a medida ficar velha ([DelayNotes]).
                withContext(Dispatchers.IO) { LiveDelays.fetch() }?.let { value = it }
                delay(LiveDelays.REFRESH_MILLIS)
            }
        }
    }
    return passages
}

/** As partidas de [station] com o que foi medido de cada metrô. */
@Composable
internal fun rememberDelays(
    repo: ScheduleRepository, station: Station?, departures: List<HomeDeparture>, live: List<LivePassage>, now: Int,
): List<HomeDeparture> {
    val noted = remember(repo, station, departures, live, now) {
        if (station == null || live.isEmpty() || !LiveDelays.covers(station.routeName)) return@remember departures
        departures.map { item ->
            item.copy(
                delay = DelayNotes.of(
                    live, station.routeName, item.headsign, repo.stops(station.routeId, item.directionId), station.stopId,
                    next = item.departure?.takeUnless { it.tomorrow }?.minutes, nowMillis = System.currentTimeMillis(),
                ) { from, to -> repo.timetable.trips(station.routeId, from, to) },
            )
        }
    }
    // No registro de testes, o que a tela disse, para comparar com a hora em que o metrô chegou.
    val notes = noted.map { it.headsign to it.delay }
    LaunchedEffect(notes) {
        for ((headsign, note) in notes) if (note != null) DevLog.log(
            "live_delay", "here" to station?.stopName, "dir" to headsign, "kind" to note.kind.name, "delay" to note.delay,
            "from" to note.station, "from_at" to note.passedAt, "scheduled" to note.scheduledHere,
        )
    }
    return noted
}

private data class DelayColors(val background: Color, val content: Color)

/** Cores próprias, iguais no claro e no escuro; a de adiantado é a mais forte: faz perder o metrô. */
private fun colorsOf(kind: DelayNote.Kind) = when (kind) {
    DelayNote.Kind.LATE, DelayNote.Kind.STILL_COMING -> DelayColors(Color(0xFFFFE2B0), Color(0xFF5C3700))
    DelayNote.Kind.EARLY, DelayNote.Kind.PASSED -> DelayColors(Color(0xFF4A2380), Color.White)
    DelayNote.Kind.ON_TIME -> DelayColors(Color(0xFFCFEED6), Color(0xFF0F4A22))
}

@Composable
private fun badgeText(note: DelayNote): String = when (note.kind) {
    DelayNote.Kind.LATE, DelayNote.Kind.STILL_COMING -> stringResource(R.string.delay_late, note.delay)
    DelayNote.Kind.EARLY -> stringResource(R.string.delay_early, abs(note.delay))
    DelayNote.Kind.ON_TIME -> stringResource(R.string.delay_on_time)
    DelayNote.Kind.PASSED -> stringResource(R.string.delay_passed)
}

/** "+6 min", "−3 min", "no horário" ou "já passou", ao lado do horário do Metrofor. */
@Composable
internal fun DelayBadge(note: DelayNote, modifier: Modifier = Modifier) {
    val colors = colorsOf(note.kind)
    val spoken = when (note.kind) {
        DelayNote.Kind.LATE, DelayNote.Kind.STILL_COMING -> stringResource(R.string.delay_late_spoken, note.delay)
        DelayNote.Kind.EARLY -> stringResource(R.string.delay_early_spoken, abs(note.delay))
        else -> badgeText(note)
    }
    Surface(
        shape = RoundedCornerShape(8.dp), color = colors.background, contentColor = colors.content,
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
    ) {
        Text(
            badgeText(note), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun factText(note: DelayNote): String {
    val time = formatTime(note.passedAt)
    return when {
        note.stoppedHere && note.kind == DelayNote.Kind.ON_TIME -> stringResource(R.string.delay_stopped, time)
        note.stoppedHere -> stringResource(if (note.delay > 0) R.string.delay_stopped_late else R.string.delay_stopped_early, time, abs(note.delay))
        note.here -> stringResource(R.string.delay_fact_here, time, abs(note.delay))
        note.kind == DelayNote.Kind.ON_TIME || note.delay == 0 -> stringResource(R.string.delay_fact, note.station, time)
        note.delay > 0 -> stringResource(R.string.delay_fact_late, note.station, time, note.delay)
        else -> stringResource(R.string.delay_fact_early, note.station, time, abs(note.delay))
    }
}

/** O que foi medido, embaixo do sentido. [badge]: no jeito em frases, a etiqueta vem junto. */
@Composable
internal fun DelayLine(item: HomeDeparture, badge: Boolean = false) {
    val note = item.delay ?: return
    val fact = factText(note)
    if (note.kind == DelayNote.Kind.STILL_COMING) {
        val colors = colorsOf(note.kind)
        Surface(
            shape = RoundedCornerShape(11.dp), color = Color(0xFFFFF6E2), contentColor = colors.content,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(if (note.stoppedHere) R.string.delay_arrived else R.string.delay_coming, formatTime(note.scheduledHere)),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    )
                    DelayBadge(note)
                }
                Text(AnnotatedString.fromHtml(fact), style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }
    val lead = when {
        // Já parou aqui: "saia antes" não serve mais, e o fato diz tudo.
        note.stoppedHere -> null
        note.kind == DelayNote.Kind.EARLY -> stringResource(if (note.maybeGone) R.string.delay_maybe_gone else R.string.delay_early_lead)
        note.kind == DelayNote.Kind.PASSED && !note.here -> stringResource(R.string.delay_passed_lead)
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
        if (badge) DelayBadge(note)
        Text(
            AnnotatedString.fromHtml(lead?.let { "<b>$it</b> $fact" } ?: fact),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** De quem é a medida, uma vez só por estação. Tocar explica. */
@Composable
internal fun DelaySource(departures: List<HomeDeparture>) {
    // Com os dois sentidos medidos, a folha explica o que está fora do horário.
    val note = departures.mapNotNull { it.delay }.maxByOrNull { abs(it.delay) } ?: return
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = true }.padding(top = 6.dp, bottom = 4.dp)) {
        HorizontalDivider(color = LocalContentColor.current.copy(alpha = 0.2f), modifier = Modifier.padding(bottom = 8.dp))
        Text(stringResource(R.string.delay_source), style = MaterialTheme.typography.bodySmall)
        Text(
            stringResource(R.string.delay_source_more), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 4.dp),
        )
    }
    if (open) DelaySheet(note) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DelaySheet(note: DelayNote, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
        ) {
            Text(stringResource(R.string.delay_sheet_title, badgeText(note)), style = MaterialTheme.typography.titleLarge, modifier = Modifier.asHeading())
            @Composable
            fun html(id: Int, vararg args: Any) = AnnotatedString.fromHtml(stringResource(id, *args))
            SheetLine(Icons.Outlined.PhoneAndroid, html(R.string.delay_sheet_measured, note.station, formatTime(note.passedAt), formatTime(note.scheduledThere)))
            SheetLine(Icons.Outlined.Schedule, html(R.string.delay_sheet_official, formatTime(note.scheduledHere)))
            when (note.kind) {
                DelayNote.Kind.LATE, DelayNote.Kind.STILL_COMING -> SheetLine(Icons.Outlined.Info, html(R.string.delay_sheet_late))
                DelayNote.Kind.EARLY -> SheetLine(Icons.Outlined.Info, html(R.string.delay_sheet_early))
                else -> Unit
            }
            SheetLine(Icons.Outlined.Science, html(R.string.delay_sheet_test))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.delay_sheet_ok)) }
        }
    }
}
