package io.github.giova.metroceara.ui

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.DirectionsSubway
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.HomeBlock
import io.github.giova.metroceara.data.Route
import io.github.giova.metroceara.ui.theme.routeColor

/**
 * Os botões da barra de baixo (Início, Planeje sua viagem, Linhas). Nina e Mais não
 * são abas: a Nina abre o WhatsApp e o Mais abre a lista por cima.
 */
enum class HomeTab { HOME, ROUTES, LINES }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutesScreen(
    routes: List<Route>,
    stationCount: (Route) -> Int,
    onRouteClick: (Route) -> Unit,
    /** A aba aberta; fica com quem chama para sobreviver à ida e volta de uma linha. */
    tab: HomeTab = HomeTab.HOME,
    onTab: (HomeTab) -> Unit = {},
    /** Os blocos da tela inicial que aparecem, na ordem da pessoa. */
    blocks: List<HomeBlock> = emptyList(),
    /** Os blocos da aba "Planeje sua viagem": "Para onde você vai?" e Trabalho e Casa. */
    routeBlocks: List<HomeBlock> = emptyList(),
    /** Desenha um bloco. */
    block: @Composable (HomeBlock) -> Unit = {},
    /** Desenha um bloco da aba "Planeje sua viagem" (Trabalho e Casa sempre como atalhos). */
    routeBlock: @Composable (HomeBlock) -> Unit = block,
    /** Por cima de tudo: o aviso de horários antigos. */
    header: (@Composable () -> Unit)? = null,
    /** Antes até dos avisos do Metrofor: o aviso de descer, para quem está na estação agora. */
    alarm: (@Composable () -> Unit)? = null,
    /** O Início apareceu ou saiu da tela: fora dele, a viagem em andamento fica numa faixa no topo. */
    onShown: (Boolean) -> Unit = {},
    /** O que a lista do Mais abre. */
    menu: HomeMenuActions = HomeMenuActions(),
    /** Debaixo da busca e de Casa e Trabalho, em "Planeje sua viagem": as viagens recentes. */
    routesExtra: (@Composable () -> Unit)? = null,
    /** No fim da tela inicial, depois dos blocos: o que pode esperar o horário. */
    homeFooter: (@Composable () -> Unit)? = null,
    /** Os avisos com "Desfazer" (o que a pessoa acabou de esconder). */
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    DisposableEffect(tab) {
        onShown(tab == HomeTab.HOME)
        onDispose { onShown(false) }
    }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    if (moreOpen) HomeMoreSheet(actions = menu, onDismiss = { moreOpen = false })
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    val (title, subtitle) = when (tab) {
                        HomeTab.HOME -> R.string.app_name to R.string.subtitle
                        HomeTab.ROUTES -> R.string.routes_title to R.string.routes_subtitle
                        HomeTab.LINES -> R.string.routes_lines to R.string.lines_subtitle
                    }
                    Column {
                        Text(stringResource(title), modifier = Modifier.asHeading())
                        Text(
                            text = stringResource(subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                // Com cinco botões, a letra diminui um pouco para "Planeje sua viagem"
                // continuar em duas linhas mesmo com a letra grande do celular.
                val five = menu.onNina != null
                TabItem(tab == HomeTab.HOME, Icons.Outlined.Home, R.string.tab_home, five) { onTab(HomeTab.HOME) }
                TabItem(tab == HomeTab.ROUTES, Icons.Outlined.Explore, R.string.tab_routes, five) { onTab(HomeTab.ROUTES) }
                TabItem(tab == HomeTab.LINES, Icons.Outlined.DirectionsSubway, R.string.routes_lines, five) { onTab(HomeTab.LINES) }
                // A Nina também fica na barra (e no Mais): um toque abre direto o WhatsApp
                // da Super NINA. Some onde ela não atende (Sobral, Cariri).
                menu.onNina?.let { onNina ->
                    val description = stringResource(R.string.menu_nina_desc)
                    NavigationBarItem(
                        selected = false,
                        onClick = onNina,
                        // Cores próprias do desenho: sem tingir.
                        icon = { Image(painterResource(R.drawable.ic_nina), contentDescription = null, modifier = Modifier.size(24.dp)) },
                        label = { TabLabel(R.string.menu_nina, five) },
                        modifier = Modifier.semantics { contentDescription = description },
                    )
                }
                TabItem(moreOpen, Icons.Filled.Menu, R.string.tab_more, five) { moreOpen = true }
            }
        },
    ) { padding ->
        val listState = rememberLazyListState()
        // O aviso de descer entra por cima com a lista já na tela: sem isto, ela continua no
        // bloco de antes e o cartão fica escondido acima. Quem já rolou a lista não é puxado.
        LaunchedEffect(alarm != null, tab) {
            if (alarm != null && tab == HomeTab.HOME) {
                withFrameNanos { }
                if (listState.firstVisibleItemIndex <= 1 && listState.firstVisibleItemScrollOffset < 40) listState.scrollToItem(0)
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (tab) {
                HomeTab.HOME -> {
                    alarm?.let { a -> item(key = "alarme") { a() } }
                    // Os avisos do Metrofor, quando são o primeiro bloco, vêm antes de tudo.
                    val noticesFirst = blocks.firstOrNull() == HomeBlock.NOTICES
                    if (noticesFirst) item(key = HomeBlock.NOTICES.key) { block(HomeBlock.NOTICES) }
                    header?.let { h -> item(key = "topo") { h() } }
                    blocks.drop(if (noticesFirst) 1 else 0).forEach { b -> item(key = b.key) { block(b) } }
                    homeFooter?.let { f -> item(key = "fim") { f() } }
                    item {
                        Text(
                            text = stringResource(R.string.unofficial),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                    }
                }
                HomeTab.ROUTES -> {
                    routeBlocks.forEach { b -> item(key = b.key) { routeBlock(b) } }
                    routesExtra?.let { extra -> item(key = "recentes") { extra() } }
                }
                HomeTab.LINES -> items(routes, key = { it.id }) { route ->
                    RouteCard(
                        route = route,
                        stationCount = stationCount(route),
                        onClick = { onRouteClick(route) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.TabItem(selected: Boolean, icon: ImageVector, label: Int, small: Boolean, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = null) },
        label = { TabLabel(label, small) },
    )
}

/** "Planeje sua viagem" quebra em duas linhas em vez de virar "Planeje…". */
@Composable
private fun TabLabel(label: Int, small: Boolean) {
    val density = LocalDensity.current
    val scale = tabFontScale(density.fontScale, LocalConfiguration.current.screenWidthDp)
    CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
        Text(
            text = stringResource(label),
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = if (small) 13.sp else 14.sp,
            fontSize = if (small) 11.sp else MaterialTheme.typography.labelMedium.fontSize,
            letterSpacing = if (small) 0.sp else MaterialTheme.typography.labelMedium.letterSpacing,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RouteCard(route: Route, stationCount: Int, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            // IntrinsicSize.Min dá altura ao Row para a faixa colorida poder esticar.
            modifier = Modifier
                .height(IntrinsicSize.Min)
                .padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Faixa com a cor oficial da linha, vinda do próprio GTFS.
            Spacer(
                modifier = Modifier
                    .padding(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .width(8.dp)
                    .fillMaxHeight()
                    .background(routeColor(route.colorHex)),
            )
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Text(route.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = route.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Linha sem viagens na grade do dia (o VLT Aeroporto, no sábado).
                Text(
                    text = if (stationCount == 0) {
                        stringResource(R.string.route_not_running_today)
                    } else {
                        pluralStringResource(R.plurals.stations_count, stationCount, stationCount)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
