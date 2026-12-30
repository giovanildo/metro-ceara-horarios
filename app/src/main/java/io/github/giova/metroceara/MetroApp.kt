package io.github.giova.metroceara

import android.app.Application
import java.io.File
import io.github.giova.metroceara.alerts.OperationWorker
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.DeviceStateLog
import io.github.giova.metroceara.data.Regras
import io.github.giova.metroceara.data.ScheduleStore
import io.github.giova.metroceara.data.TripLog

/** Carrega as regras do Metrofor, agenda a conferência das operações especiais, inicia os registros (de testes e das viagens) e grava travamentos nele antes de o app fechar. */
class MetroApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Só na versão de teste: espelho local para simular dias passados (tools/emulador/maquina_do_tempo.py).
        if (BuildConfig.DEBUG) {
            ScheduleStore.debugMirror = runCatching { File(filesDir, "debug_mirror.txt").readText().trim() }
                .getOrNull()?.takeIf { it.startsWith("http") }
        }
        DevLog.init(this)
        io.github.giova.metroceara.trip.Cooperative.init(this)
        TripLog.init(this)
        runCatching { io.github.giova.metroceara.trip.TripTracker.migrate(this) }
        Regras.init(this)
        DevLog.log("app_start", *DevLog.deviceInfo(this))
        // Liga/desliga de GPS, dados, Wi-Fi, bateria e tela, no registro de testes.
        runCatching { DeviceStateLog.start(this) }
        // Os sensores do aparelho, uma vez por dia e por versão (testes de campo).
        runCatching { DevLog.logSensors(this) }
        // Operação especial (ENEM, eleição) notificada mesmo com o app fechado.
        runCatching { OperationWorker.schedule(this) }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            DevLog.crash(error)
            previous?.uncaughtException(thread, error)
        }
    }
}
