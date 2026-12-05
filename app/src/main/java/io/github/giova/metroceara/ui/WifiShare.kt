package io.github.giova.metroceara.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.WifiLearning

/**
 * Enviar as redes Wi-Fi aprendidas ([WifiLearning]): a janela mostra o texto
 * inteiro, como vai no e-mail, antes de a pessoa mandar. [onSent] depois do toque
 * em Enviar (o app não sabe se o e-mail saiu de fato; as redes contam como enviadas).
 */
@Composable
fun WifiShareDialog(onDismiss: () -> Unit, onSent: () -> Unit = {}) {
    val context = LocalContext.current
    val networks = remember { WifiLearning.load(context).toSend() }
    val text = remember(networks) { WifiLearning.shareText(networks, WifiLearning.device(context), appVersion(context)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wifi_share_title)) },
        text = {
            Column {
                Text(stringResource(R.string.wifi_share_intro), style = MaterialTheme.typography.bodyMedium)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    SelectionContainer {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = networks.isNotEmpty(), onClick = {
                if (sendWifiEmail(context, text)) {
                    WifiLearning.save(context, WifiLearning.load(context).markSent(networks.keys))
                    DevLog.log("wifi_share", "n" to networks.size)
                    onSent()
                }
                onDismiss()
            }) { Text(stringResource(R.string.wifi_share_send)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.wifi_share_cancel)) } },
    )
}

/**
 * O convite na tela de chegada do modo viagem: só quando há redes novas para
 * enviar, no máximo um por semana, e para depois de 2 "Agora não" ou um "Não
 * perguntar mais" ([WifiLearning.State.inviteNow]).
 */
@Composable
fun WifiShareInviteCard(arrivalMillis: Long, simulated: Boolean) {
    val context = LocalContext.current
    // Saveable: ao girar o celular o convite fica (a conta já marcou que ele apareceu).
    var show by rememberSaveable(arrivalMillis) {
        mutableStateOf(
            !simulated && WifiLearning.load(context).inviteNow(System.currentTimeMillis()).also { now ->
                if (now) WifiLearning.save(context, WifiLearning.load(context).onInviteShown(System.currentTimeMillis()))
            },
        )
    }
    var dialog by remember { mutableStateOf(false) }
    if (!show) return
    val count = remember { WifiLearning.load(context).toSend().size }
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(stringResource(R.string.wifi_invite_title), style = MaterialTheme.typography.titleMedium)
            Text(
                pluralStringResource(R.plurals.wifi_invite_text, count, count),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 6.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp),
            ) {
                Button(onClick = { dialog = true }) { Text(stringResource(R.string.wifi_invite_see)) }
                OutlinedButton(onClick = {
                    show = false
                    WifiLearning.save(context, WifiLearning.load(context).onLater())
                }) { Text(stringResource(R.string.wifi_invite_later)) }
                TextButton(onClick = {
                    show = false
                    WifiLearning.save(context, WifiLearning.load(context).onNever())
                }) { Text(stringResource(R.string.wifi_invite_never)) }
            }
        }
    }
    if (dialog) WifiShareDialog(onDismiss = { dialog = false }, onSent = { show = false })
}

/**
 * "Em que estação você está?" (05/12/2026): o celular vê uma rede METROFOR forte
 * que nenhuma tabela conhece. A pessoa digita ("piram") e escolhe na lista
 * ("Pirambu"); a resposta conta como uma visita da rede a essa estação
 * ([WifiLearning]). [guess] vem escrito quando as redes já foram ligadas a uma estação.
 */
@Composable
fun WifiStationAskDialog(
    stations: List<String>,
    guess: String?,
    onAnswer: (String) -> Unit,
    onNotStation: () -> Unit,
    onNever: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf(guess.orEmpty()) }
    val chosen = stations.firstOrNull { plainText(it) == plainText(query) }
    val matches = remember(query, stations) {
        val q = plainText(query)
        if (q.isEmpty() || chosen != null) emptyList()
        else stations.filter { plainText(it).startsWith(q) } + stations.filter { !plainText(it).startsWith(q) && plainText(it).contains(q) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wifi_ask_title)) },
        text = {
            Column {
                Text(stringResource(R.string.wifi_ask_text), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.wifi_ask_field)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                if (matches.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    ) {
                        Column(modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                            matches.take(MAX_MATCHES).forEach { name ->
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.fillMaxWidth().clickable { query = name }.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
                Row(modifier = Modifier.padding(top = 8.dp)) {
                    TextButton(onClick = onNotStation) { Text(stringResource(R.string.wifi_ask_not_station)) }
                    TextButton(onClick = onNever) { Text(stringResource(R.string.wifi_ask_never)) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = chosen != null, onClick = { chosen?.let(onAnswer) }) { Text(stringResource(R.string.wifi_ask_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.wifi_ask_later)) } },
    )
}

private const val MAX_MATCHES = 8

/** "José de Alencar" e "jose de alencar" viram o mesmo texto, para a busca. */
private fun plainText(text: String): String =
    java.text.Normalizer.normalize(text.trim(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

/**
 * Na estação, com o GPS dizendo qual é: o app já aprendeu as redes sozinho e só
 * convida a enviar ("Ver e enviar" abre o texto inteiro). "Agora não" e "Não
 * perguntar mais" seguem as regras do convite da chegada ([WifiLearning.State.onLater]).
 */
@Composable
fun WifiShareInviteDialog(station: String, onDone: () -> Unit) {
    val context = LocalContext.current
    var share by remember { mutableStateOf(false) }
    if (share) {
        WifiShareDialog(onDismiss = onDone)
        return
    }
    val count = remember { WifiLearning.load(context).toSend().count { it.value == station }.coerceAtLeast(1) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.wifi_invite_title)) },
        text = {
            Column {
                Text(
                    pluralStringResource(R.plurals.wifi_invite_station_text, count, station, count),
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(
                    onClick = {
                        WifiLearning.save(context, WifiLearning.load(context).onNever())
                        onDone()
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text(stringResource(R.string.wifi_invite_never)) }
            }
        },
        confirmButton = { TextButton(onClick = { share = true }) { Text(stringResource(R.string.wifi_invite_see)) } },
        dismissButton = {
            TextButton(onClick = {
                WifiLearning.save(context, WifiLearning.load(context).onLater())
                onDone()
            }) { Text(stringResource(R.string.wifi_invite_later)) }
        },
    )
}

/** Abre o e-mail com o texto; `false` se não há app de e-mail. */
private fun sendWifiEmail(context: Context, text: String): Boolean {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(WifiLearning.EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.wifi_share_subject))
        .putExtra(Intent.EXTRA_TEXT, text)
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.wifi_share_no_email, Toast.LENGTH_LONG).show()
        false
    }
}

private fun appVersion(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
