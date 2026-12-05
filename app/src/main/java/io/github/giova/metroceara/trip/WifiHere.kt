package io.github.giova.metroceara.trip

import android.content.Context
import android.net.wifi.WifiManager
import android.os.SystemClock
import io.github.giova.metroceara.data.StationWifi
import io.github.giova.metroceara.data.WifiLearning

/**
 * Em que estação a pessoa está agora, pelas redes Wi-Fi do Metrofor que o celular
 * já viu: para liberar o modo viagem sem depender da distância do GPS.
 *
 * Lê o resultado da última busca de redes, sem pedir uma nova: o Android busca
 * sozinho a cada poucos segundos com a tela ligada (~6 s nos dois Samsung de
 * 02/12/2026). [requestScan] pede uma busca do app, que o Android limita a 4 a
 * cada 2 minutos. Só procura as redes; não se conecta a nenhuma.
 */
class WifiHere(context: Context) {

    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    /**
     * As estações (nome sem " - NE"/" - AE") com rede da tabela vista há até
     * [maxAgeSeconds], com sinal de pelo menos [StationWifi.MIN_LEVEL_DBM].
     * Vazio sem permissão ou com o Wi-Fi desligado.
     */
    fun stations(table: StationWifi, maxAgeSeconds: Long = MAX_AGE_SECONDS): Set<String> {
        val results = runCatching { wifi?.scanResults.orEmpty() }.getOrDefault(emptyList())
        val nowMicros = SystemClock.elapsedRealtimeNanos() / 1000L
        return results
            .filter { (nowMicros - it.timestamp) / 1_000_000L <= maxAgeSeconds }
            .mapNotNull { table.stationOf(listOf(StationWifi.hash(it.BSSID.orEmpty()) to it.level)) }
            .toSet()
    }

    /**
     * A estação de sinal mais forte entre as vistas há até [maxAgeSeconds]: onde a
     * pessoa está, para a tela inicial e o widget. Duas estações coladas (no túnel
     * são ~600 m) podem aparecer juntas; a mais forte é a de perto.
     */
    fun strongest(table: StationWifi, maxAgeSeconds: Long = MAX_AGE_SECONDS): String? {
        val results = runCatching { wifi?.scanResults.orEmpty() }.getOrDefault(emptyList())
        val nowMicros = SystemClock.elapsedRealtimeNanos() / 1000L
        return results
            .filter { (nowMicros - it.timestamp) / 1_000_000L <= maxAgeSeconds }
            .mapNotNull { r -> table.stationOf(listOf(StationWifi.hash(r.BSSID.orEmpty()) to r.level))?.let { it to r.level } }
            .maxByOrNull { it.second }
            ?.first
    }

    /**
     * As redes METROFOR vistas há até [maxAgeSeconds] (código e sinal), conhecidas ou
     * não: para perguntar em que estação a pessoa está quando nenhuma tabela as tem.
     */
    fun metrofor(maxAgeSeconds: Long = MAX_AGE_SECONDS): List<Pair<String, Int>> {
        val results = runCatching { wifi?.scanResults.orEmpty() }.getOrDefault(emptyList())
        val nowMicros = SystemClock.elapsedRealtimeNanos() / 1000L
        return results
            .filter { (nowMicros - it.timestamp) / 1_000_000L <= maxAgeSeconds && WifiLearning.isMetrofor(ssid(it)) }
            .map { StationWifi.hash(it.BSSID.orEmpty()) to it.level }
    }

    private fun ssid(r: android.net.wifi.ScanResult): String? =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) r.wifiSsid?.toString()?.trim('"')
        else @Suppress("DEPRECATION") r.SSID

    /** Pede uma busca nova; recusada pelo limite do Android, nada acontece. */
    fun requestScan() {
        @Suppress("DEPRECATION")
        runCatching { wifi?.startScan() }
    }

    companion object {
        /** Rede vista há mais que isto já pode ser de outro lugar. */
        const val MAX_AGE_SECONDS = 60L
    }
}
