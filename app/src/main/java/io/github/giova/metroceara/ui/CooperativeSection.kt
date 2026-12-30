package io.github.giova.metroceara.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.BuildConfig
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.Regras
import io.github.giova.metroceara.trip.Cooperative
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Configurações › Modo cooperativo (29/12/2026): vem desligado (ligado na
 * versão dos testadores), e ligar sempre passa pela
 * folha que diz o que sai do celular. Some quando o regras.json desliga o envio.
 */
@Composable
fun CooperativeSection() {
    if (!Regras.current.cooperative) return
    val context = LocalContext.current
    val coop by Cooperative.state.collectAsState()
    var explaining by remember { mutableStateOf(false) }
    SectionTitle(R.string.settings_section_coop)
    SettingSwitch(R.string.coop_title, if (BuildConfig.TESTERS) R.string.coop_desc_testers else R.string.coop_desc, checked = coop.on) {
        if (it) explaining = true else Cooperative.setOn(context, false)
    }
    if (coop.on) {
        Text(
            text = if (coop.lastOkMillis > 0) stringResource(R.string.coop_last, whenSent(coop.lastOkMillis)) else stringResource(R.string.coop_never),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (coop.pending > 0) {
            Text(
                text = stringResource(R.string.coop_pending),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = { explaining = true }) { Text(stringResource(R.string.coop_what)) }
    }
    if (explaining) {
        CooperativeSheet(
            on = coop.on,
            onTurnOn = { Cooperative.setOn(context, true) },
            onDismiss = { explaining = false },
        )
    }
}

/** O que sai e o que não sai do celular. Ligado, é só leitura. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CooperativeSheet(on: Boolean, onTurnOn: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
        ) {
            Text(stringResource(R.string.coop_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.asHeading())
            SheetLine(Icons.Outlined.Upload, R.string.coop_sheet_out)
            SheetLine(Icons.Outlined.LocationOff, R.string.coop_sheet_stays)
            SheetLine(Icons.Outlined.Shuffle, R.string.coop_sheet_code)
            SheetLine(Icons.Outlined.DeleteSweep, R.string.coop_sheet_delete)
            if (on) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.coop_close)) }
            } else {
                Button(onClick = { onTurnOn(); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.coop_turn_on)) }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.not_now)) }
            }
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL))) }
            }) { Text(stringResource(R.string.about_privacy_link)) }
        }
    }
}

@Composable
private fun SheetLine(icon: ImageVector, text: Int) = SheetLine(icon, AnnotatedString(stringResource(text)))

@Composable
internal fun SheetLine(icon: ImageVector, text: AnnotatedString) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

/** "hoje às 07:41" ou "28/12 às 18:20", em Fortaleza. */
@Composable
private fun whenSent(millis: Long): String {
    fun format(pattern: String, at: Long) = SimpleDateFormat(pattern, Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("America/Fortaleza") }.format(Date(at))
    val day = format("dd/MM", millis)
    val time = format("HH:mm", millis)
    return if (day == format("dd/MM", System.currentTimeMillis())) stringResource(R.string.coop_today, time)
    else stringResource(R.string.coop_day, day, time)
}
