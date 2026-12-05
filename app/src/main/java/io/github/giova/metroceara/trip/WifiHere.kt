package io.github.giova.metroceara.trip

import android.content.Context
import android.net.wifi.WifiManager
import android.os.SystemClock
import io.github.giova.metroceara.data.StationWifi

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
