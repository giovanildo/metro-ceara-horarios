package io.github.giova.metroceara.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Switch
import androidx.compose.material3.RadioButton
import androidx.compose.material3.FilterChip
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.formatGap
import io.github.giova.metroceara.data.AppSettings
import io.github.giova.metroceara.data.WifiLearning
import io.github.giova.metroceara.data.Mobility
import io.github.giova.metroceara.data.TripLog
import kotlin.math.roundToInt

/** Na primeira tela, o que muda o dia a dia; o que quase ninguém mexe fica nos Ajustes finos ([FineSettingsScreen]). */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onBack: () -> Unit,
    /** Quantas viagens recentes há e o botão que apaga todas. */
    recentCount: Int = 0,
    onClearRecent: () -> Unit = {},
    onOpenFine: () -> Unit = {},
    onLocationGranted: () -> Unit = {},
) {
    val permissions = rememberAppPermissions()
    SettingsPage(R.string.settings_title, onBack) {
            // Falta alguma permissão: no topo, com o botão. Tudo permitido: uma linha, no fim.
            if (!permissions.complete) {
                SectionTitle(R.string.permissions_title)
                MissingPermissions(permissions, onLocationGranted)
            }
            SectionTitle(R.string.settings_section_appearance)
            Text(
                text = stringResource(R.string.settings_theme),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 8.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                listOf(
                    AppSettings.THEME_AUTO to R.string.settings_theme_auto,
                    AppSettings.THEME_LIGHT to R.string.settings_theme_light,
                    AppSettings.THEME_DARK to R.string.settings_theme_dark,
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { onChange(settings.copy(themeMode = mode)) },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(settings.wallpaperColors, role = Role.Switch) { onChange(settings.copy(wallpaperColors = it)) }
                        .padding(top = 12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_wallpaper), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = stringResource(R.string.settings_wallpaper_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = settings.wallpaperColors, onCheckedChange = null, modifier = Modifier.padding(start = 12.dp))
                }
            }

            SectionTitle(R.string.settings_section_alerts)
            SettingSlider(
                title = R.string.settings_leave_before,
                description = R.string.settings_leave_before_desc,
                value = settings.leaveBeforeMinutes, range = 5..45, step = 5, format = { "$it min" },
            ) { onChange(settings.copy(leaveBeforeMinutes = it)) }
            SettingSlider(
                title = R.string.settings_alert_before,
                description = R.string.settings_alert_before_desc,
                value = settings.alertStationsBefore, range = 1..4, step = 1,
                format = { if (it == 1) "1 estação" else "$it estações" },
            ) { onChange(settings.copy(alertStationsBefore = it)) }
            SettingSwitch(
                title = R.string.settings_belongings,
                description = R.string.settings_belongings_desc,
                checked = settings.remindBelongings,
            ) { onChange(settings.copy(remindBelongings = it)) }
            // Som do aviso do modo alarme (05/12/2026): discreto por padrão.
            Text(
                text = stringResource(R.string.settings_alarm_sound),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 12.dp),
            )
            listOf(
                AppSettings.ALARM_SOUND_SOFT to (R.string.settings_alarm_sound_soft to R.string.settings_alarm_sound_soft_desc),
                AppSettings.ALARM_SOUND_VIBRATE to (R.string.settings_alarm_sound_vibrate to R.string.settings_alarm_sound_vibrate_desc),
                AppSettings.ALARM_SOUND_ALARM to (R.string.settings_alarm_sound_alarm to R.string.settings_alarm_sound_alarm_desc),
            ).forEach { (sound, texts) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(settings.alarmSound == sound, role = Role.RadioButton) { onChange(settings.copy(alarmSound = sound)) }
                        .padding(vertical = 4.dp),
                ) {
                    RadioButton(selected = settings.alarmSound == sound, onClick = null, modifier = Modifier.padding(12.dp))
                    Column {
                        Text(stringResource(texts.first), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = stringResource(texts.second),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            // Notícias do Metrofor: o padrão é só a que muda o horário; a outra opção traz as demais.
            SectionTitle(R.string.settings_news)
            listOf(
                false to (R.string.settings_news_operations to R.string.settings_news_operations_desc),
                true to (R.string.settings_news_all to R.string.settings_news_all_desc),
            ).forEach { (all, texts) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(settings.allNews == all, role = Role.RadioButton) { onChange(settings.copy(allNews = all)) }
                        .padding(vertical = 4.dp),
                ) {
                    RadioButton(selected = settings.allNews == all, onClick = null, modifier = Modifier.padding(12.dp))
                    Column {
                        Text(stringResource(texts.first), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = stringResource(texts.second),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            SectionTitle(R.string.settings_mobility)
            Text(
                text = stringResource(R.string.settings_mobility_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            listOf(
                Mobility.WALKING to (R.string.mobility_walking to R.string.mobility_walking_desc),
                Mobility.RELAXED to (R.string.mobility_relaxed to R.string.mobility_relaxed_desc),
                Mobility.BIKE to (R.string.mobility_bike to R.string.mobility_bike_desc),
                Mobility.WHEELCHAIR to (R.string.mobility_wheelchair to R.string.mobility_wheelchair_desc),
            ).forEach { (mobility, texts) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(settings.mobility == mobility, role = Role.RadioButton) { onChange(settings.copy(mobility = mobility)) }
                        .padding(vertical = 4.dp),
                ) {
                    RadioButton(selected = settings.mobility == mobility, onClick = null, modifier = Modifier.padding(12.dp))
                    Column {
                        Text(stringResource(texts.first), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = stringResource(texts.second),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            SettingSlider(
                title = R.string.settings_transfer_extra,
                description = R.string.settings_transfer_extra_desc,
                value = settings.transferExtraMinutes, range = 0..10, step = 1, format = { "$it min" },
            ) { onChange(settings.copy(transferExtraMinutes = it)) }

            SectionTitle(R.string.settings_section_data)
            // As viagens recentes de "Planeje sua viagem": só neste celular, com um toque para apagar.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_recent), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = stringResource(R.string.settings_recent_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.TextButton(onClick = onClearRecent, enabled = recentCount > 0) {
                    Text(stringResource(R.string.settings_recent_clear))
                }
            }
            TripLogSection()
            // Redes aprendidas (05/12/2026): quantas, enviar (com o texto à vista) e esquecer.
            LearnedWifiRow()
            if (permissions.complete) {
                SectionTitle(R.string.permissions_title)
                GrantedPermissions()
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenFine)
                    .padding(vertical = 14.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_fine),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.settings_fine_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }
    }
}

/** As quatro telas dos Ajustes finos: cada uma com até 7 valores que já vêm bons. */
enum class FinePage(val title: Int, val subtitle: Int, val icon: ImageVector) {
    ALARM(R.string.fine_alarm, R.string.fine_alarm_sub, Icons.Outlined.Alarm),
    TRIP(R.string.fine_trip, R.string.fine_trip_sub, Icons.Outlined.Train),
    SCREENS(R.string.fine_screens, R.string.fine_screens_sub, Icons.Outlined.Place),
    SENSORS(R.string.fine_sensors, R.string.fine_sensors_sub, Icons.Outlined.Wifi),
}

/** Ajustes finos: a lista das quatro telas ([FinePage]) e Restaurar padrões. */
@Composable
fun FineSettingsScreen(
    onOpen: (FinePage) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(R.string.settings_fine, onBack) {
        Text(
            text = stringResource(R.string.fine_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FinePage.entries.forEach { page ->
            HorizontalDivider()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { onOpen(page) }
                    .padding(vertical = 10.dp),
            ) {
                Icon(page.icon, contentDescription = null)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(page.title), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = stringResource(page.subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        }
        HorizontalDivider()
        OutlinedButton(onClick = onReset, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.settings_reset))
        }
    }
}

/** Uma das telas dos Ajustes finos, com a frase do que ela ajusta no topo. */
@Composable
fun FineSettingsPage(
    page: FinePage,
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    SettingsPage(page.title, onBack) {
        Text(
            text = stringResource(
                when (page) {
                    FinePage.ALARM -> R.string.fine_alarm_intro
                    FinePage.TRIP -> R.string.fine_trip_intro
                    FinePage.SCREENS -> R.string.fine_screens_intro
                    FinePage.SENSORS -> R.string.settings_sensors_desc
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (page) {
            FinePage.ALARM -> {
                SettingSlider(
                    title = R.string.settings_alarm_min_trip,
                    description = R.string.settings_alarm_min_trip_desc,
                    value = settings.alarmMinTripMinutes, range = 5..40, step = 5, format = { "$it min" },
                ) { onChange(settings.copy(alarmMinTripMinutes = it)) }
                SettingSlider(
                    title = R.string.settings_alarm_margin,
                    description = R.string.settings_alarm_margin_desc,
                    value = settings.alarmMarginMinutes, range = 1..10, step = 1, format = { "$it min" },
                ) { onChange(settings.copy(alarmMarginMinutes = it)) }
                SettingSlider(
                    title = R.string.settings_alarm_stations,
                    description = R.string.settings_alarm_stations_desc,
                    value = settings.alarmMarginStations, range = 1..5, step = 1,
                    format = { if (it == 1) "1 estação" else "$it estações" },
                ) { onChange(settings.copy(alarmMarginStations = it)) }
                SettingSlider(
                    title = R.string.settings_alarm_measure,
                    description = R.string.settings_alarm_measure_desc,
                    value = settings.alarmMeasureMinutes, range = 5..30, step = 5, format = { "$it min" },
                ) { onChange(settings.copy(alarmMeasureMinutes = it)) }
                SettingSlider(
                    title = R.string.settings_alarm_check,
                    description = R.string.settings_alarm_check_desc,
                    value = settings.alarmCheckMinutes, range = 0..15, step = 1,
                    format = { if (it == 0) "desligada" else "$it min" },
                ) { onChange(settings.copy(alarmCheckMinutes = it)) }
                SettingSlider(
                    title = R.string.settings_alarm_check_window,
                    description = R.string.settings_alarm_check_window_desc,
                    value = settings.alarmCheckWindowMinutes, range = 1..5, step = 1, format = { "$it min" },
                ) { onChange(settings.copy(alarmCheckWindowMinutes = it)) }
                SettingSlider(
                    title = R.string.settings_alarm_snooze,
                    description = R.string.settings_alarm_snooze_desc,
                    value = settings.alarmSnoozeMinutes, range = 1..5, step = 1, format = { "$it min" },
                ) { onChange(settings.copy(alarmSnoozeMinutes = it)) }
            }
            FinePage.TRIP -> {
                SettingSlider(
                    title = R.string.settings_seated,
                    description = R.string.settings_seated_desc,
                    value = settings.seatedMaxStations, range = 0..5, step = 1,
                    format = { when (it) { 0 -> "não oferecer"; 1 -> "1 estação"; else -> "$it estações" } },
                ) { onChange(settings.copy(seatedMaxStations = it)) }
                SettingSlider(
                    title = R.string.settings_trip_warn,
                    description = R.string.settings_trip_warn_desc,
                    value = settings.tripWarnMeters, range = 500..3_000, step = 250, format = ::formatMeters,
                ) {
                    // O aviso nunca passa do limite em que o modo viagem some.
                    onChange(settings.copy(tripWarnMeters = it, tripMaxMeters = maxOf(settings.tripMaxMeters, it)))
                }
                SettingSlider(
                    title = R.string.settings_trip_max,
                    description = R.string.settings_trip_max_desc,
                    value = settings.tripMaxMeters, range = 1_000..10_000, step = 1_000, format = ::formatMeters,
                ) { onChange(settings.copy(tripMaxMeters = it, tripWarnMeters = minOf(settings.tripWarnMeters, it))) }
                SettingSlider(
                    title = R.string.settings_gps_lost,
                    description = R.string.settings_gps_lost_desc,
                    value = settings.gpsLostSeconds, range = 30..300, step = 30, format = ::formatSeconds,
                ) { onChange(settings.copy(gpsLostSeconds = it)) }
                SettingSlider(
                    title = R.string.settings_late_boarding,
                    description = R.string.settings_late_boarding_desc,
                    value = settings.lateBoardingMinutes, range = 0..10, step = 1, format = { "$it min" },
                ) { onChange(settings.copy(lateBoardingMinutes = it)) }
                SettingSlider(
                    title = R.string.settings_give_up,
                    description = R.string.settings_give_up_desc,
                    value = settings.tripGiveUpMinutes, range = 10..60, step = 5, format = { "$it min" },
                ) { onChange(settings.copy(tripGiveUpMinutes = it)) }
            }
            FinePage.SCREENS -> {
                SettingSlider(
                    title = R.string.settings_nearby_lines,
                    description = R.string.settings_nearby_lines_desc,
                    value = settings.nearbyLinesMeters, range = 500..5_000, step = 500, format = ::formatMeters,
                ) { onChange(settings.copy(nearbyLinesMeters = it)) }
                SettingSlider(
                    title = R.string.settings_bike_you,
                    description = R.string.settings_bike_you_desc,
                    value = settings.bikeNearYouMeters, range = 500..5_000, step = 500, format = ::formatMeters,
                ) { onChange(settings.copy(bikeNearYouMeters = it)) }
                SettingSlider(
                    title = R.string.settings_bike_station,
                    description = R.string.settings_bike_station_desc,
                    value = settings.bikeNearStationMeters, range = 200..1_500, step = 100, format = ::formatMeters,
                ) { onChange(settings.copy(bikeNearStationMeters = it)) }

                SettingSlider(
                    title = R.string.settings_walk_station,
                    description = R.string.settings_walk_station_desc,
                    value = settings.walkToStationMeters, range = 1_000..10_000, step = 1_000, format = ::formatMeters,
                ) { onChange(settings.copy(walkToStationMeters = it)) }
                val delayedOff = stringResource(R.string.settings_delayed_train_off)
                SettingSlider(
                    title = R.string.settings_delayed_train,
                    description = R.string.settings_delayed_train_desc,
                    value = settings.delayedTrainMinutes, range = 0..20, step = 1,
                    format = { if (it == 0) delayedOff else "$it min" },
                ) { onChange(settings.copy(delayedTrainMinutes = it)) }
                val longGapOff = stringResource(R.string.settings_long_gap_off)
                SettingSlider(
                    title = R.string.settings_long_gap,
                    description = R.string.settings_long_gap_desc,
                    value = settings.longGapMinutes, range = 0..180, step = 15,
                    format = { if (it == 0) longGapOff else "${formatGap(it)} ou mais" },
                ) { onChange(settings.copy(longGapMinutes = it)) }
            }
            FinePage.SENSORS -> {
                // Sensores (04/12/2026): o que o modo viagem e o modo alarme usam além do GPS.
                SettingSwitch(
                    title = R.string.settings_station_wifi,
                    description = R.string.settings_station_wifi_desc,
                    checked = settings.useStationWifi,
                ) { onChange(settings.copy(useStationWifi = it)) }
                SettingSwitch(
                    title = R.string.settings_motion,
                    description = R.string.settings_motion_desc,
                    checked = settings.useMotion,
                ) { onChange(settings.copy(useMotion = it)) }
                SettingSlider(
                    title = R.string.settings_home_gps,
                    description = R.string.settings_home_gps_desc,
                    value = settings.homeGpsSeconds, range = 5..60, step = 5, format = ::formatSeconds,
                ) { onChange(settings.copy(homeGpsSeconds = it)) }
                SettingSlider(
                    title = R.string.settings_home_fix_hold,
                    description = R.string.settings_home_fix_hold_desc,
                    value = settings.homeFixHoldSeconds, range = 30..300, step = 30, format = ::formatSeconds,
                ) { onChange(settings.copy(homeFixHoldSeconds = it)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPage(title: Int, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(title), modifier = Modifier.asHeading()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) { content() }
    }
}

/**
 * O registro das viagens ([TripLog]): ligar e desligar, mandar por e-mail (a
 * pessoa vê o e-mail inteiro antes de enviar) e apagar.
 */
@Composable
private fun TripLogSection() {
    val context = LocalContext.current
    val on by TripLog.enabled.collectAsState()
    var refresh by remember { mutableIntStateOf(0) }
    val count = remember(refresh, on) { TripLog.trips().size }
    SettingSwitch(
        title = R.string.settings_trip_log,
        description = R.string.settings_trip_log_desc,
        checked = on,
    ) { TripLog.setEnabled(context, it) }
    Text(
        // Em português o plural trata 0 como singular ("0 viagem"): o zero tem texto próprio.
        text = if (count == 0) {
            stringResource(R.string.settings_trip_log_none)
        } else {
            pluralStringResource(R.plurals.settings_trip_log_count, count, count)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            enabled = count > 0,
            onClick = { TripLog.emailIntent(context)?.let { runCatching { context.startActivity(it) } } },
        ) { Text(stringResource(R.string.settings_trip_log_send)) }
        OutlinedButton(
            enabled = count > 0,
            onClick = {
                TripLog.clear()
                refresh++
            },
        ) { Text(stringResource(R.string.settings_trip_log_clear)) }
    }
}

@Composable
private fun SectionTitle(text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp).asHeading(),
    )
}

/** Um ajuste de ligar e desligar, com explicação curta. */
@Composable
private fun SettingSwitch(title: Int, description: Int, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        // A linha inteira é a chave: o leitor de tela diz o nome junto de "ativado".
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChecked),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = null, modifier = Modifier.padding(start = 12.dp))
        }
        HorizontalDivider(modifier = Modifier.padding(top = 12.dp))
    }
}

/** Um ajuste: nome, explicação curta e um controle deslizante com o valor atual. */
@Composable
private fun SettingSlider(
    title: Int,
    description: Int,
    value: Int,
    range: IntRange,
    step: Int,
    format: (Int) -> String,
    onValue: (Int) -> Unit,
) {
    val name = stringResource(title)
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = format(value),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = stringResource(description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { raw ->
                val snapped = (((raw - range.first) / step).roundToInt() * step + range.first)
                    .coerceIn(range.first, range.last)
                if (snapped != value) onValue(snapped)
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / step - 1,
            // Sem isto, o leitor de tela diz só "15.0": falta o nome do ajuste e a unidade.
            modifier = Modifier.semantics {
                contentDescription = name
                stateDescription = format(value)
            },
        )
        HorizontalDivider()
    }
}

private fun formatMeters(meters: Int): String =
    if (meters < 1_000) "$meters m" else String.format(java.util.Locale.US, "%.1f km", meters / 1000.0)
        .replace(".0 km", " km").replace('.', ',')

private fun formatSeconds(seconds: Int): String = when {
    seconds < 60 -> "$seconds s"
    seconds % 60 == 0 -> "${seconds / 60} min"
    else -> "${seconds / 60} min ${seconds % 60} s"
}

/** "Redes aprendidas neste celular: 4 · 2 para enviar", com Ver e enviar e Esquecer ([WifiLearning]). */
@Composable
private fun LearnedWifiRow() {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val state = remember(version) { WifiLearning.load(context) }
    val learned = state.learned().size
    val toSend = state.toSend().size
    var dialog by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(stringResource(R.string.settings_wifi_learned), style = MaterialTheme.typography.bodyLarge)
        Text(
            text = stringResource(R.string.settings_wifi_learned_desc, learned, toSend),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            TextButton(enabled = toSend > 0, onClick = { dialog = true }) { Text(stringResource(R.string.wifi_share_see)) }
            TextButton(enabled = state.seen.isNotEmpty(), onClick = {
                WifiLearning.clear(context)
                version++
            }) { Text(stringResource(R.string.settings_wifi_learned_clear)) }
        }
    }
    if (dialog) WifiShareDialog(onDismiss = { dialog = false; version++ })
}

