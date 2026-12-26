package io.github.giova.metroceara.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.LocationSource

/** O que o Android deixa o app usar agora. */
data class AppPermissions(val location: Boolean, val exactLocation: Boolean, val notifications: Boolean) {
    /** Tudo permitido: a seção encolhe para uma linha e desce para o fim de Configurações. */
    val complete: Boolean get() = location && exactLocation && notifications

    companion object {
        fun read(context: Context): AppPermissions {
            fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
            return AppPermissions(
                location = LocationSource.PERMISSIONS.any(::has),
                exactLocation = has(Manifest.permission.ACCESS_FINE_LOCATION),
                notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            )
        }
    }
}

/** As permissões, lidas de novo sempre que a pessoa volta ao app (dos ajustes do celular ou da pergunta do Android). */
@Composable
fun rememberAppPermissions(): AppPermissions {
    val context = LocalContext.current
    var permissions by remember { mutableStateOf(AppPermissions.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permissions = AppPermissions.read(context) }
    return permissions
}

/** Falta alguma: cada permissão com o motivo e um botão para permitir. */
@Composable
fun MissingPermissions(permissions: AppPermissions, onLocationGranted: () -> Unit) {
    PermissionRow(
        icon = Icons.Outlined.LocationOn,
        title = R.string.permission_location,
        status = when {
            permissions.exactLocation -> R.string.permission_location_ok
            permissions.location -> R.string.permission_location_coarse
            else -> R.string.permission_location_off
        },
        granted = permissions.exactLocation,
        description = when {
            permissions.exactLocation -> R.string.permission_location_desc
            permissions.location -> R.string.permission_location_coarse_desc
            else -> R.string.permission_location_off_desc
        },
        request = LocationSource.PERMISSIONS,
        openSettings = ::openAppSettings,
        onGranted = onLocationGranted,
    )
    PermissionRow(
        icon = Icons.Outlined.Notifications,
        title = R.string.permission_notifications,
        status = if (permissions.notifications) R.string.permission_notifications_ok else R.string.permission_notifications_off,
        granted = permissions.notifications,
        description = R.string.permission_notifications_desc,
        // Antes do Android 13 não há pergunta: só os ajustes.
        request = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else null,
        openSettings = ::openNotificationSettings,
    )
}

/** Tudo permitido: uma linha só. */
@Composable
fun GrantedPermissions() {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.permissions_all), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.permissions_all_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = { openAppSettings(context) }) { Text(stringResource(R.string.permissions_open_short)) }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: Int,
    status: Int,
    granted: Boolean,
    description: Int,
    /** O que pedir ao Android; `null` = só pelos ajustes do celular. */
    request: Array<String>?,
    openSettings: (Context) -> Unit,
    onGranted: () -> Unit = {},
) {
    val context = LocalContext.current
    val main = request?.first()
    // Depois de duas negativas, o Android nega sem mostrar a pergunta: só os ajustes resolvem.
    var blocked by remember { mutableStateOf(main != null && prefs(context).getBoolean(main, false)) }
    var askedAt by remember { mutableLongStateOf(0L) }
    fun block(value: Boolean) {
        if (main == null || blocked == value) return
        blocked = value
        prefs(context).edit { putBoolean(main, value) }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[main] == true) block(false)
        if (result.values.any { it }) {
            onGranted()
        } else if (main != null && context.activity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, main) } == false &&
            SystemClock.elapsedRealtime() - askedAt < NO_DIALOG_MILLIS
        ) {
            // A resposta veio na hora: a pergunta nem apareceu. O toque não pode ficar sem efeito.
            block(true)
            openSettings(context)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Icon(icon, contentDescription = null)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    stringResource(status),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            Text(
                stringResource(description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!granted) {
                val settingsOnly = request == null || blocked
                Button(
                    onClick = {
                        if (settingsOnly) {
                            openSettings(context)
                        } else {
                            askedAt = SystemClock.elapsedRealtime()
                            launcher.launch(request)
                        }
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(stringResource(if (settingsOnly) R.string.permissions_open else R.string.permissions_allow))
                }
            }
        }
    }
}

/** Menos que isto entre o pedido e a resposta: o Android respondeu sozinho. */
private const val NO_DIALOG_MILLIS = 400L

private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences("metrofor_permissions_blocked", Context.MODE_PRIVATE)

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
}

private fun openNotificationSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return openAppSettings(context)
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }.onFailure { openAppSettings(context) }
}
