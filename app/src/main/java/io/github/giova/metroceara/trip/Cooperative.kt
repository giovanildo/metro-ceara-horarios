package io.github.giova.metroceara.trip

import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import io.github.giova.metroceara.BuildConfig
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.MetroPassage
import io.github.giova.metroceara.data.Regras
import io.github.giova.metroceara.data.ScheduleStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Modo cooperativo (29/12/2026): manda ao servidor a hora em que o metrô parou em cada
 * estação ([MetroPassage]). Só de quem ligou "Ajudar quem está esperando" em Configurações,
 * no modo viagem, no modo alarme e com o app aberto ([io.github.giova.metroceara.data.OpenChain]).
 * Vai o nome da estação, o sentido e a hora, com um código sorteado por viagem; nunca a posição
 * do GPS, o código da rede Wi-Fi ou algo que diga quem é a pessoa. Os outros passageiros ainda
 * não veem o que chega.
 *
 * Sem sinal (túnel), a passagem espera na fila e vai com a próxima; depois de
 * [KEEP_MILLIS] é descartada. No registro: `coop_passage` (medida) e `coop_send` (envio).
 * "cooperativo" › "ligado" = false no regras.json desliga para todos, sem versão nova.
 */
object Cooperative {

    /** [error]: o que deu errado no último envio; `null` = foi, ou ainda não houve. */
    data class State(
        val on: Boolean = false, val pending: Int = 0,
        val lastOkMillis: Long = 0, val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val worker = Executors.newSingleThreadExecutor()

    val enabled: Boolean get() = _state.value.on && Regras.current.cooperative

    fun init(context: Context) {
        val app = context.applicationContext
        // A chave do teste de 29/12/2026: ninguém mais precisa dela.
        prefs(app).edit { remove("key") }
        publish(app)
        if (enabled && _state.value.pending > 0) flush(app)
    }

    fun setOn(context: Context, on: Boolean) {
        prefs(context).edit {
            putBoolean(KEY_ON, on)
            // Desligou: o que não foi, não vai mais.
            if (!on) remove(KEY_QUEUE)
        }
        publish(context, error = null)
        DevLog.log("coop_option", "on" to on)
    }

    /** Põe a passagem na fila e tenta mandar tudo o que está nela. */
    fun send(context: Context, passage: MetroPassage) {
        if (!enabled) return
        val app = context.applicationContext
        DevLog.log("coop_passage", "trip" to passage.trip, "station" to passage.station, "source" to passage.source, "at" to passage.atMillis)
        worker.execute {
            save(app, (queue(app) + passage).takeLast(MAX_QUEUE))
            flushNow(app)
        }
    }

    /** Tenta de novo o que ficou na fila (fim da viagem, app aberto). */
    fun flush(context: Context) {
        val app = context.applicationContext
        if (enabled) worker.execute { flushNow(app) }
    }

    private fun flushNow(app: Context) {
        if (!enabled) return
        val oldest = System.currentTimeMillis() - KEEP_MILLIS
        var waiting = queue(app).filter { it.atMillis >= oldest }
        save(app, waiting)
        for ((_, group) in waiting.groupBy { it.trip }) {
            for (batch in group.chunked(MAX_BATCH)) {
                val started = SystemClock.elapsedRealtime()
                val result = runCatching { post(batch) }
                val code = result.getOrNull()
                DevLog.log(
                    "coop_send", "trip" to batch.first().trip, "n" to batch.size, "status" to code,
                    "error" to result.exceptionOrNull()?.javaClass?.simpleName, "ms" to SystemClock.elapsedRealtime() - started,
                )
                // O servidor respondeu que não quer (dado recusado): repetir não muda. Sem rede,
                // limite do dia ou servidor fora: fica na fila.
                val done = code == 200 || code == 400 || code == 409 || code == 413
                if (done) waiting = waiting - batch.toSet()
                // A opção pode ter sido desligada no meio do envio: não refaz a fila.
                if (!enabled) return
                save(app, waiting)
                if (code == 200) prefs(app).edit { putLong(KEY_LAST_OK, System.currentTimeMillis()) }
                publish(app, error = if (code == 200) null else code?.let { "HTTP $it" } ?: result.exceptionOrNull()?.javaClass?.simpleName)
                if (!done) return
            }
        }
    }

    private fun post(batch: List<MetroPassage>): Int {
        val first = batch.first()
        val body = JSONObject()
            .put("v", 1).put("viagem", first.trip).put("linha", first.route).put("sentido", first.headsign)
            .put("passagens", JSONArray(batch.map {
                JSONObject().put("estacao", it.station).put("fonte", it.source).put("em", it.atMillis)
                    // Nulo não entra no JSON: o servidor deixa essa de fora da média de atraso.
                    .put("grade", it.scheduled)
            }))
            .toString().toByteArray()
        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.useCaches = false
        connection.doOutput = true
        connection.setFixedLengthStreamingMode(body.size)
        connection.setRequestProperty("User-Agent", ScheduleStore.USER_AGENT)
        connection.setRequestProperty("Content-Type", "application/json")
        return try {
            connection.outputStream.use { it.write(body) }
            connection.responseCode
        } finally {
            connection.disconnect()
        }
    }

    private fun queue(context: Context): List<MetroPassage> = runCatching {
        val saved = JSONArray(prefs(context).getString(KEY_QUEUE, null) ?: return emptyList())
        (0 until saved.length()).map { i ->
            val o = saved.getJSONObject(i)
            MetroPassage(o.getString("trip"), o.getString("route"), o.getString("headsign"),
                o.getString("station"), o.getLong("at"), o.getString("source"),
                scheduled = if (o.has("grade")) o.getInt("grade") else null)
        }
    }.getOrDefault(emptyList())

    private fun save(context: Context, passages: List<MetroPassage>) {
        val json = JSONArray(passages.map {
            JSONObject().put("trip", it.trip).put("route", it.route).put("headsign", it.headsign)
                .put("station", it.station).put("at", it.atMillis).put("source", it.source).put("grade", it.scheduled)
        })
        prefs(context).edit { putString(KEY_QUEUE, json.toString()) }
        publish(context)
    }

    private fun publish(context: Context, error: String? = _state.value.error) {
        val p = prefs(context)
        _state.value = State(
            // Quem nunca mexeu: desligado para o público, ligado para os convidados do teste.
            on = p.getBoolean(KEY_ON, BuildConfig.TESTERS),
            pending = queue(context).size, lastOkMillis = p.getLong(KEY_LAST_OK, 0), error = error,
        )
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("metrofor_coop", Context.MODE_PRIVATE)

    /** O servidor fica à parte, no projeto Firebase metro-ceara-cooperativo. */
    internal const val ENDPOINT = "https://southamerica-east1-metro-ceara-cooperativo.cloudfunctions.net/passagem"
    private const val KEEP_MILLIS = 5 * 60 * 60 * 1000L
    private const val MAX_QUEUE = 200
    private const val MAX_BATCH = 40
    private const val KEY_ON = "on"
    private const val KEY_QUEUE = "queue"
    private const val KEY_LAST_OK = "last_ok"
}
