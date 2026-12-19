package io.github.giova.metroceara.ui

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
    if (explain) BikeShareDialog(onDismiss = { explain = false })
}

/** O que é o Bicicletar, sem nada que envelheça (preço, prazo, horário): isso fica no app e no site deles. */
@Composable
private fun BikeShareDialog(onDismiss: () -> Unit) {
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
