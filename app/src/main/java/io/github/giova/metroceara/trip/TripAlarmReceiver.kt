package io.github.giova.metroceara.trip

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.LeaveScheduler
import io.github.giova.metroceara.data.SettingsStore
import io.github.giova.metroceara.data.TripBackup

/**
 * O aviso de descer no relógio do sistema, e o que a pessoa responde a ele. Com o
 * [TripService] vivo, quem decide é ele; sem ele (o Android fechou o app no caminho), vale
 * a viagem guardada ([TripBackup]).
 */
class TripAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            ACTION_FIRE -> if (!TripService.clock()) fireSaved(app)
            ACTION_SNOOZE -> {
                TripNotifications.cancelAlert(app)
                if (!TripService.snooze()) snoozeSaved(app)
            }
            // Viu o aviso, mas ainda está no metrô: o serviço segue até ela descer.
            ACTION_OK -> {
                DevLog.log("trip_ack")
                TripNotifications.cancelAlert(app)
            }
            // Celular reiniciado ou app atualizado: o aviso volta a ser marcado.
            else -> TripBackup.load(app)?.fireAt?.takeIf { it > System.currentTimeMillis() }
                ?.let { TripAlarmScheduler.schedule(app, it) }
        }
    }

    private fun fireSaved(context: Context) {
        val saved = TripBackup.load(context) ?: return
        TripNotifications.createChannels(context)
        DevLog.log("trip_alert", "by" to "clock_only", "again" to saved.alerted.takeIf { it })
        TripNotifications.alertSaved(context, saved, again = saved.alerted)
        TripBackup.save(context, saved.copy(alerted = true, fireAt = null))
    }

    private fun snoozeSaved(context: Context) {
        val saved = TripBackup.load(context) ?: return
        val settings = SettingsStore.get(context)
        val now = System.currentTimeMillis()
        // Passou muito da chegada prevista: a pessoa já desceu (ou o metrô parou de vez).
        if (!saved.isRunning(now, settings.tripGiveUpMinutes)) return TripBackup.clear(context)
        val next = now + settings.alarmSnoozeMinutes * 60_000L
        DevLog.log("trip_snooze", "by" to "clock_only")
        TripBackup.save(context, saved.copy(alerted = true, fireAt = next))
        TripAlarmScheduler.schedule(context, next)
    }

    companion object {
        const val ACTION_FIRE = "io.github.giova.metroceara.TRIP_FIRE"
        const val ACTION_SNOOZE = "io.github.giova.metroceara.TRIP_SNOOZE"
        const val ACTION_OK = "io.github.giova.metroceara.TRIP_OK"

        fun pending(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context, action.hashCode(),
            Intent(context, TripAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

internal object TripAlarmScheduler {
    /** Marca o aviso para [at], ou desmarca com `null`. */
    fun schedule(context: Context, at: Long?) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = TripAlarmReceiver.pending(context, TripAlarmReceiver.ACTION_FIRE)
        if (at == null) return am.cancel(pi)
        val time = maxOf(at, System.currentTimeMillis() + 1_000L)
        // Sem "Alarmes e lembretes" o Android pode atrasar alguns minutos.
        if (LeaveScheduler.canExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        }
    }
}
