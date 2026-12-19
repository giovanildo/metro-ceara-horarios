package io.github.giova.metroceara.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Os blocos da tela inicial, que a pessoa pode pôr em outra ordem ou esconder. */
enum class HomeBlock(val key: String) {
    /** Trabalho e Casa. */
    PLACES("lugares"),

    /** As duas estações mais próximas: sempre aparecem (é o motivo do app). */
    STATIONS("estacoes"),

    /** Avisos do Metrofor (operação especial, feriado, ENEM). */
    NOTICES("aviso"),

    /** "Para onde você vai?". */
    SEARCH("busca"),
    ROUTINES("rotinas"),

    /** Bicicletar mais perto: aparece no padrão; "Não uso o Bicicletar", na janela dele, esconde. */
    BIKE("bike"),
    LINES("linhas"),
    ;

    /** Este bloco não pode ser escondido. */
    val fixed: Boolean get() = this == STATIONS

    /**
     * Fica só nas abas "Planeje sua viagem" (a busca) e Linhas, não na tela inicial.
     * Trabalho e Casa ficam nas duas: no topo da tela inicial, com a hora de chegada,
     * e debaixo da busca.
     */
    val inRoutes: Boolean get() = this == SEARCH || this == LINES
}

/** "Com que frequência você anda de metrô ou VLT?", do Conte sobre você. */
enum class RideFrequency(val key: String) {
    DAILY("todo_dia"),
    SOMETIMES("as_vezes"),
    VISITOR("conhecendo"),
    ;

    companion object {
        fun of(key: String?): RideFrequency? = entries.firstOrNull { it.key == key }
    }
}

/**
 * O jeito de mostrar os horários na estação aberta. Cada pessoa entende melhor um.
 * "Minha viagem primeiro" ("viagem") saiu na 1.125: sem a última viagem na tela
 * inicial (1.124), virou a lista dos sentidos; quem tinha esse jeito volta ao padrão.
 */
enum class HomeStyle(val key: String) {
    RAIL("trilho"),
    SIDES("lados"),
    ASK_FIRST("pergunta"),
    PHRASES("frases"),
    CLASSIC("classico"),
    ;

    companion object {
        val DEFAULT = RAIL
        fun of(key: String?): HomeStyle = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

/**
 * A tela inicial de cada pessoa: a ordem dos blocos, os escondidos e os ajustes
 * de "Conte sobre você". Fica só no aparelho.
 */
data class HomeLayout(
    val order: List<HomeBlock> = DEFAULT_ORDER,
    val hidden: Set<HomeBlock> = DEFAULT_HIDDEN,
    /**
     * Levo bike no metrô: a regra da bike no cartão ([bikeRule]). null = não respondeu:
     * aparece; só um "não" esconde. O Bicicletar é à parte ([HomeBlock.BIKE] em [hidden]).
     */
    val bike: Boolean? = null,
    /** Pago meia ou tenho gratuidade: passagem e guia da meia no cartão. */
    val halfFare: Boolean = false,
    /** Preciso de elevador ou rampa: acessibilidade da estação no cartão. */
    val access: Boolean = false,
    /** Como os horários aparecem na estação aberta (Personalizar a tela inicial). */
    val style: HomeStyle = HomeStyle.DEFAULT,
    /** Resposta de "Com que frequência…"; null = não respondeu. */
    val frequency: RideFrequency? = null,
    /**
     * Casa e Trabalho (ou a ida e volta) recolhidos numa linha "Mostrar", como o
     * saldo escondido dos apps de banco: fica assim até a pessoa tocar de novo.
     */
    val placesCollapsed: Boolean = false,
    /** A última viagem na estação aberta recolhida numa linha "Mostrar". */
    val tripsCollapsed: Boolean = false,
) {
    /** A regra da bike no cartão: no padrão aparece; só um "não" esconde. */
    val bikeRule: Boolean get() = bike != false

    /** O bloco aparece na tela inicial. */
    fun shows(block: HomeBlock): Boolean = when {
        block.fixed -> true
        // Sem opção de esconder desde a reorganização: quem escondeu antes não ficava sem eles.
        block.inRoutes -> true
        else -> block !in hidden
    }

    /** "Vou ao trabalho ou à escola": Trabalho e Casa aparecem. */
    val commute: Boolean get() = HomeBlock.PLACES !in hidden

    /** Os blocos da tela inicial, na ordem da pessoa (sem os da aba Rotas). */
    val homeOrder: List<HomeBlock> get() = order.filterNot { it.inRoutes }

    /**
     * Quem anda todo dia vê Casa, Trabalho e as rotinas; quem está conhecendo a
     * cidade, não. "Às vezes" não muda nada.
     */
    fun withFrequency(answer: RideFrequency): HomeLayout = when (answer) {
        RideFrequency.DAILY -> withVisible(HomeBlock.PLACES, true).withVisible(HomeBlock.ROUTINES, true)
        RideFrequency.VISITOR -> withVisible(HomeBlock.PLACES, false).withVisible(HomeBlock.ROUTINES, false)
        RideFrequency.SOMETIMES -> this
    }.copy(frequency = answer)

    fun withVisible(block: HomeBlock, visible: Boolean): HomeLayout =
        if (block.fixed) this else copy(hidden = if (visible) hidden - block else hidden + block)

    /** Sobe ([delta] = -1) ou desce (+1) um bloco da tela inicial. */
    fun moved(block: HomeBlock, delta: Int): HomeLayout {
        val home = homeOrder
        val i = home.indexOf(block)
        val j = i + delta
        if (i < 0 || j !in home.indices) return this
        return copy(order = home.toMutableList().apply { add(j, removeAt(i)) } + order.filter { it.inRoutes })
    }

    /**
     * Só a ordem e o que aparece na tela inicial: os ajustes de bike, meia e
     * acessibilidade ficam, e Casa, Trabalho e rotinas continuam como estão
     * (quem usa não os perde).
     */
    fun resetOrder(): HomeLayout = copy(order = DEFAULT_ORDER, hidden = hidden intersect DEFAULT_HIDDEN)

    val isDefaultOrder: Boolean
        get() = homeOrder == DEFAULT_ORDER.filterNot { it.inRoutes } && hidden.none { !it.inRoutes && it !in DEFAULT_HIDDEN }

    companion object {
        /** O perfil da maioria: ver logo o próximo metrô das estações perto. */
        val DEFAULT_ORDER = listOf(
            HomeBlock.NOTICES, HomeBlock.PLACES, HomeBlock.STATIONS, HomeBlock.ROUTINES, HomeBlock.BIKE,
            HomeBlock.SEARCH, HomeBlock.LINES,
        )

        /**
         * Fora da tela inicial até a pessoa usar: definir Casa ou Trabalho, ou criar uma
         * rotina, mostra o bloco ([HomeLayoutStore.show]).
         */
        val DEFAULT_HIDDEN = setOf(HomeBlock.PLACES, HomeBlock.ROUTINES)

        /** O padrão sem nada gravado, para quem já tem lugares ou rotinas salvos. */
        fun defaultHidden(hasPlaces: Boolean, hasRoutines: Boolean): Set<HomeBlock> =
            DEFAULT_HIDDEN.filterNot { (it == HomeBlock.PLACES && hasPlaces) || (it == HomeBlock.ROUTINES && hasRoutines) }.toSet()

        /**
         * Até a 1.151 "Levo bike" valia também para o Bicicletar: quem tinha desligado
         * continua sem os dois, agora que são separados.
         */
        fun splitBike(bike: Boolean?, hidden: Set<HomeBlock>): Set<HomeBlock> =
            if (bike == false) hidden + HomeBlock.BIKE else hidden

        /** O padrão até a v1.86, com os avisos depois das estações. */
        private val OLD_HOME_ORDER = listOf(
            HomeBlock.PLACES, HomeBlock.STATIONS, HomeBlock.NOTICES, HomeBlock.ROUTINES, HomeBlock.BIKE,
        )

        /** Quem nunca mudou a ordem passa para o padrão novo; uma ordem escolhida fica como está. */
        fun withNoticesOnTop(order: List<HomeBlock>): List<HomeBlock> =
            if (order.filterNot { it.inRoutes } == OLD_HOME_ORDER) DEFAULT_ORDER else order
    }
}

/** Guarda o [HomeLayout] no aparelho e avisa a interface quando muda. */
object HomeLayoutStore {

    // A chave "notices_on_top" (1.87) marcava a mudança sem gravar a ordem: na abertura
    // seguinte os avisos voltavam para baixo. Esta refaz a mudança, agora gravada.
    private const val KEY_NOTICES_ON_TOP = "notices_on_top_2"

    /** "Levo bike" e o Bicicletar já foram separados neste aparelho. */
    private const val KEY_BIKE_SPLIT = "bike_split"

    private val state = MutableStateFlow<HomeLayout?>(null)

    fun flow(context: Context): StateFlow<HomeLayout?> {
        if (state.value == null) state.value = load(context)
        return state.asStateFlow()
    }

    fun save(context: Context, layout: HomeLayout) {
        prefs(context).edit {
            putString("order", layout.order.joinToString(",") { it.key })
            putString("hidden", layout.hidden.joinToString(",") { it.key })
            putAnswer("bike", layout.bike)
            putBoolean("half_fare", layout.halfFare)
            putBoolean("access", layout.access)
            putString("style", layout.style.key)
            putString("frequency", layout.frequency?.key)
            putBoolean("places_collapsed", layout.placesCollapsed)
            putBoolean("trips_collapsed", layout.tripsCollapsed)
        }
        state.value = layout
    }

    /** Mostra o bloco na tela inicial: a pessoa acabou de definir um lugar ou criar uma rotina. */
    fun show(context: Context, block: HomeBlock) {
        val layout = flow(context).value ?: return
        if (block in layout.hidden) save(context, layout.withVisible(block, true))
    }

    /** Sem resposta, a chave não fica gravada: continua valendo o padrão do app. */
    private fun SharedPreferences.Editor.putAnswer(key: String, answer: Boolean?) {
        if (answer == null) remove(key) else putBoolean(key, answer)
    }

    private fun SharedPreferences.answer(key: String): Boolean? =
        if (contains(key)) getBoolean(key, false) else null

    private fun load(context: Context): HomeLayout {
        val p = prefs(context)
        fun blocks(text: String?) = text.orEmpty().split(",").mapNotNull { k -> HomeBlock.entries.firstOrNull { it.key == k } }
        // Bloco novo numa versão futura entra no lugar dele no padrão.
        val saved = blocks(p.getString("order", null)).distinct()
        val order = if (saved.isEmpty()) HomeLayout.DEFAULT_ORDER else {
            HomeLayout.DEFAULT_ORDER.filter { it !in saved }.fold(saved) { acc, missing ->
                val at = HomeLayout.DEFAULT_ORDER.indexOf(missing).coerceAtMost(acc.size)
                acc.toMutableList().apply { add(at, missing) }
            }
        }
        // Uma vez só: depois disso, pôr os avisos de volta embaixo tem de ficar valendo.
        val migrate = !p.getBoolean(KEY_NOTICES_ON_TOP, false)
        val current = if (migrate) HomeLayout.withNoticesOnTop(order) else order
        if (migrate) {
            p.edit {
                putBoolean(KEY_NOTICES_ON_TOP, true)
                if (current != order) putString("order", current.joinToString(",") { it.key })
            }
        }
        var hidden = if (p.contains("hidden")) blocks(p.getString("hidden", null)).filterNot { it.fixed }.toSet()
            else HomeLayout.defaultHidden(
                hasPlaces = !Places.all(context).value.isNullOrEmpty(),
                hasRoutines = !LeaveStore.routines(context).value.isNullOrEmpty(),
            )
        val bike = p.answer("bike")
        if (!p.getBoolean(KEY_BIKE_SPLIT, false)) {
            val split = HomeLayout.splitBike(bike, hidden)
            p.edit {
                putBoolean(KEY_BIKE_SPLIT, true)
                if (split != hidden) putString("hidden", split.joinToString(",") { it.key })
            }
            hidden = split
        }
        return HomeLayout(
            order = current,
            hidden = hidden,
            bike = bike,
            halfFare = p.getBoolean("half_fare", false),
            access = p.getBoolean("access", false),
            style = HomeStyle.of(p.getString("style", null)),
            frequency = RideFrequency.of(p.getString("frequency", null)),
            placesCollapsed = p.getBoolean("places_collapsed", false),
            tripsCollapsed = p.getBoolean("trips_collapsed", false),
        )
    }

    /**
     * A apresentação (Conheça o app, depois o Conte sobre você) aparece sozinha só na
     * primeira abertura depois de instalar. Quem atualiza de uma versão anterior já
     * arrumou o app do seu jeito: não pergunta.
     *
     * A marca "já viu" mora num arquivo fora do backup do Android (res/xml/backup_rules.xml
     * e data_extraction_rules.xml): quem desinstala e instala de novo recebe as
     * configurações de volta pelo backup, mas vê a apresentação outra vez. A marca
     * antiga, no metrofor_home_layout (que vai no backup), não é mais lida.
     */
    fun shouldAskProfile(context: Context): Boolean {
        val p = firstRunPrefs(context)
        if (p.getBoolean(KEY_PROFILE_SEEN, false)) return false
        val fresh = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.firstInstallTime == info.lastUpdateTime
        }.getOrDefault(false)
        if (!fresh) markProfileSeen(context)
        return fresh
    }

    fun markProfileSeen(context: Context) {
        firstRunPrefs(context).edit { putBoolean(KEY_PROFILE_SEEN, true) }
    }

    private const val KEY_PROFILE_SEEN = "profile_seen"

    /** Fora do backup: o nome do arquivo está nas regras de res/xml (mudou aqui, mude lá). */
    private const val FIRST_RUN_PREFS = "metrofor_primeira_abertura"

    private fun firstRunPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(FIRST_RUN_PREFS, Context.MODE_PRIVATE)

    // Arquivo próprio: "Restaurar padrões" das configurações não mexe aqui.
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("metrofor_home_layout", Context.MODE_PRIVATE)
}
