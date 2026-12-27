package io.github.giova.metroceara.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.giova.metroceara.R
import kotlinx.coroutines.launch

/**
 * O que a lista do Mais abre. Item sem ação (null) não aparece: Passagem sem
 * guia no regras.json; Nina longe das linhas da Super NINA (vale para a barra).
 */
class HomeMenuActions(
    /** Caça-estações e Cruzadinha, em "Para a viagem". */
    val onPassatempos: () -> Unit = {},
    val onFareGuide: (() -> Unit)? = null,
    /** Abre direto o WhatsApp da Super NINA. Fica só na barra de baixo, não na lista. */
    val onNina: (() -> Unit)? = null,
    /** "Feriados e dias especiais": o que o Metrofor anunciou, dia a dia. */
    val onSpecialDays: () -> Unit = {},
    val onRoutines: () -> Unit = {},
    val onCommute: () -> Unit = {},
    val onProfile: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onSources: () -> Unit = {},
    val onAbout: () -> Unit = {},
    /** "Conheça o app": o tour, um recurso por vez. */
    val onTour: () -> Unit = {},
    val onShare: () -> Unit = {},
)

/**
 * A lista do Mais (barra de baixo): sobe de baixo por cima da tela, que escurece.
 * Fecha arrastando para baixo, tocando fora ou no voltar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeMoreSheet(actions: HomeMenuActions, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty()
    }
    // Fecha a lista e depois abre o destino, para a volta cair na tela inicial.
    fun go(action: () -> Unit) {
        scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
        action()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.tab_more),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, bottom = 4.dp).asHeading(),
            )
            // Passatempos entra no grupo da viagem (o jogo é para o metrô), sem destaque.
            // A Nina não aparece aqui: já está na barra de baixo.
            MenuGroup(R.string.menu_group_trip)
            actions.onFareGuide?.let {
                MenuRow(Icons.Outlined.ConfirmationNumber, R.string.menu_fare, R.string.menu_fare_sub) { go(it) }
            }
            MenuRow(Icons.Outlined.Extension, R.string.menu_passatempos, R.string.menu_passatempos_sub) { go(actions.onPassatempos) }
            MenuGroup(R.string.menu_group_daily)
            MenuRow(Icons.Outlined.CalendarMonth, R.string.special_days_title, R.string.menu_special_days_sub) { go(actions.onSpecialDays) }
            MenuRow(Icons.Outlined.SwapHoriz, R.string.menu_commute, R.string.menu_commute_sub) { go(actions.onCommute) }
            MenuRow(Icons.Outlined.Repeat, R.string.routines_title, R.string.menu_routines_sub) { go(actions.onRoutines) }
            MenuGroup(R.string.menu_group_mine)
            MenuRow(Icons.Outlined.Face, R.string.menu_profile, R.string.menu_profile_sub) { go(actions.onProfile) }
            MenuRow(Icons.Outlined.Settings, R.string.settings_title, R.string.menu_settings_sub) { go(actions.onSettings) }
            MenuGroup(R.string.menu_group_app)
            MenuRow(Icons.Outlined.Explore, R.string.menu_tour, R.string.menu_tour_sub) { go(actions.onTour) }
            MenuRow(Icons.Outlined.TravelExplore, R.string.sources_title) { go(actions.onSources) }
            MenuRow(Icons.Outlined.Info, R.string.menu_about, R.string.menu_about_sub) { go(actions.onAbout) }
            // Rodapé: passar o app sempre à vista e a versão (ajuda quando mandam print).
            HorizontalDivider(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                FilledTonalButton(onClick = { go(actions.onShare) }) {
                    Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.menu_share), modifier = Modifier.padding(start = 8.dp))
                }
                Text(
                    text = stringResource(R.string.menu_version, version),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun MenuGroup(title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp).asHeading(),
    )
}

@Composable
private fun MenuRow(icon: ImageVector, title: Int, subtitle: Int? = null, onClick: () -> Unit) =
    MenuRowContent(icon = { Icon(icon, contentDescription = null) }, title = title, subtitle = subtitle, onClick = onClick)

@Composable
private fun MenuRowContent(
    icon: @Composable () -> Unit,
    title: Int,
    modifier: Modifier = Modifier,
    subtitle: Int? = null,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        icon()
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            subtitle?.let {
                Text(
                    stringResource(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
