package io.github.giova.metroceara.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * O estado do celular no registro de testes (10/12/2026). Na viagem de 09/12 ele
 * ligou e desligou GPS e dados móveis várias vezes, e o registro só mostrava isso
 * de forma indireta (pedidos de localização falhando). Agora:
 * - `device_state`: localização (geral, GPS, rede), Wi-Fi, modo avião, dados móveis,
 *   a conexão em uso (wifi, celular, nenhuma), economia de bateria, modo soneca do
 *   Android, economia de bateria da localização, bateria e carregador. Sai no começo
 *   (`why` = start), a cada viagem ou alarme ([snapshot]) e quando algo muda;
 * - `screen`: tela acesa, apagada e desbloqueada.
 * Só grava com o registro de testes ligado ([DevLog.isEnabled]); nada sai do celular.
 * Os avisos do sistema só chegam com o app aberto ou com um serviço rodando
 * (viagem, alarme), que é quando importam.
 */
object DeviceStateLog {
    @Volatile private var last: Map<String, Any?>? = null
    @Volatile private var started = false
    @Volatile private var net: String? = null

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        val filter = IntentFilter().apply {
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
            addAction(LocationManager.MODE_CHANGED_ACTION)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (!DevLog.isEnabled) return
                when (intent.action) {
                    Intent.ACTION_SCREEN_ON -> DevLog.log("screen", "state" to "on")
                    Intent.ACTION_SCREEN_OFF -> DevLog.log("screen", "state" to "off")
                    Intent.ACTION_USER_PRESENT -> DevLog.log("screen", "state" to "unlocked")
                    else -> changed(app, intent.action?.substringAfterLast('.')?.lowercase())
                }
            }
        }
        runCatching { ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED) }
        runCatching {
            app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                        val type = when {
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
                            else -> "other"
                        }
                        val now = if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) type else "$type-sem-internet"
                        if (now != net) {
                            net = now
                            if (DevLog.isEnabled) changed(app, "net")
                        }
                    }

                    override fun onLost(network: Network) {
                        net = "none"
                        if (DevLog.isEnabled) changed(app, "net")
                    }
                },
            )
        }
        snapshot(app, "start")
    }

    /** Grava o estado todo agora (começo de viagem ou de alarme), mesmo sem mudança. */
    fun snapshot(context: Context, why: String) {
        if (!DevLog.isEnabled) return
        val state = read(context.applicationContext)
        last = state
        DevLog.log("device_state", "why" to why, *state.toList().toTypedArray())
    }

    private fun changed(context: Context, why: String?) {
        val state = read(context)
        if (state == last) return
        last = state
        DevLog.log("device_state", "why" to why, *state.toList().toTypedArray())
    }

    private fun read(context: Context): Map<String, Any?> {
        val lm = context.getSystemService(LocationManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        val battery = context.getSystemService(BatteryManager::class.java)
        return linkedMapOf(
            "location" to runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) lm.isLocationEnabled else null
            }.getOrNull(),
            "gps" to runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrNull(),
            "network_loc" to runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrNull(),
            "wifi" to runCatching { wifi.isWifiEnabled }.getOrNull(),
            "airplane" to runCatching {
                Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
            }.getOrNull(),
            // Pode pedir permissão de telefone em alguns Android: aí fica null.
            "mobile_data" to runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.getSystemService(TelephonyManager::class.java).isDataEnabled
                } else {
                    null
                }
            }.getOrNull(),
            "net" to (net ?: currentNet(context)),
            "power_save" to runCatching { power.isPowerSaveMode }.getOrNull(),
            "idle" to runCatching { power.isDeviceIdleMode }.getOrNull(),
            "location_power_save" to runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) power.locationPowerSaveMode else null
            }.getOrNull(),
            "battery_unrestricted" to runCatching { power.isIgnoringBatteryOptimizations(context.packageName) }.getOrNull(),
            "battery" to runCatching { battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }.getOrNull(),
            "charging" to runCatching { battery.isCharging }.getOrNull(),
        )
    }

    private fun currentNet(context: Context): String? = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return@runCatching "none"
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
            else -> "other"
        }
    }.getOrNull()
}
