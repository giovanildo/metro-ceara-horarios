package io.github.giova.metroceara.alerts

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import io.github.giova.metroceara.MainActivity
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.NoticeDays
import io.github.giova.metroceara.data.ScheduleStore
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Notificação de operação especial (ENEM, eleição, feriado) assim que ela aparece no
 * regras.json, sem a pessoa precisar abrir o app: quem vai fazer a prova no domingo
 * quer saber na quinta. Cada dia é avisado uma vez só; com o app aberto, o aviso já
 * está na tela inicial e o dia só é marcado como visto ([markSeen]).
 */
object OperationAlerts {

    private const val CHANNEL = "metrofor_operations"
    private const val KEY_SEEN = "operations_seen"
    private const val KEY_OFFER_DISMISSED = "offer_dismissed"
    private const val NOTIFICATION_BASE_ID = 2000
    private const val SUMMARY_ID = 3000
    private const val GROUP = "metrofor_operations"

    /** As operações de hoje em diante que mudam o horário (não as de "funcionamento normal"), uma por notícia. */
    private fun pending(): List<ScheduleStore.Notice> =
        ScheduleStore.notices(onlySpecial = true)

    /** Com o app aberto: o aviso está na tela, então os dias contam como já avisados. */
    fun markSeen(context: Context) {
        save(context, seen(context) + pending().flatMap { it.days })
    }

    /** Em segundo plano: notifica as operações com algum dia ainda não avisado. */
    fun notifyNew(context: Context) {
        val seen = seen(context)
        val fresh = pending().filter { n -> n.days.any { it !in seen } }
        if (fresh.isEmpty()) return
        createChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        fresh.forEach { n ->
            val title = context.getString(R.string.notice_days, NoticeDays.label(n.days, ScheduleStore.today())).removeSuffix(":")
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(n.title)
                .setStyle(NotificationCompat.BigTextStyle().bigText(n.title))
                .setContentIntent(openDay(context, n.days.first(), n.days.first().hashCode()))
                .setGroup(GROUP)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setAutoCancel(true)
                .build()
            // Um id por primeiro dia: a mesma operação avisada de novo troca a anterior.
            runCatching { manager.notify(NOTIFICATION_BASE_ID + Math.floorMod(n.days.first().hashCode(), 1000), notification) }
            DevLog.log("operacao_notificada", "dias" to n.days.joinToString(","))
        }
        summary(context, manager)
        save(context, seen + fresh.flatMap { it.days })
    }

    /** Abre o [day] em Feriados e dias especiais, com cada linha e o link da notícia; vazio = só a lista. */
    private fun openDay(context: Context, day: String, code: Int): PendingIntent = PendingIntent.getActivity(
        context, code,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_SPECIAL_DAY, day),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * Com dois avisos ou mais, o Android junta sozinho e o toque no grupo só abre a tela
     * inicial; com o resumo do app, o grupo abre a lista.
     */
    private fun summary(context: Context, manager: NotificationManager) {
        val shown = manager.activeNotifications.filter { it.notification.group == GROUP && it.id != SUMMARY_ID }
        if (shown.size < 2) return
        val title = context.getString(R.string.operations_summary, shown.size)
        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        shown.forEach { style.addLine(it.notification.extras.getCharSequence(NotificationCompat.EXTRA_TITLE)) }
        runCatching {
            manager.notify(
                SUMMARY_ID,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(title)
                    .setStyle(style)
                    .setContentIntent(openDay(context, "", SUMMARY_ID))
                    .setGroup(GROUP)
                    .setGroupSummary(true)
                    .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                    .setAutoCancel(true)
                    .build(),
            )
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.operations_channel), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.operations_channel_description) },
        )
    }

    /** O convite para ligar as notificações (tela inicial) já foi recusado. */
    fun offerDismissed(context: Context): Boolean = prefs(context).getBoolean(KEY_OFFER_DISMISSED, false)

    fun dismissOffer(context: Context) = prefs(context).edit { putBoolean(KEY_OFFER_DISMISSED, true) }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("metrofor_alerts", Context.MODE_PRIVATE)

    private fun seen(context: Context): Set<String> = prefs(context).getStringSet(KEY_SEEN, null).orEmpty()

    /** Guarda só os dias de ontem em diante: os passados não voltam. */
    private fun save(context: Context, days: Set<String>) {
        val yesterday = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("America/Fortaleza") }
            .format(System.currentTimeMillis() - 86_400_000L)
        prefs(context).edit { putStringSet(KEY_SEEN, days.filter { it >= yesterday }.toSet()) }
    }
}
