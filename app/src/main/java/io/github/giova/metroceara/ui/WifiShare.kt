package io.github.giova.metroceara.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.WifiLearning

/**
 * Enviar as redes Wi-Fi aprendidas ([WifiLearning]): a janela mostra o texto
 * inteiro, como vai no e-mail, antes de a pessoa mandar. Depois do toque em Enviar as
 * redes contam como enviadas (o app não sabe se o e-mail saiu de fato).
 */
@Composable
fun WifiShareDialog(onDismiss: () -> Unit) {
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
                }
                onDismiss()
            }) { Text(stringResource(R.string.wifi_share_send)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.wifi_share_cancel)) } },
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
