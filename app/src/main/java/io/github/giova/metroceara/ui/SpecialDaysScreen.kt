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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.CalendarMonth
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
import io.github.giova.metroceara.data.ScheduleStore
import io.github.giova.metroceara.data.SpecialDays
import io.github.giova.metroceara.ui.theme.routeColor

/**
 * "Feriados e dias especiais" (Mais): os dias que o Metrofor anunciou, um embaixo do outro;
 * tocar abre como fica cada linha e o link da notícia ([SpecialDays]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpecialDaysScreen(
    routes: List<Route>,
    onBack: () -> Unit,
    /** O dia já aberto ("AAAA-MM-DD"), vindo do toque num aviso. */
    startAt: String? = null,
) {
    val items = SpecialDays.items(Regras.current.operations, ScheduleStore.today(), routes.map { it.name })
    var open by rememberSaveable(startAt) { mutableStateOf(items.firstOrNull { startAt in it.days }?.days?.first()) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.special_days_title), modifier = Modifier.asHeading()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            if (items.isEmpty()) {
                Empty()
            } else {
                Text(
                    stringResource(R.string.special_days_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                items.forEach { item ->
                    val key = item.days.first()
                    DayItem(item, routes, open == key) { open = if (open == key) null else key }
                }
            }
            Text(
                stringResource(R.string.special_days_sunday),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Empty() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 16.dp),
    ) {
        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(48.dp))
        Text(stringResource(R.string.special_days_none), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.special_days_none_text),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DayItem(item: SpecialDays.Item, routes: List<Route>, open: Boolean, onToggle: () -> Unit) {
    val stopped = item.kind == SpecialDays.Kind.STOPPED
    val scheme = MaterialTheme.colorScheme
    // Sem linhas nem link, não há o que abrir.
    val expandable = item.rows.isNotEmpty() || item.link != null
    val context = LocalContext.current
    val state = stringResource(if (open) R.string.special_days_is_open else R.string.special_days_is_closed)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (stopped) scheme.errorContainer else scheme.surfaceContainerHigh,
        contentColor = if (stopped) scheme.onErrorContainer else scheme.onSurface,
        border = if (item.isToday) BorderStroke(2.dp, scheme.primary) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { if (expandable) stateDescription = state }
                    .clickable(
                        enabled = expandable,
                        role = Role.Button,
                        onClickLabel = stringResource(if (open) R.string.special_days_close else R.string.special_days_open),
                        onClick = onToggle,
                    )
                    .padding(14.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 56.dp)) {
                    Text(item.weekday, style = MaterialTheme.typography.labelMedium, modifier = Modifier.spokenAs(spokenDays(item.weekday)))
                    Text(item.date, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    item.until?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                }
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(item.text, style = MaterialTheme.typography.bodyMedium)
                }
                if (expandable) {
                    Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
                }
            }
            if (open && expandable) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp)) {
                    if (item.rows.any { it.text.first().isDigit() }) {
                        Text(stringResource(R.string.special_days_hours), style = MaterialTheme.typography.bodySmall)
                    }
                    item.rows.forEach { row ->
                        HorizontalDivider(Modifier.padding(top = 6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            // A linha e como ela fica se ouvem juntas, num toque só.
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).semantics(mergeDescendants = true) {},
                        ) {
                            routes.firstOrNull { it.name == row.name }?.let {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(routeColor(it.colorHex)))
                            }
                            Text(row.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(row.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                    // As palavras do aviso: o motivo ("escala 5x2 dos funcionários") só está nelas.
                    if (item.notice != item.text) {
                        HorizontalDivider(Modifier.padding(top = 6.dp))
                        Text(item.notice, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                    }
                    item.link?.let { link ->
                        TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) } }) {
                            Text(stringResource(R.string.special_days_news))
                        }
                        item.source?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 12.dp, bottom = 6.dp))
                        }
                    }
                    noticeShareText(ScheduleStore.Notice(item.notice, item.link, item.days))?.let { text -> ShareTextButton(text = { text }) }
                }
            }
        }
    }
}
