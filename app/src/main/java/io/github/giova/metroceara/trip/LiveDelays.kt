package io.github.giova.metroceara.trip

import android.os.SystemClock
import io.github.giova.metroceara.data.DelayNotes
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.LivePassage
import io.github.giova.metroceara.data.PassageCollector
import io.github.giova.metroceara.data.Regras
import io.github.giova.metroceara.data.ScheduleStore
import java.net.HttpURLConnection
import java.net.URL

/**
 * As últimas passagens medidas por quem ligou o modo cooperativo, para a etiqueta de atraso da
 * tela inicial ([DelayNotes]). O pedido é igual para todos: não diz a estação nem a linha da
 * pessoa. Em teste (30/12/2026): só aparece com a opção dos 7 toques (que já vem
 * ligada na versão dos testadores, BuildConfig.TESTERS), ou para todos quando o
 * regras.json disser "cooperativo" › "mostrar_atraso" = true.
 */
object LiveDelays {

    const val REFRESH_MILLIS = 30_000L

    fun shown(testing: Boolean): Boolean = Regras.current.cooperative && (testing || Regras.current.showDelays)

    fun covers(line: String): Boolean = line in PassageCollector.LINES

    /** `null` = não deu para saber agora (sem internet, servidor fora). */
    fun fetch(): List<LivePassage>? {
        val started = SystemClock.elapsedRealtime()
        val result = runCatching {
            val connection = URL(Cooperative.ENDPOINT + "?ao_vivo=1").openConnection() as HttpURLConnection
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", ScheduleStore.USER_AGENT)
            try {
                check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
                DelayNotes.parse(connection.inputStream.bufferedReader().use { it.readText() }, System.currentTimeMillis())
            } finally {
                connection.disconnect()
            }
        }
        DevLog.log(
            "live_fetch", "n" to result.getOrNull()?.size,
            "error" to result.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }, "ms" to SystemClock.elapsedRealtime() - started,
        )
        return result.getOrNull()
    }
}
