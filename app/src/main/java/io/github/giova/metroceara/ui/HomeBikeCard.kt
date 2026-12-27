package io.github.giova.metroceara.ui

import io.github.giova.metroceara.data.vehicleName
import androidx.compose.foundation.clickable
import androidx.compose.material3.HorizontalDivider
import io.github.giova.metroceara.data.Station
import io.github.giova.metroceara.data.BikeBoarding
import io.github.giova.metroceara.data.BikeWindow
import io.github.giova.metroceara.data.ShareTexts
import io.github.giova.metroceara.data.normalBikeRule
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import io.github.giova.metroceara.data.Regras
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.R

/**
 * O Bicicletar em destaque na tela inicial. [fromYou] diz de onde a distância
 * foi medida: da posição do GPS, ou da estação fixada quando não há GPS.
 */
data class HomeBike(
    val bike: NearbyBike,
    val fromYou: Boolean,
)

@Composable
fun HomeBikeCard(
    homeBike: HomeBike,
    /** "Não uso o Bicicletar", na janela do cartão. */
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var explain by rememberSaveable { mutableStateOf(false) }
    Card(
        onClick = { explain = true },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(
                    if (homeBike.fromYou) R.string.home_bike_from_you else R.string.home_bike_from_station,
                ),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.asHeading(),
            )
            BikeStationRow(
                bike = homeBike.bike,
                modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                text = stringResource(R.string.bike_share_what),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
    if (explain) BikeShareDialog(onHide = onHide, onDismiss = { explain = false })
}

/** O que é o Bicicletar, sem nada que envelheça (preço, prazo, horário): isso fica no app e no site deles. */
@Composable
internal fun BikeShareDialog(onHide: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val site = Regras.current.bikeShareSite
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bike_share_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(stringResource(R.string.bike_share_text))
                Text(stringResource(R.string.bike_share_use))
                val more = stringResource(R.string.bike_share_more)
                val where = stringResource(R.string.bike_share_more_text, Uri.parse(site).host.orEmpty().removePrefix("www."))
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(more) }
                        append(" ")
                        append(where)
                    },
                )
                HideOption(stringResource(R.string.bike_share_hide), stringResource(R.string.bike_share_hide_sub)) {
                    onDismiss()
                    onHide()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(site))) }
                onDismiss()
            }) { Text(stringResource(R.string.bike_share_open)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sources_close)) } },
    )
}

/**
 * A regra da bike na semana inteira (a linha do cartão só diz se pode agora), com a opção
 * de esconder a linha. [today]: a situação de hoje, quando o dia não segue a semana.
 */
@Composable
fun BikeRuleDialog(station: Station, today: BikeBoarding?, onHide: () -> Unit, onDismiss: () -> Unit) {
    val rule = normalBikeRule(station.stopName, station.routeName) ?: return
    val vehicle = vehicleName(station.routeName)
    val no = stringResource(R.string.bike_rule_no)
    fun label(windows: List<BikeWindow>) = if (windows.isEmpty()) no else ShareTexts.windowsLabel(windows)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bike_rule_title, vehicle)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(station.routeName, fontWeight = FontWeight.Bold)
                today?.let { LabeledText(stringResource(R.string.bike_rule_today), bikeBoardingText(it, vehicle)) }
                LabeledText(stringResource(R.string.bike_rule_weekday), label(rule.weekday))
                LabeledText(stringResource(R.string.bike_rule_saturday), label(rule.saturday))
                LabeledText(stringResource(R.string.bike_rule_sunday), stringResource(R.string.bike_rule_sunday_text))
                val limits = listOfNotNull(rule.perTrip?.let { stringResource(R.string.bike_per_trip, it) }, Regras.current.bikeForbidden)
                if (limits.isNotEmpty()) Text(limits.joinToString(" "))
                SourceLine(rule.sourceId)
                HideOption(stringResource(R.string.bike_rule_hide, vehicle), stringResource(R.string.bike_rule_hide_sub)) {
                    onDismiss()
                    onHide()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sources_close)) } },
    )
}

@Composable
private fun LabeledText(label: String, text: String) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(label.trim()) }
            append(" ")
            append(text)
        },
    )
}

/** "Não uso…" no fim da janela: esconde da tela inicial só o que ela explica, sem botão fixo lá. */
@Composable
private fun HideOption(label: String, description: String, onClick: () -> Unit) {
    Column {
        HorizontalDivider(Modifier.padding(top = 4.dp))
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(top = 12.dp, bottom = 4.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
