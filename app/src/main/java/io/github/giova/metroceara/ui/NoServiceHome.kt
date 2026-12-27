package io.github.giova.metroceara.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.WeekPlan
import io.github.giova.metroceara.ui.theme.routeColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A ida de Casa ao Trabalho no dia em que o metrô volta. */
data class NoServiceTrip(val title: String, val text: String)

/**
 * O que a tela inicial diz num dia sem metrô (domingo comum, Natal, Ano-Novo ou outro em que o
 * aviso para tudo). Nenhum horário de hoje.
 */
data class NoServiceView(
    val today: String,
    /** "Voltam amanhã, segunda, a partir das 05:44." */
    val back: String,
    /** O dia da volta; `null` sem saber: não há o que planejar. */
    val backDate: String?,
    /** O motivo, fora do domingo e das festas: a manchete do aviso. */
    val reason: String?,
    val trip: NoServiceTrip?,
    /** "A semana na Linha Sul", dia a dia; vazia fora do domingo. */
    val week: List<WeekPlan.Day>,
    /** Um aviso do Metrofor muda algum dos próximos 7 dias. */
    val news: Boolean,
    val shareWeek: String,
    val shareToday: String,
) {
    val holiday: WeekPlan.Holiday? get() = WeekPlan.holiday(today).takeIf { WeekPlan.dayOfWeek(today) != 0 }
}

private val WeekPlan.Holiday.color: Color
    get() = when (this) {
        WeekPlan.Holiday.CHRISTMAS -> Color(0xFF17603F)
        WeekPlan.Holiday.NEW_YEAR -> Color(0xFF1D2B5C)
    }

private val TIME = Regex("\\d\\d:\\d\\d")

/** "Hoje não tem metrô nem VLT", quando volta e o botão de planejar esse dia. */
@Composable
fun NoServiceCard(
    view: NoServiceView,
    /** "São Benedito · Linha Sul"; `null` sem estação: o convite para escolher. */
    station: String?,
    stationColor: String?,
    /** "Trocar", na estação escolhida à mão, ou "Escolher minha estação". */
    onPickStation: (() -> Unit)?,
    onOpenNotice: () -> Unit,
    onPlan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val holiday = view.holiday
    val scheme = MaterialTheme.colorScheme
    val content = if (holiday != null) Color.White else scheme.onPrimaryContainer
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = holiday?.color ?: scheme.primaryContainer,
        contentColor = content,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            holiday?.let { HolidayDrawing(it) }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = if (holiday == null) 16.dp else 8.dp)) {
                holiday?.let { Text(it.greeting, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                Text(
                    stringResource(R.string.no_service_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.asHeading(),
                )
                Text(
                    buildAnnotatedString {
                        var from = 0
                        TIME.findAll(view.back).forEach {
                            append(view.back.substring(from, it.range.first))
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(it.value) }
                            from = it.range.last + 1
                        }
                        append(view.back.substring(from))
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 4.dp),
                )
                FlowRow(itemVerticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    if (station != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 12.dp, top = 6.dp, bottom = 6.dp)) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(if (holiday != null) Color.White else routeColor(stationColor.orEmpty())))
                            Text(station, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                    onPickStation?.let {
                        Text(
                            stringResource(if (station != null) R.string.home_change_station else R.string.home_pick_station),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable(role = Role.Button, onClick = it).padding(vertical = 12.dp),
                        )
                    }
                }
                view.reason?.let {
                    Text(
                        buildAnnotatedString {
                            append("$it ")
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(stringResource(R.string.no_service_notice)) }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.clickable(role = Role.Button, onClick = onOpenNotice).padding(vertical = 6.dp),
                    )
                }
                view.trip?.let {
                    HorizontalDivider(color = content.copy(alpha = 0.22f), modifier = Modifier.padding(vertical = 8.dp))
                    Text(it.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(it.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.spokenAs(spokenArrows(it.text)))
                }
                view.backDate?.let { date ->
                    Button(
                        onClick = onPlan,
                        colors = if (holiday != null) ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = holiday.color)
                        else ButtonDefaults.buttonColors(),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    ) {
                        Text(
                            if (view.trip != null) stringResource(R.string.no_service_see, WeekPlan.dayName(date))
                            else stringResource(R.string.no_service_plan, WeekPlan.myDay(date)),
                        )
                    }
                }
            }
        }
    }
}

/** Um cartão só com contorno, para o que vem depois da resposta. */
@Composable
private fun OutlinedBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Surface(
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth(),
) { Column(Modifier.padding(horizontal = 16.dp), content = content) }

/** "A semana na Linha Sul": só no domingo. [line]: `null` sem saber a estação da pessoa. */
@Composable
fun WeekCard(view: NoServiceView, line: String?, onOpenDay: (String?) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    OutlinedBox(modifier) {
        Text(
            when {
                line == null -> stringResource(R.string.week_title)
                line.startsWith("Linha") -> stringResource(R.string.week_line_f, line)
                else -> stringResource(R.string.week_line_m, line)
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 14.dp).asHeading(),
        )
        Text(
            WeekPlan.span(view.today).let { if (view.news) it else stringResource(R.string.week_no_news, it) },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        view.week.forEach { day ->
            HorizontalDivider()
            // O dia normal, o domingo comum e o feriado ainda sem aviso não têm mais nada para mostrar.
            val opens = day.kind != WeekPlan.Kind.NORMAL && day.kind != WeekPlan.Kind.HOLIDAY && WeekPlan.dayOfWeek(day.date) != 0
            WeekDayRow(
                day,
                modifier = if (opens) Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.special_days_open)) { onOpenDay(day.date) }
                else Modifier,
                end = if (opens) ({ Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }) else null,
            )
        }
        HorizontalDivider()
        FlowRow(horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = { onOpenDay(null) }) { Text(stringResource(R.string.week_all_lines)) }
            // Semana sem novidade não dá mensagem para o grupo.
            if (view.news) WeekShareButton(context, view.shareWeek)
        }
    }
}

@Composable
internal fun WeekShareButton(context: Context, text: String) = TextButton(onClick = { shareArrival(context, text) }) {
    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
    Text(stringResource(R.string.week_share), modifier = Modifier.padding(start = 8.dp))
}

@Composable
private fun kindColor(kind: WeekPlan.Kind): Color = when (kind) {
    WeekPlan.Kind.NORMAL -> Color(0xFF7DBB8A)
    WeekPlan.Kind.SATURDAY -> Color(0xFF6F9BE0)
    WeekPlan.Kind.STOPPED -> Color(0xFF8B8D98)
    WeekPlan.Kind.EARLY, WeekPlan.Kind.LATE, WeekPlan.Kind.SPECIAL, WeekPlan.Kind.HOLIDAY -> Color(0xFFF0B429)
}

/** "Quinta 31/12 · Fecha mais cedo"; com letra muito grande, um embaixo do outro. */
@Composable
internal fun WeekDayRow(day: WeekPlan.Day, modifier: Modifier = Modifier, end: (@Composable () -> Unit)? = null) {
    val (name, date) = WeekPlan.dayLabel(day.dates)
    @Composable
    fun When(m: Modifier) = Column(m) {
        Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, modifier = Modifier.spokenAs(spokenDays(name.lowercase())))
        Text(date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    @Composable
    fun What(m: Modifier) = Column(m) {
        Text(day.title, style = MaterialTheme.typography.bodyLarge)
        if (day.detail.isNotEmpty()) {
            Text(day.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp),
    ) {
        Box(Modifier.size(width = 10.dp, height = 34.dp).clip(RoundedCornerShape(5.dp)).background(kindColor(day.kind)))
        if (bigText()) {
            Column(Modifier.weight(1f)) {
                When(Modifier)
                What(Modifier)
            }
        } else {
            When(Modifier.widthIn(min = 84.dp))
            What(Modifier.weight(1f))
        }
        end?.invoke()
    }
}

/** O Bicicletar perto e o passatempo: o que ainda serve num dia sem metrô. */
@Composable
fun ForTodayCard(bike: HomeBike?, onHideBike: () -> Unit, onPastimes: () -> Unit, modifier: Modifier = Modifier) {
    var explain by rememberSaveable { mutableStateOf(false) }
    OutlinedBox(modifier) {
        bike?.let {
            val distance = formatWalk(it.bike.distanceMeters)
            ForTodayRow("🚲", stringResource(if (it.fromYou) R.string.no_service_bike_you else R.string.no_service_bike_station, distance, it.bike.station.name)) {
                explain = true
            }
            HorizontalDivider()
        }
        ForTodayRow("🧩", stringResource(R.string.no_service_pastime), onPastimes)
    }
    if (explain) BikeShareDialog(onHide = onHideBike, onDismiss = { explain = false })
}

@Composable
private fun ForTodayRow(emoji: String, text: String, onClick: () -> Unit) = Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(vertical = 8.dp),
) {
    Text(emoji, style = MaterialTheme.typography.titleMedium, modifier = Modifier.spokenAs(""))
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
}

/** "Avisar alguém que hoje não tem metrô" ou, no domingo sem novidade, "Passar o app para alguém". */
@Composable
fun NoServiceShare(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    TextButton(onClick = onClick, modifier = modifier) {
        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }

/** Sem a posição da pessoa: o convite, a procura e, se não deu, por quê. */
@Composable
fun NoServiceLocation(state: HomeStation, onUseLocation: () -> Unit, modifier: Modifier = Modifier) {
    if (state is HomeStation.Nearby) return
    Column(modifier) {
        (state as? HomeStation.Unavailable)?.let {
            Text(
                stringResource(if (it.reason == HomeStation.Reason.PERMISSION_DENIED) R.string.home_denied else R.string.home_no_fix),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        val locating = state is HomeStation.Locating
        OutlinedButton(onClick = onUseLocation, enabled = !locating) {
            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(if (locating) R.string.home_locating else R.string.home_use_location), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/** Seta para abrir e fechar um dia em "A semana". */
@Composable
internal fun ExpandIcon(open: Boolean) =
    Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)

// ---------------------------------------------------------- Natal e Ano-Novo --
// Só enfeite, o mesmo da lite (docs/horarios/festas.js), num quadro de 398 x 116.

private const val DRAWING_WIDTH = 398f
private const val DRAWING_HEIGHT = 116f

/** O trem do ícone do app. */
private const val TRAIN = "M38,24h32a10,10 0,0 1,10 10v38a10,10 0,0 1,-10 10h-32a10,10 0,0 1,-10 -10v-38a10,10 0,0 1,10 -10z" +
    "M36,36h36v18h-36zM34,64a4,4 0,1 0,8 0a4,4 0,1 0,-8 0zM66,64a4,4 0,1 0,8 0a4,4 0,1 0,-8 0z"

private fun path(data: String) = PathParser().parsePathString(data).toPath()

@Composable
private fun HolidayDrawing(holiday: WeekPlan.Holiday) {
    val train = remember { path(TRAIN).apply { fillType = PathFillType.EvenOdd } }
    val wire = remember { path("M0 10Q57 38 114 10Q171 38 228 10Q285 38 342 10Q399 38 456 10") }
    val hat = remember { path("M33 25Q42 2 74 4Q66 10 72 25z") }
    Canvas(Modifier.fillMaxWidth().aspectRatio(DRAWING_WIDTH / DRAWING_HEIGHT)) {
        scale(size.width / DRAWING_WIDTH, pivot = Offset.Zero) {
            when (holiday) {
                WeekPlan.Holiday.CHRISTMAS -> {
                    drawPath(wire, Color.White.copy(alpha = 0.5f), style = Stroke(1.5f))
                    val lights = listOf(Color(0xFFFFD54A), Color(0xFFFF6B6B), Color(0xFF8FD3FF), Color.White)
                    repeat(14) { i -> drawCircle(lights[i % 4], 4.5f, Offset(14 + i * 28.5f, 17 + 13 * abs(sin(i * PI / 4)).toFloat())) }
                }
                WeekPlan.Holiday.NEW_YEAR -> {
                    firework(70f, 46f, 30f, Color(0xFFFFD54A))
                    firework(325f, 42f, 32f, Color(0xFFFF8A8F))
                    firework(128f, 26f, 15f, Color(0xFF8FD3FF))
                    firework(268f, 72f, 14f, Color(0xFFB8F2C9))
                }
            }
            listOf(101f, 109f).forEach { y -> drawLine(Color.White.copy(alpha = 0.45f), Offset(0f, y), Offset(DRAWING_WIDTH, y), 2.5f) }
            repeat(20) { i -> drawLine(Color.White.copy(alpha = 0.3f), Offset(8f + i * 20, 98f), Offset(8f + i * 20, 112f), 3f) }
            translate(149f, 24f) {
                scale(0.92f, pivot = Offset.Zero) {
                    drawPath(train, Color.White)
                    if (holiday == WeekPlan.Holiday.CHRISTMAS) {
                        drawPath(hat, Color(0xFFE5383B))
                        drawRoundRect(Color.White, Offset(29f, 20f), Size(48f, 8f), CornerRadius(4f))
                        drawRoundRect(holiday.color, Offset(29f, 20f), Size(48f, 8f), CornerRadius(4f), style = Stroke(1.5f))
                        drawCircle(Color.White, 5.5f, Offset(76f, 6f))
                    }
                }
            }
        }
    }
}

private fun DrawScope.firework(x: Float, y: Float, radius: Float, color: Color) = repeat(12) { i ->
    val a = i * PI / 6
    fun at(f: Float) = Offset(x + (cos(a) * radius * f).toFloat(), y + (sin(a) * radius * f).toFloat())
    drawLine(color, at(0.35f), at(1f), 2.5f, StrokeCap.Round)
}
