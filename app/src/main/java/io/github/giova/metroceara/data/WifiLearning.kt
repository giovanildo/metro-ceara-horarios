package io.github.giova.metroceara.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

/**
 * Aprender as redes Wi-Fi das estações (05/12/2026).
 *
 * A tabela do regras.json ([StationWifi]) não tem todas as redes do Metrofor: nas viagens
 * de teste apareceram ~22 redes METROFOR fortes fora dela, e as pontas (Carlito na
 * origem, Couto, Chico da Silva) falhavam. Duas partes:
 *
 * 1. **No celular, sem enviar nada.** No modo viagem, quando o GPS de satélite põe
 *    a pessoa colada numa estação ([SURE_ACCURACY_M], [SURE_DISTANCE_M]), as redes
 *    METROFOR fortes ([MIN_LEVEL_DBM]) que a tabela não conhece são anotadas como
 *    dessa estação. Uma rede passa a valer neste celular depois de
 *    [VISITS_TO_LEARN] visitas em horas diferentes ([VISIT_GAP_MILLIS]) à mesma
 *    estação, sem dúvida com outra ([learned]).
 * 2. **Para todo mundo, se a pessoa quiser.** As redes aprendidas e ainda não
 *    enviadas viram um texto ([shareText]) que a pessoa lê antes e manda por
 *    e-mail. Só o código da rede (o mesmo hash curto da tabela, sem o endereço) e
 *    a estação, mais um código de aparelho sorteado na instalação, para contar
 *    aparelhos diferentes: `tools/wifi_aprendidas.py` só põe uma rede no
 *    `regras.json` ("wifi_estacoes") quando [DEVICES_TO_PUBLISH] aparelhos
 *    diferentes mandam a mesma estação.
 */
object WifiLearning {

    /** Mais fraco que isto, a rede pode ser da estação vizinha ou do túnel. */
    const val MIN_LEVEL_DBM = -75
    /** O GPS de satélite tem de estar bom assim... */
    const val SURE_ACCURACY_M = 30f
    /** ...e a pessoa a até esta distância do centro da estação (a plataforma tem ~150 m). */
    const val SURE_DISTANCE_M = 100.0
    /** A posição boa vale para as redes vistas até este tempo depois. */
    const val SURE_FIX_MAX_AGE_MILLIS = 15_000L
    /**
     * A posição confirma a pessoa na estação a [distanceMeters]? Boa, perto e medida há até
     * [SURE_FIX_MAX_AGE_MILLIS]. Com 2 min (até 29/12/2026) a tela inicial podia anotar como
     * de Padre Cícero as redes do túnel, já perto de Benfica.
     */
    fun isSure(distanceMeters: Double, accuracyMeters: Float, ageMillis: Long): Boolean =
        distanceMeters <= SURE_DISTANCE_M && accuracyMeters <= SURE_ACCURACY_M && ageMillis <= SURE_FIX_MAX_AGE_MILLIS

    /** Redes vistas com menos que isto de diferença são da mesma visita. */
    const val VISIT_GAP_MILLIS = 20L * 60 * 1000
    const val VISITS_TO_LEARN = 5
    /** Com o teste do Wi-Fi ligado ([DevLog.wifiQuick]): 1 visita e a pergunta a cada 2 min. */
    const val QUICK_VISITS_TO_LEARN = 1
    const val QUICK_ASK_EVERY_MILLIS = 2L * 60 * 1000
    /** Visitas para a rede valer neste celular: [VISITS_TO_LEARN], ou 1 no teste. */
    val visitsToLearn: Int get() = if (DevLog.wifiQuick) QUICK_VISITS_TO_LEARN else VISITS_TO_LEARN
    /** Intervalo da pergunta: [ASK_EVERY_MILLIS], ou 2 min no teste. */
    val askEvery: Long get() = if (DevLog.wifiQuick) QUICK_ASK_EVERY_MILLIS else ASK_EVERY_MILLIS
    /** No `tools/wifi_aprendidas.py`: aparelhos diferentes para a rede valer para todos. */
    const val DEVICES_TO_PUBLISH = 5
    /** Teto de redes anotadas: as mais antigas saem. */
    const val MAX_NETWORKS = 300
    // As regras do convite e da pergunta ficam aqui (com testes), mas nenhuma tela as usa
    // desde 18/12/2026: aguardam a decisão de voltar ou não. Continuam guardadas no celular
    // as escolhas de quem já disse "Não perguntar mais".
    /** O convite para enviar, na tela de chegada: no máximo um por semana, e para depois de 2 "Agora não". */
    const val INVITE_EVERY_MILLIS = 7L * 24 * 60 * 60 * 1000
    const val MAX_IGNORED = 2
    /** Pergunta "Em que estação você está?": rede METROFOR desconhecida com sinal assim forte... */
    const val ASK_MIN_LEVEL_DBM = -70
    /** ...no máximo uma vez neste intervalo. */
    const val ASK_EVERY_MILLIS = 6L * 60 * 60 * 1000
    /** Com o GPS bom mais longe que isto de qualquer estação, a rede não é de estação: não pergunta. */
    const val ASK_MAX_GPS_METERS = 300.0

    /** O nome das redes do Metrofor ("METROFOR", "METROFOR-WIFI", "METROFOR-2.4G"…). */
    fun isMetrofor(ssid: String?): Boolean = ssid?.trim()?.uppercase()?.startsWith("METROFOR") == true

    /** Uma rede vista numa estação: quantas visitas e quando foi a última. */
    /** [sure]: quantas dessas visitas o GPS confirmou (as outras vieram da resposta da pessoa). */
    data class Seen(val visits: Int, val lastMillis: Long, val sure: Int = 0)

    data class State(
        /** Código da rede → estação → visitas. */
        val seen: Map<String, Map<String, Seen>> = emptyMap(),
        /** Códigos já enviados (não entram no próximo texto). */
        val sent: Set<String> = emptySet(),
        val lastInvite: Long = 0L,
        val ignored: Int = 0,
        /** "Não perguntar mais" ou 2 "Agora não": o convite não volta (a pessoa ainda manda pelas Configurações). */
        val inviteOff: Boolean = false,
        /** A última vez que perguntou em que estação a pessoa está. */
        val lastAsk: Long = 0L,
        /** "Não perguntar mais": a pergunta não volta (o convite de enviar é outra coisa). */
        val askOff: Boolean = false,
        /** Redes de quem respondeu "Não estou numa estação": não perguntam de novo. */
        val notStation: Set<String> = emptySet(),
    ) {
        /** As redes [hashes] vistas agora em [station]. */
        fun observe(station: String, hashes: Collection<String>, nowMillis: Long, sure: Boolean = false): State {
            if (hashes.isEmpty()) return this
            val next = seen.toMutableMap()
            for (hash in hashes) {
                val byStation = next[hash].orEmpty().toMutableMap()
                val old = byStation[station]
                byStation[station] = when {
                    old == null -> Seen(1, nowMillis, if (sure) 1 else 0)
                    nowMillis - old.lastMillis >= VISIT_GAP_MILLIS -> Seen(old.visits + 1, nowMillis, old.sure + if (sure) 1 else 0)
                    // Mesma visita: o GPS chegou depois da resposta? Ela passa a ser confirmada.
                    sure && old.sure == 0 -> old.copy(lastMillis = nowMillis, sure = 1)
                    else -> old.copy(lastMillis = nowMillis)
                }
                next[hash] = byStation
            }
            val trimmed = if (next.size <= MAX_NETWORKS) next else {
                next.entries.sortedByDescending { e -> e.value.values.maxOf { it.lastMillis } }
                    .take(MAX_NETWORKS).associate { it.key to it.value }
            }
            return copy(seen = trimmed)
        }

        /**
         * Código → estação das redes que já valem: [VISITS_TO_LEARN] visitas ou mais à
         * mesma estação, e nenhuma outra estação com metade disso ou mais (rede que
         * aparece em duas estações não diz onde a pessoa está).
         */
        fun learned(minVisits: Int = visitsToLearn): Map<String, String> = seen.mapNotNull { (hash, byStation) ->
            val sorted = byStation.entries.sortedByDescending { it.value.visits }
            val top = sorted.first()
            val second = sorted.getOrNull(1)?.value?.visits ?: 0
            if (top.value.visits >= minVisits && second * 2 < top.value.visits) hash to top.key else null
        }.toMap()

        /** As aprendidas que ainda não foram enviadas. */
        /**
         * Código → estação das redes que o GPS confirmou numa estação só: já podem ir
         * no envio (o script ainda exige 5 aparelhos), mesmo antes das 5 visitas.
         */
        fun confirmed(): Map<String, String> = seen.mapNotNull { (hash, byStation) ->
            byStation.filterValues { it.sure > 0 }.keys.singleOrNull()?.let { hash to it }
        }.toMap()

        /**
         * O que vai no próximo envio: só as confirmadas pelo GPS numa estação, menos as
         * já enviadas. As que vieram só da resposta da pessoa valem neste celular, mas não
         * saem dele: um roteador com o nome certo, em casa, nunca chega aos outros.
         */
        fun toSend(): Map<String, String> = confirmed().filterKeys { it !in sent }

        /** Mostra o convite na chegada? */
        fun inviteNow(nowMillis: Long): Boolean =
            !inviteOff && toSend().isNotEmpty() && nowMillis - lastInvite >= INVITE_EVERY_MILLIS

        /**
         * Pergunta agora, com as redes METROFOR fortes e desconhecidas [unknown]? No teste
         * ([DevLog.wifiQuick]) o "Não perguntar mais" não vale e o intervalo é [askEvery].
         */
        fun askNow(unknown: Collection<String>, nowMillis: Long, every: Long = askEvery, quick: Boolean = DevLog.wifiQuick): Boolean =
            (quick || !askOff) && unknown.any { it !in notStation } && nowMillis - lastAsk >= every

        /** A estação em que estas redes já foram vistas mais vezes: o palpite já escrito na pergunta. */
        fun guess(hashes: Collection<String>): String? =
            hashes.flatMap { seen[it].orEmpty().entries }
                .groupBy({ it.key }, { it.value.visits }).mapValues { it.value.sum() }
                .maxByOrNull { it.value }?.key

        fun onAsked(nowMillis: Long) = copy(lastAsk = nowMillis)
        fun onNotStation(hashes: Collection<String>) = copy(notStation = notStation + hashes)
        fun onAskNever() = copy(askOff = true)

        fun markSent(hashes: Collection<String>) = copy(sent = sent + hashes, ignored = 0)
        fun onInviteShown(nowMillis: Long) = copy(lastInvite = nowMillis)
        fun onLater() = copy(ignored = ignored + 1, inviteOff = inviteOff || ignored + 1 >= MAX_IGNORED)
        fun onNever() = copy(inviteOff = true)
    }

    /**
     * O texto do e-mail, mostrado inteiro antes de enviar. A parte de cima é para
     * gente; o bloco entre as marcas é o que o `tools/wifi_aprendidas.py` lê.
     */
    fun shareText(networks: Map<String, String>, device: String, version: String): String = buildString {
        append("Redes Wi-Fi das estações que o meu celular aprendeu no Metrô Ceará, para melhorar o reconhecimento da estação.\n\n")
        networks.entries.groupBy({ it.value }, { it.key }).toSortedMap().forEach { (station, hashes) ->
            append("• ").append(station).append(": ")
            append(if (hashes.size == 1) "1 rede" else "${hashes.size} redes").append("\n")
        }
        append("\nVai só o código de cada rede (um resumo que não revela o endereço dela) e a estação. ")
        append("Nada de localização, horário ou outras redes.\n\n")
        append(BEGIN).append("\n")
        append("versao ").append(version).append("\n")
        append("aparelho ").append(device).append("\n")
        networks.entries.sortedWith(compareBy({ it.value }, { it.key })).forEach { (hash, station) ->
            append(hash).append(" | ").append(station).append("\n")
        }
        append(END).append("\n")
    }

    const val BEGIN = "--- redes-wifi v1 ---"
    const val END = "--- fim ---"
    const val EMAIL = "giovanildos@gmail.com"

    // ------------------------------------------------------------- guardar --

    private const val PREFS = "wifi_learning"
    private const val KEY_STATE = "state"
    private const val KEY_DEVICE = "device"

    @Volatile private var cached: State? = null

    fun load(context: Context): State = cached ?: runCatching {
        parse(prefs(context).getString(KEY_STATE, null))
    }.getOrDefault(State()).also { cached = it }

    fun save(context: Context, state: State) {
        cached = state
        prefs(context).edit { putString(KEY_STATE, serialize(state)) }
    }

    /** Anota as redes vistas em [station] (já filtradas: METROFOR, fortes, fora da tabela). */
    fun observe(
        context: Context,
        station: String,
        hashes: Collection<String>,
        nowMillis: Long = System.currentTimeMillis(),
        sure: Boolean = false,
    ) {
        if (hashes.isEmpty()) return
        val before = load(context)
        val after = before.observe(station, hashes, nowMillis, sure)
        save(context, after)
        val newly = after.learned().keys - before.learned().keys
        DevLog.log("wifi_learn", "station" to station, "n" to hashes.size, "learned" to after.learned().size, "new" to newly.size)
    }

    /** O código deste aparelho no texto enviado: sorteado uma vez, não diz nada da pessoa. */
    fun device(context: Context): String {
        val p = prefs(context)
        p.getString(KEY_DEVICE, null)?.let { return it }
        val bytes = ByteArray(4).also { SecureRandom().nextBytes(it) }
        val id = bytes.joinToString("") { "%02x".format(it) }
        p.edit { putString(KEY_DEVICE, id) }
        return id
    }

    /** Esquece as redes aprendidas (Configurações → Esquecer). As escolhas de não perguntar e o código do aparelho ficam. */
    fun clear(context: Context) {
        val old = load(context)
        save(context, State(inviteOff = old.inviteOff, askOff = old.askOff, notStation = old.notStation))
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun serialize(state: State): String = JSONObject().apply {
        put("seen", JSONObject().apply {
            state.seen.forEach { (hash, byStation) ->
                put(hash, JSONObject().apply {
                    byStation.forEach { (station, s) -> put(station, JSONArray().put(s.visits).put(s.lastMillis).put(s.sure)) }
                })
            }
        })
        put("sent", JSONArray(state.sent.toList()))
        put("lastInvite", state.lastInvite)
        put("ignored", state.ignored)
        put("inviteOff", state.inviteOff)
        put("lastAsk", state.lastAsk)
        put("askOff", state.askOff)
        put("notStation", JSONArray(state.notStation.toList()))
    }.toString()

    fun parse(json: String?): State {
        if (json.isNullOrBlank()) return State()
        val o = JSONObject(json)
        val seen = o.optJSONObject("seen")?.let { s ->
            s.keys().asSequence().associateWith { hash ->
                val byStation = s.getJSONObject(hash)
                byStation.keys().asSequence().associateWith { station ->
                    val a = byStation.getJSONArray(station)
                    Seen(a.getInt(0), a.getLong(1), a.optInt(2))
                }
            }
        }.orEmpty()
        val sent = o.optJSONArray("sent")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty()
        val notStation = o.optJSONArray("notStation")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty()
        return State(
            seen, sent, o.optLong("lastInvite"), o.optInt("ignored"), o.optBoolean("inviteOff"),
            o.optLong("lastAsk"), o.optBoolean("askOff"), notStation,
        )
    }
}
