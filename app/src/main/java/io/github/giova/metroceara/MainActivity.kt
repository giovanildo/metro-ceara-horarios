package io.github.giova.metroceara

import android.graphics.Color
import android.content.Intent
import android.os.Bundle
import io.github.giova.metroceara.ui.JourneyRequest
import io.github.giova.metroceara.ui.OpenStationRequest
import io.github.giova.metroceara.ui.SpecialDayRequest
import io.github.giova.metroceara.widget.StationWidget
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.github.giova.metroceara.data.DevLog
import io.github.giova.metroceara.data.AppSettings
import io.github.giova.metroceara.data.SettingsStore
import io.github.giova.metroceara.trip.TripTracker
import io.github.giova.metroceara.ui.AppRoot
import io.github.giova.metroceara.ui.theme.MetroCearaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        openFromWidget(intent)
        openFromLeave(intent)
        openFromAlert(intent)
        openTripRoute(intent)
        setContent {
            val settings by SettingsStore.flow(this).collectAsState()
            val current = settings ?: AppSettings()
            val dark = when (current.themeMode) {
                AppSettings.THEME_LIGHT -> false
                AppSettings.THEME_DARK -> true
                else -> isSystemInDarkTheme()
            }
            // Os ícones da barra de status acompanham o tema do app, não o do
            // celular: com "Claro" escolhido no celular escuro, ficariam
            // brancos sobre fundo branco.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            MetroCearaTheme(darkTheme = dark, wallpaperColors = current.wallpaperColors) {
                AppRoot()
            }
        }
    }

    // App na tela ou não, no registro de testes (o que a pessoa via, 10/12/2026).
    override fun onStart() {
        super.onStart()
        DevLog.log("app_visible", "on" to true)
        // O que ficou na fila por falta de internet sai quando a pessoa volta ao app.
        io.github.giova.metroceara.trip.Cooperative.flush(this)
    }

    override fun onStop() {
        DevLog.log("app_visible", "on" to false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFromWidget(intent)
        openFromLeave(intent)
        openFromAlert(intent)
        openTripRoute(intent)
    }

    companion object {
        /** O dia ("AAAA-MM-DD") da notificação de operação especial. */
        const val EXTRA_SPECIAL_DAY = "special_day"
        /** "Ver o trajeto", na notificação da viagem. */
        const val EXTRA_TRIP_ROUTE = "trip_route"
        const val EXTRA_LEAVE_STOP = "leave_stop"
        const val EXTRA_LEAVE_ROUTE = "leave_route"
        const val EXTRA_LEAVE_DEST_STOP = "leave_dest_stop"
        const val EXTRA_LEAVE_DEST_ROUTE = "leave_dest_route"
    }

    /**
     * Toque no aviso da hora de sair: com destino ("Me avise a hora de descer"), abre o
     * roteiro já calculado; sem destino, a tela da estação.
     */
    private fun openFromLeave(intent: Intent?) {
        val stop = intent?.getStringExtra(EXTRA_LEAVE_STOP) ?: return
        val route = intent.getStringExtra(EXTRA_LEAVE_ROUTE) ?: return
        val destStop = intent.getStringExtra(EXTRA_LEAVE_DEST_STOP)
        val destRoute = intent.getStringExtra(EXTRA_LEAVE_DEST_ROUTE)
        if (destStop != null && destRoute != null) {
            JourneyRequest.value = listOf(stop, route, destStop, destRoute)
        } else {
            OpenStationRequest.value = stop to route
        }
        intent.removeExtra(EXTRA_LEAVE_STOP)
    }

    /** Toque na notificação de feriado, ENEM ou eleição: abre o dia em Feriados e dias especiais. */
    private fun openFromAlert(intent: Intent?) {
        SpecialDayRequest.value = intent?.getStringExtra(EXTRA_SPECIAL_DAY) ?: return
        intent.removeExtra(EXTRA_SPECIAL_DAY)
    }

    private fun openTripRoute(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_TRIP_ROUTE, false) != true) return
        TripTracker.setExpanded(this, true)
        intent.removeExtra(EXTRA_TRIP_ROUTE)
    }

    /** Toque no widget: abre a tela da estação dele. */
    private fun openFromWidget(intent: Intent?) {
        val stop = intent?.getStringExtra(StationWidget.EXTRA_STOP) ?: return
        val route = intent.getStringExtra(StationWidget.EXTRA_ROUTE) ?: return
        OpenStationRequest.value = stop to route
        intent.removeExtra(StationWidget.EXTRA_STOP)
    }
}
