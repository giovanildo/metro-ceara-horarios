package io.github.giova.metroceara.data

import android.content.Context
import org.json.JSONObject

/**
 * As redes Wi-Fi do Metrofor de cada estação, para saber onde o metrô está sem GPS
 * (túnel, celular sem satélite). Só a versão de teste tem a tabela
 * (`src/campo/assets/estacoes-wifi.json`) e a permissão de buscar redes; no app
 * da Play [load] devolve `null` e nada muda.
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

    companion object {
        const val ASSET = "estacoes-wifi.json"
        /** Mais fraco que isto, a rede pode ser de outra estação ou do túnel. */
        const val MIN_LEVEL_DBM = -90

        fun load(context: Context): StationWifi? = runCatching {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            parse(text)
        }.getOrNull()

        fun parse(json: String): StationWifi {
            val stations = JSONObject(json).getJSONObject("estacoes")
            val map = mutableMapOf<String, String>()
            for (name in stations.keys()) {
                val list = stations.getJSONArray(name)
                for (i in 0 until list.length()) map[list.getString(i)] = JourneyPlanner.plainName(name)
            }
            return StationWifi(map)
        }
    }
}
