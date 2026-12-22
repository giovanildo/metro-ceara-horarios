package io.github.giova.metroceara.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.giova.metroceara.data.ShortNotice
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.DayType
import io.github.giova.metroceara.data.MetroforNews
import io.github.giova.metroceara.data.Regras
import io.github.giova.metroceara.data.ShareTexts
import io.github.giova.metroceara.data.ScheduleSource
import io.github.giova.metroceara.data.NoticeDays
import io.github.giova.metroceara.data.ScheduleStore
import io.github.giova.metroceara.data.isSundayWithoutService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Diz de onde vêm os horários na tela. A grade de um dia útil comum é igual à
 * do dia útil anterior: a de outro dia do mesmo tipo só preocupa (e só aí vira
 * aviso) quando o Metrofor anunciou operação especial para hoje. Num domingo
 * sem operação, a tela mostra a grade de segunda.
 */
@Composable
fun scheduleStatusText(source: ScheduleSource, syncing: Boolean): String {
    val step = ScheduleStore.syncStep.collectAsState().value
    if (syncing) return when (step) {
        ScheduleStore.STEP_MIRROR -> stringResource(R.string.schedule_syncing_mirror)
        ScheduleStore.STEP_MIRROR_FIRST -> stringResource(R.string.schedule_syncing_first)
        in 2..3 -> stringResource(R.string.schedule_syncing_retry, step)
        else -> stringResource(R.string.schedule_syncing)
    }
    // Data e hora da última vez que a grade em uso veio do Metrofor, sempre que houver.
    val stamp = source.syncedAt.takeIf { it > 0 }?.let { syncStamp(it) }
    val lastSync = stamp?.let { " " + stringResource(R.string.schedule_last_sync, it) }.orEmpty()
    return when {
        isSundayWithoutService() ->
            stringResource(R.string.schedule_day_type, stringResource(R.string.day_type_weekday)) + lastSync
        scheduleStatusIsEarly(source) -> stringResource(R.string.schedule_before_feed) + lastSync
        // A cópia que a tarefa leu do Metrofor naquela hora é a grade dele: mesma frase de sempre.
        source.kind == ScheduleSource.Kind.TODAY && stamp != null && source.mirror && !source.relayed ->
            if (source.metroforOkAt > 0) {
                stringResource(R.string.schedule_today_mirror_since, formatClock(source.syncedAt), syncStamp(source.metroforOkAt))
            } else {
                stringResource(R.string.schedule_today_mirror, formatClock(source.syncedAt))
            }
        source.kind == ScheduleSource.Kind.TODAY && stamp != null -> stringResource(R.string.schedule_today, stamp)
        source.kind == ScheduleSource.Kind.SAME_DAY_TYPE && specialToday() ->
            stringResource(R.string.schedule_special_missing) + lastSync
        source.kind != ScheduleSource.Kind.BUNDLED -> {
            val dayType = stringResource(
                when (ScheduleStore.todayType()) {
                    DayType.SATURDAY -> R.string.day_type_saturday
                    DayType.SUNDAY -> R.string.day_type_sunday
                    DayType.WEEKDAY -> R.string.day_type_weekday
                },
            )
            if (stamp != null) stringResource(R.string.schedule_day_type_synced, dayType, stamp)
            else stringResource(R.string.schedule_day_type, dayType)
        }
        ScheduleStore.metroforRefused -> stringResource(R.string.schedule_bundled_refused)
        else -> stringResource(R.string.schedule_bundled)
    }
}

/** "28/11 às 14:10" (com o ano, se não for o deste ano), no horário de Fortaleza. */
@Composable
internal fun syncStamp(millis: Long): String {
    val zone = TimeZone.getTimeZone("America/Fortaleza")
    val year = SimpleDateFormat("yyyy", Locale.US).apply { timeZone = zone }
    val sameYear = year.format(Date(millis)) == year.format(Date())
    val day = SimpleDateFormat(if (sameYear) "dd/MM" else "dd/MM/yyyy", Locale.US)
        .apply { timeZone = zone }
        .format(Date(millis))
    return stringResource(R.string.schedule_stamp, day, formatClock(millis))
}

/** Em vermelho só o que pede atenção: a grade do APK, ou dia especial sem a grade do dia. */
internal fun scheduleStatusIsWarning(source: ScheduleSource): Boolean = !isSundayWithoutService() && when (source.kind) {
    ScheduleSource.Kind.TODAY -> false
    ScheduleSource.Kind.SAME_DAY_TYPE -> specialToday()
    else -> true
}

/** Antes das 00:40, sem a grade de hoje: é só esperar, não é falta de internet. */
internal fun scheduleStatusIsEarly(source: ScheduleSource): Boolean =
    source.kind != ScheduleSource.Kind.TODAY && ScheduleStore.beforeFeedTime()

private fun specialToday(): Boolean = Regras.current.operations[ScheduleStore.today()] != null

/**
 * Linha de status dos horários. Sem botão de baixar de novo: o app baixa a
 * grade do dia sozinho, toda vez que é aberto.
 */
@Composable
fun ScheduleStatus(
    source: ScheduleSource,
    syncing: Boolean,
    modifier: Modifier = Modifier,
) {
    val warning = scheduleStatusIsWarning(source) && !scheduleStatusIsEarly(source)
    // No dia normal, só o ícone com a data e a hora do último download: a frase
    // inteira, ao lado das notícias do Metrofor, parecia mais uma notícia.
    // A cópia feita com o Metrofor recusando vai com a frase inteira: a pessoa precisa saber.
    val compact = !syncing && !warning && !scheduleStatusIsEarly(source) && source.syncedAt > 0 && (!source.mirror || source.relayed)
    val color = if (syncing || !warning) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
    val fullText = scheduleStatusText(source, syncing)
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = fullText },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (compact) {
            Icon(
                Icons.Outlined.Update,
                contentDescription = null,
                tint = color,
                modifier = Modifier.padding(end = 6.dp).size(16.dp),
            )
        }
        Text(
            text = if (compact) syncStamp(source.syncedAt) else fullText,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            modifier = Modifier.weight(1f),
        )
        if (syncing) {
            CircularProgressIndicator(
                modifier = Modifier.padding(12.dp).size(20.dp),
                strokeWidth = 2.dp,
            )
        }
    }
}

internal fun formatClock(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("America/Fortaleza") }
        .format(Date(millis))

/**
 * A notícia do Metrofor que explica por que hoje (ou num dos próximos dias) o horário
 * é outro (feriado, ENEM, eleição): a manchete, com a fonte e os dias na frente
 * ("Metrofor, domingo (8/11) e domingo (15/11):"). Tocar abre a notícia no
 * navegador, no site do Metrofor.
 */
@Composable
fun MetroforNotices(
    notices: List<ScheduleStore.Notice>,
    modifier: Modifier = Modifier,
    /**
     * As linhas da pessoa (estações perto, Casa, Trabalho), para pôr em uma linha só o
     * aviso que não a afeta ([ShortNotice]); null = sempre inteiro.
     */
    myLines: Set<String>? = null,
) {
    val context = LocalContext.current
    notices.forEach { notice ->
        val short = myLines?.let { mine -> ShortNotice.of(notice.days.mapNotNull { Regras.current.operations[it] }, mine) }
        if (short != null) {
            ShortNoticeLine(notice, short, modifier)
            return@forEach
        }
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(stringResource(R.string.notice_days, NoticeDays.label(notice.days, ScheduleStore.today())))
                }
                append(" ")
                append(notice.title)
                if (notice.link != null) append(" ›")
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = modifier.then(
                notice.link?.let { link ->
                    Modifier.clickable {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                    }
                } ?: Modifier,
            ),
        )
        // O aviso pronto para mandar a um grupo (só o que muda o horário).
        noticeShareText(notice)?.let { text -> ShareTextButton(text = { text }) }
    }
}

/** "Hoje: sem VLT em Sobral e no Cariri ›"; tocar abre o aviso inteiro, com o link e o compartilhar. */
@Composable
private fun ShortNoticeLine(notice: ScheduleStore.Notice, short: String, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val days = if (notice.isToday) stringResource(R.string.notice_today)
    else NoticeDays.label(notice.days, ScheduleStore.today()).replaceFirstChar { it.uppercase() }
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$days:") }
            append(" $short ›")
        },
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 4.dp),
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.notice_title)) },
            text = { Column { MetroforNotices(listOf(notice)) } },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.sources_close)) } },
        )
    }
}

/**
 * As últimas notícias do Metrofor, para quem escolheu "Todas as notícias" nas
 * Configurações: "Metrofor, 26/11: manchete ›". Tocar abre a notícia no navegador.
 */
@Composable
fun MetroforNewsList(news: List<MetroforNews>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val today = ScheduleStore.today()
    val yesterday = ScheduleStore.daysAgo(1)
    news.forEach { item ->
        val day = when (item.day) {
            today -> stringResource(R.string.news_today)
            yesterday -> stringResource(R.string.news_yesterday)
            else -> item.day.split("-").let { (_, m, d) -> "${d.toInt()}/${m.toInt()}" }
        }
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(stringResource(R.string.notice_days, day)) }
                append(" ")
                append(item.title)
                if (item.link != null) append(" ›")
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = modifier.then(
                item.link?.let { link ->
                    Modifier.clickable {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                    }
                } ?: Modifier,
            ),
        )
    }
}

/** O texto de compartilhar de um aviso: horário por linha só se for igual em todos os dias dele. */
private fun noticeShareText(notice: ScheduleStore.Notice): String? {
    val rules = Regras.current
    val ops = notice.days.mapNotNull { rules.operations[it] }
    val op = ops.firstOrNull()?.takeUnless { it.normal } ?: return null
    val sameHours = ops.all { it.hoursByLine == op.hoursByLine }
    return ShareTexts.operation(notice.days, if (sameHours) op else op.copy(hoursByLine = emptyList()),
        rules.bikeSpecialDays[notice.days.first()])
}
