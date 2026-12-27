package io.github.giova.metroceara.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.Regras
import io.github.giova.metroceara.data.Route
import io.github.giova.metroceara.data.WeekPlan
import io.github.giova.metroceara.data.formatTime
import io.github.giova.metroceara.data.vehicleName
import io.github.giova.metroceara.ui.theme.routeColor

/** "A semana" com todas as linhas, já calculada (fora da main). */
data class WeekView(
    val today: String,
    val days: List<WeekPlan.Day>,
    /** A linha e a estação da pessoa, para a tabela de sábado. */
    val myLineId: String?,
    val myPlace: String?,
    val saturday: List<WeekPlan.Interval>?,
    val share: String,
)

/** Os 7 dias seguintes, um embaixo do outro; tocar abre como fica cada linha. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekScreen(view: WeekView, routes: List<Route>, startAt: String?, onBack: () -> Unit) {
    var open by rememberSaveable(startAt) { mutableStateOf(startAt) }
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.week_title), modifier = Modifier.asHeading()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            Text(
                stringResource(R.string.week_intro, WeekPlan.span(view.today)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    view.days.forEachIndexed { i, day ->
                        if (i > 0) HorizontalDivider()
                        // Domingo comum, dia normal e feriado ainda sem aviso: não há linha por linha para abrir.
                        val opens = day.kind != WeekPlan.Kind.NORMAL && day.kind != WeekPlan.Kind.HOLIDAY &&
                            (day.kind != WeekPlan.Kind.STOPPED || Regras.current.operations[day.date] != null)
                        val isOpen = opens && open == day.date
                        val state = stringResource(if (isOpen) R.string.special_days_is_open else R.string.special_days_is_closed)
                        WeekDayRow(
                            day,
                            modifier = if (!opens) Modifier else Modifier
                                .semantics { stateDescription = state }
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = stringResource(if (isOpen) R.string.special_days_close else R.string.special_days_open),
                                ) { open = if (isOpen) null else day.date },
                            end = if (opens) ({ ExpandIcon(isOpen) }) else null,
                        )
                        if (isOpen) OpenDay(day, view, routes)
                    }
                    HorizontalDivider()
                    WeekShareButton(context, view.share)
                }
            }
            Text(
                stringResource(R.string.week_source),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OpenDay(day: WeekPlan.Day, view: WeekView, routes: List<Route>) {
    val context = LocalContext.current
    val op = Regras.current.operations[day.date]
    val table = view.saturday?.takeIf { day.kind == WeekPlan.Kind.SATURDAY }
    // A linha da tabela já está nela; no dia em que nada circula, a lista não diz nada.
    val rows = if (day.kind == WeekPlan.Kind.STOPPED) emptyList() else day.lines.filter { table == null || it.first.id != view.myLineId }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            if (table != null) {
                val mine = routes.firstOrNull { it.id == view.myLineId }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    mine?.let { Box(Modifier.size(10.dp).clip(CircleShape).background(routeColor(it.colorHex))) }
                    Text(stringResource(R.string.week_table_title, mine?.name.orEmpty(), view.myPlace.orEmpty()),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                TableRow(stringResource(R.string.week_table_every, vehicleName(mine?.name.orEmpty())),
                    stringResource(R.string.week_table_week), stringResource(R.string.week_table_saturday), header = true)
                table.forEach { TableRow(it.period, it.weekday, it.saturday, header = false) }
                HorizontalDivider(Modifier.padding(top = 6.dp))
            }
            if (rows.any { it.second.hours != null }) {
                Text(
                    stringResource(if (day.kind == WeekPlan.Kind.EARLY) R.string.week_last else R.string.special_days_hours),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            rows.forEach { (line, state) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    // A linha e como ela fica se ouvem juntas.
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics(mergeDescendants = true) {},
                ) {
                    routes.firstOrNull { it.id == line.id }?.let { Box(Modifier.size(10.dp).clip(CircleShape).background(routeColor(it.colorHex))) }
                    Text(line.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(lineText(line, state, day), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                }
            }
            op?.let {
                if (rows.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(it.title, style = MaterialTheme.typography.bodyMedium)
                it.link?.let { link ->
                    TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) } }) {
                        Text(stringResource(R.string.special_days_news))
                    }
                }
            }
        }
    }
}

@Composable
private fun lineText(line: WeekPlan.Line, state: WeekPlan.LineDay, day: WeekPlan.Day): String {
    val hours = state.hours
    return when {
        state.kind == WeekPlan.Kind.STOPPED -> state.until?.let {
            stringResource(if (line.name.startsWith("Linha")) R.string.week_stopped_f else R.string.week_stopped_m, it)
        } ?: stringResource(R.string.week_off)
        hours != null -> if (day.kind == WeekPlan.Kind.EARLY) formatTime(hours.second) else "${formatTime(hours.first)} às ${formatTime(hours.second)}"
        state.kind == WeekPlan.Kind.SATURDAY -> state.onlyUntil?.let { stringResource(R.string.week_only_until, formatTime(it)) }
            ?: stringResource(R.string.week_other_times)
        state.kind == WeekPlan.Kind.SPECIAL -> stringResource(R.string.week_see_news)
        day.kind == WeekPlan.Kind.SATURDAY -> stringResource(R.string.week_same)
        else -> stringResource(R.string.week_normal)
    }
}

@Composable
private fun TableRow(period: String, week: String, saturday: String, header: Boolean) = Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).semantics(mergeDescendants = true) {},
) {
    val style = if (header) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium
    Text(period, style = style, modifier = Modifier.weight(1.4f))
    Text(week, style = style, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    Text(saturday, style = style, textAlign = TextAlign.End, fontWeight = if (header) null else FontWeight.Bold, modifier = Modifier.weight(0.8f))
}
