package io.github.giova.metroceara.data

import android.content.Context
import java.security.MessageDigest

/**
 * As redes Wi-Fi do Metrofor de cada estação, para saber onde o metrô está sem GPS
 * (túnel, celular sem satélite). A tabela fica no regras.json ("wifi_estacoes",
 * desde 05/12/2026; antes era `assets/estacoes-wifi.json`): o APK leva uma cópia
 * e o app baixa a nova sem versão nova, então tirar ou pôr uma estação é só
 * editar o regras.json. Sem rede nenhuma, [load] devolve `null` e nada muda.
 *
 * A tabela saiu das viagens de 02/12/2026 com dois celulares: na superfície, as
 * redes vistas com o GPS na estação; no túnel, só as que ficam estáveis com o
 * metrô parado na plataforma (as do caminho entre duas estações ficam de fora,
 * senão a chegada viria até 1 min antes). Juscelino Kubitscheck, Padre Cícero e
 * as estações do VLT Nordeste não têm rede.
 */
class StationWifi(private val byHash: Map<String, String>) {

    /**
     * A estação da rede mais forte entre [networks] (hash do endereço, sinal em
     * dBm) que está na tabela, ou `null`. Sinal fraco demais não conta: a rede de
     * uma estação pode chegar de longe.
     */
    fun stationOf(networks: List<Pair<String, Int>>): String? =
        networks.filter { (hash, level) -> level >= MIN_LEVEL_DBM && hash in byHash }
            .maxByOrNull { it.second }
            ?.let { byHash[it.first] }

    val size: Int get() = byHash.size

    /** A rede [hash] já está na tabela (para não aprender de novo). */
    fun knows(hash: String): Boolean = hash in byHash

    /** Esta tabela mais as redes [extra] (código → estação) que ela ainda não tem. */
    fun plus(extra: Map<String, String>): StationWifi =
        if (extra.isEmpty()) this else StationWifi(extra.mapValues { JourneyPlanner.plainName(it.value) } + byHash)

    /** As estações que têm rede na tabela (nome sem " - NE"/" - AE"). */
    val stations: Set<String> get() = byHash.values.toSet()

    companion object {
        /** Mais fraco que isto, a rede pode ser de outra estação ou do túnel. */
        const val MIN_LEVEL_DBM = -90

        /** Os 8 primeiros caracteres do SHA-256 do endereço (BSSID): o código das redes na tabela. */
        fun hash(bssid: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bssid.lowercase().toByteArray())
            return digest.take(4).joinToString("") { "%02x".format(it) }
        }

        /**
         * A tabela do regras.json ("wifi_estacoes": as medidas e as confirmadas por
         * 5 aparelhos) mais as redes que este celular aprendeu ([WifiLearning]).
         */
        fun load(context: Context): StationWifi? {
            val learned = runCatching { WifiLearning.load(context).learned() }.getOrDefault(emptyMap())
            return StationWifi(emptyMap()).plus(Regras.current.wifiStations).plus(learned).takeIf { it.size > 0 }
        }

        /** Só a tabela do regras.json: o que o aprendizado não precisa anotar. */
        @Suppress("UNUSED_PARAMETER")
        fun loadShared(context: Context): StationWifi? = shared()

        private fun shared(): StationWifi? =
            Regras.current.wifiStations.takeIf { it.isNotEmpty() }?.let { StationWifi(emptyMap()).plus(it) }
    }
}
