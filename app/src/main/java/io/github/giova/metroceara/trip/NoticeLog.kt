package io.github.giova.metroceara.trip

import android.app.Notification
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import io.github.giova.metroceara.data.DevLog
import java.util.concurrent.ConcurrentHashMap

/**
 * O que a pessoa viu e ouviu, no registro de testes (10/12/2026): o texto de cada
 * aviso da viagem e do modo alarme (`notice`) e de cada fala (`voice`). Sem isso, a
 * análise de 09/12 não sabia se o "perdeu o metrô" tinha aparecido e sido falado.
 * Só grava com o registro de testes ligado; o mesmo aviso repetido sai uma vez.
 */
object NoticeLog {
    private val last = ConcurrentHashMap<String, String>()

    fun notice(kind: String, notification: Notification) {
        if (!DevLog.isEnabled) return
        val extras = notification.extras
        val title = extras?.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString()
        val text = (extras?.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT)
            ?: extras?.getCharSequence(NotificationCompat.EXTRA_TEXT))?.toString()
        val key = "$title|$text"
        if (last.put(kind, key) == key) return
        DevLog.log("notice", "kind" to kind, "title" to title, "text" to text)
    }

    fun voice(text: String) {
        if (DevLog.isEnabled) DevLog.log("voice", "text" to text)
    }
}

/** Mostra a notificação e anota no registro de testes o que ela disse ([NoticeLog]). */
fun NotificationManager.notifyLogged(id: Int, notification: Notification, kind: String) {
    NoticeLog.notice(kind, notification)
    notify(id, notification)
}
