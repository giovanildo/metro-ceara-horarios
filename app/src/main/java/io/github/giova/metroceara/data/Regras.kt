package io.github.giova.metroceara.data

import android.content.Context
import java.io.File
import java.text.Normalizer
import org.json.JSONArray
import org.json.JSONObject

/** Uma notícia do site do Metrofor ("noticias", posto pelo espelho): dia ("AAAA-MM-DD"), manchete e link. */
data class MetroforNews(val day: String, val title: String, val link: String?)

/** A regra de bike de um dia especial: as linhas (vazio = todas com bike) e as janelas (vazio = sem bike). */
data class BikeSpecialDay(val lines: Set<String>, val windows: List<BikeWindow>)

/** Endereço de uma estação e, se o GTFS a põe no lugar errado, a posição certa. */
data class StationInfo(
    val name: String,
    val address: String,
    val lat: Double?,
    val lon: Double?,
    /** Debaixo da terra: o sinal do celular (e o GPS) costuma falhar. */
    val underground: Boolean = false,
    /** Aviso livre do regras.json, mostrado na tela da estação abaixo da passagem. */
    val notice: String? = null,
    /** Elevador, rampa e escada; null quando ainda não temos os dados da estação. */
    val access: StationAccess? = null,
)

/**
 * O que a estação tem para chegar à plataforma, segundo o Metrofor: quantos
 * elevadores, escadas rolantes, rampas, escadas fixas e plataformas elevatórias
 * (a que sobe a escada com a cadeira de rodas, ligada por um funcionário).
 */
data class StationAccess(
    val elevators: Int,
    val escalators: Int,
    val ramps: Int,
    val stairs: Int,
    val lifts: Int = 0,
) {
    /** Como uma cadeira de rodas chega à plataforma. */
    val way: AccessWay get() = when {
        elevators > 0 -> AccessWay.ELEVATOR
        lifts > 0 -> AccessWay.LIFT
        ramps > 0 -> AccessWay.RAMP
        else -> AccessWay.STAIRS_ONLY
    }
}

enum class AccessWay {
    ELEVATOR,
    /** Sem elevador: plataforma elevatória, pedida na bilheteria. */
    LIFT,
    RAMP,
    /** Só escada: precisa da ajuda de um funcionário. */
    STAIRS_ONLY,
}

/**
 * Um dia de operação especial anunciado numa notícia do Metrofor (feriado, ENEM,
 * eleição): a manchete, o link, se a notícia diz que o horário não muda, as
 * linhas que não circulam (nomes em minúsculas) e, quando a notícia traz, o
 * horário aproximado de cada linha.
 */
data class SpecialOperation(
    val title: String,
    val link: String?,
    val normal: Boolean,
    val stopped: Set<String>,
    /** Primeira e última hora de cada linha (nome em minúsculas), da tabela da notícia; aproximadas. */
    val hours: Map<String, Pair<Int, Int>> = emptyMap(),
    /** As mesmas horas com o nome da linha como na notícia, na ordem dela (para o texto de compartilhar). */
    val hoursByLine: List<Pair<String, Pair<Int, Int>>> = emptyList(),
    /** Quando o Metrofor publicou a notícia ("AAAA-MM-DD"). */
    val published: String? = null,
    /** As linhas que não pararam seguem o horário comum ("grade_comum"). */
    val othersAsUsual: Boolean = false,
)

/**
 * Por que a estação tem esse nome (regras.json "nomes", a mesma pesquisa do site):
 * [slug] é o da página da estação no site (estacoes/<slug>/).
 */
data class NameStory(val slug: String, val text: String, val source: String, val link: String?) {
    companion object {
        /**
         * O slug do site (tools/site.py): o nome oficial sem acento, minúsculo, com hífens.
         * "Francisco Alves Marinho (Jereissati)" → "francisco-alves-marinho".
         */
        fun slug(stationName: String): String {
            val name = StationNames.official(JourneyPlanner.plainName(stationName)).replace(Regex("\\s*\\(.*\\)$"), "")
            return java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
                .lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        }
    }
}

/** Vale enquanto as regras não trouxerem o endereço. */
const val BIKE_SHARE_SITE = "https://www.bicicletar.com.br/"

/**
 * Super NINA (regras.json "nina"): denúncia de importunação pelo WhatsApp. O menu
 * mostra só o rostinho e "Nina", e o toque abre a conversa direto.
 */
data class Nina(val whatsapp: String, val lines: Set<String>) {
    val link: String get() = "https://wa.me/$whatsapp"

    /** Atende quem usa [routeName]? Sem linha conhecida, mostra (melhor sobrar que faltar). */
    fun serves(routeName: String?): Boolean = routeName == null || routeName.trim().lowercase() in lines
}

/** Aviso que vale para todas as estações de uma linha (regras.json "avisos_das_linhas"), com a chave da fonte. */
data class LineNotice(val text: String, val source: String?)

/** Cor de uma linha ("ce0f2e") no tema claro e no tema escuro. */
data class LineColor(val light: String, val dark: String)

/** Uma integração entre duas estações, com a passagem em cada sentido. */
data class IntegracaoRegra(
    val a: String,
    val b: String,
    val walkMinutes: Int,
    val note: String,
    val aToB: TransferRule,
    val bToA: TransferRule,
)

/**
 * As regras do Metrofor que não vêm no GTFS (bike no metrô, integrações,
 * passagem e horários de pico), de `assets/regras.json` — o mesmo arquivo que o
 * `tools/build_db.py` e a versão web usam. O espelho publica uma cópia dele, que
 * o app baixa a cada abertura ([update]): mudar uma regra no GitHub chega aos
 * celulares sem versão nova. Sem cópia baixada (ou com erro nela), vale a do APK.
 */
class Regras(
    val bikeByLine: Map<String, BikeRule>,
    val bikeByStation: Map<String, BikeRule>,
    val integracoes: List<IntegracaoRegra>,
    /** Faixas de pico, em minutos desde a meia-noite (início incluído, fim não). */
    val peak: List<IntRange> = emptyList(),
    /** Regra de bike de dias especiais ("AAAA-MM-DD"), no lugar da do dia da semana. */
    val bikeSpecialDays: Map<String, BikeSpecialDay> = emptyMap(),
    /** Por stop_id do GTFS. */
    val stations: Map<String, StationInfo> = emptyMap(),
    /** Passagem por linha (nome em minúsculas), já no texto mostrado. */
    val fares: Map<String, String> = emptyMap(),
    /** Dias de operação especial ("AAAA-MM-DD"), das notícias do Metrofor. */
    val operations: Map<String, SpecialOperation> = emptyMap(),
    /** Os feriados ("MM-DD" todo ano, "AAAA-MM-DD" os móveis) e o tipo de cada um; é também o do gerador da grade. */
    val calendar: Map<String, String> = emptyMap(),
    /** Pico máximo (estação mais cheia), em minutos desde a meia-noite. */
    val peakMax: List<IntRange> = emptyList(),
    /** Minutos a mais numa integração no pico e no pico máximo. */
    val peakTransferMinutes: Int = 0,
    val peakMaxTransferMinutes: Int = 0,
    /** Quantas vezes o tempo a pé, por jeito de se deslocar ([Mobility.key]). */
    val mobilityFactors: Map<String, Double> = emptyMap(),
    /** Cor do mapa oficial por linha (nome em minúsculas), no lugar da do GTFS. */
    val lineColors: Map<String, LineColor> = emptyMap(),
    /** A passagem de cada linha, na ordem do arquivo e com o nome como está nele. */
    val fareLines: List<Pair<String, String>> = emptyList(),
    /** Meia, gratuidade e onde tirar o cartão; sem a seção no arquivo, o app não mostra o guia. */
    val fareGuide: FareGuide? = null,
    /** As bikes que não entram em horário nenhum ("Bike elétrica ou de carga não pode."). */
    val bikeForbidden: String? = null,
    /** Lugares da busca ("Rodoviária", "HGF") e de "Perto desta estação". */
    val landmarks: List<Landmark> = emptyList(),
    /** De onde vem cada informação e quando foi conferida, na ordem do arquivo. */
    val sources: Map<String, InfoSource> = emptyMap(),
    /** Super NINA; sem o bloco no arquivo, o item do menu some. */
    val nina: Nina? = null,
    /** Site do Bicicletar (regras.json "bicicletar"), para a explicação do cartão. */
    val bikeShareSite: String = BIKE_SHARE_SITE,
    /** Avisos de cada linha (nome em minúsculas), como o do vagão feminino da Linha Sul. */
    val lineNotices: Map<String, List<LineNotice>> = emptyMap(),
    /** "Por que esse nome?" (bloco "nomes"), pelo slug da página da estação no site. */
    val nameStories: Map<String, NameStory> = emptyMap(),
    /** Horário para levar compras e volumes grandes (bloco "volumes"), igual em todas as linhas. */
    val volumes: VolumeRule? = null,
    /** As últimas notícias do site do Metrofor, para quem escolheu "Todas as notícias". */
    val news: List<MetroforNews> = emptyList(),
    /**
     * Redes Wi-Fi das estações ("wifi_estacoes"): código → estação. É a tabela toda
     * (as medidas em 02/12/2026 e as confirmadas por 5 aparelhos, que o
     * `tools/wifi_aprendidas.py` acrescenta); ver [StationWifi].
     */
    val wifiStations: Map<String, String> = emptyMap(),
    /** Tempos reais entre as estações ("tempos_medidos"), só para o modo viagem; `null` = pela grade. */
    val measuredTimes: MeasuredTimes? = null,
    /** "cooperativo" › "ligado": `false` desliga o envio de todos e tira a opção, sem versão nova. */
    val cooperative: Boolean = true,
    /** "cooperativo" › "mostrar_atraso": a etiqueta de atraso na tela inicial, para todos ([DelayNotes]). */
    val showDelays: Boolean = false,
    /**
     * De onde baixar a grade ("download_grade" › "enderecos"), na ordem: só https no
     * domínio do governo do Ceará ([validFeedUrl]). Vazio = o endereço do código
     * ([ScheduleStore.FEED_URL]). Mudar aqui vale para todos sem versão nova (21/12/2026).
     */
    val feedUrls: List<String> = emptyList(),
    /**
     * De onde o app baixa a grade, na ordem ("download_grade" › "ordem"): "github" (a cópia
     * que a tarefa faz do Metrofor algumas vezes por dia) e "metrofor" (os [feedUrls]).
     * O primeiro é o primário: tem as tentativas de [retryWaitsMs]; os outros, uma só.
     * Decisão do dono em 22/12/2026: o app busca na cópia e só a tarefa vai ao Metrofor.
     */
    val downloadOrder: List<String> = DEFAULT_DOWNLOAD_ORDER,
    /** Esperas entre as tentativas no servidor primário ("esperas_seg"): 3 tentativas = 2 esperas. */
    val retryWaitsMs: List<Long> = DEFAULT_RETRY_WAITS_MS,
    /**
     * Mostrar de quando e de onde são os horários ("mostrar_situacao"): a data do último
     * download, "cópia das…", "vieram com o app", "operação especial sem a grade do dia".
     * Desligado pelo dono em 22/12/2026, com o Metrofor recusando sem previsão de volta:
     * aviso de grade velha sem perspectiva de grade nova só assusta. As notícias seguem.
     */
    val showScheduleStatus: Boolean = true,
) {
    /**
     * As notícias de [oldest] até [today] ("AAAA-MM-DD"), da mais nova para a mais
     * antiga, no máximo [max]. Sai a que já aparece como aviso de operação especial
     * (mesmo link), para a manchete não vir duas vezes.
     */
    fun recentNews(today: String, oldest: String, max: Int = 3): List<MetroforNews> {
        val shown = operations.filterKeys { it >= today }.values.mapNotNull { it.link }.toSet()
        return news.filter { it.day in oldest..today && (it.link == null || it.link !in shown) }
            .sortedByDescending { it.day }
            .take(max)
    }

    /** Por que a estação tem esse nome, se a pesquisa achou com fonte. */
    fun nameStory(stationName: String): NameStory? = nameStories[NameStory.slug(stationName)]

    fun lineNotices(routeName: String): List<LineNotice> = lineNotices[routeName.trim().lowercase()].orEmpty()

    fun source(id: String?): InfoSource? = id?.let { sources[it] }

    /** A partida cai num horário de pico (metrô costuma ir cheio)? */
    fun isPeak(minutes: Int): Boolean = peak.any { minutes in it }

    /**
     * Endereço e posição da estação [stopId]. O nome tem de bater: se o Metrofor
     * renumerar as estações, a informação fica de fora em vez de ir para a estação errada.
     */
    fun station(stopId: String, name: String): StationInfo? =
        stations[stopId]?.takeIf { plain(StationNames.official(it.name)) == plain(StationNames.official(name)) }

    fun fare(routeName: String): String? = fares[routeName.trim().lowercase()]

    /** A cor da linha no mapa oficial; sem ela, [gtfsColor]. */
    fun lineColor(routeName: String, gtfsColor: String): String =
        lineColors[routeName.trim().lowercase()]?.light ?: gtfsColor

    /** O tom de [color] no tema escuro, quando o mapa oficial ficaria apagado nele. */
    fun darkColor(color: String): String =
        lineColors.values.firstOrNull { it.light.equals(color, ignoreCase = true) }?.dark ?: color

    /** Minutos a mais numa integração alcançada às [minutes]: estação cheia demora mais. */
    fun peakTransferExtra(minutes: Int): Int = when {
        peakMax.any { minutes in it } -> peakMaxTransferMinutes
        isPeak(minutes) -> peakTransferMinutes
        else -> 0
    }

    /** O Metrofor avisou que [routeName] não circula em [day]? */
    fun stopped(day: String, routeName: String): Boolean =
        operations[day]?.stopped?.contains(routeName.trim().lowercase()) == true

    /** O horário aproximado de [routeName] no dia de operação especial, quando a notícia traz. */
    fun operationHours(day: String, routeName: String): Pair<Int, Int>? =
        operations[day]?.hours?.get(routeName.trim().lowercase())

    companion object {
        // Antes de [current]: ele é criado com estes padrões.
        val DEFAULT_DOWNLOAD_ORDER = listOf(SOURCE_GITHUB, SOURCE_METROFOR)
        val DEFAULT_RETRY_WAITS_MS = listOf(3_000L, 5_000L)

        /** Sem arquivo (ou com erro nele), o app segue sem avisos de bike e de passagem. */
        @Volatile var current = Regras(emptyMap(), emptyMap(), emptyList())
            private set

        private const val FILE = "regras.json"

        fun init(context: Context) {
            val downloaded = File(context.filesDir, FILE)
            runCatching { parse(downloaded.readText()) }
                .recoverCatching { context.assets.open(FILE).bufferedReader().use { parse(it.readText()) } }
                .onSuccess { current = it }
                .onFailure { DevLog.log("regras_erro", "erro" to it.toString()) }
        }

        /**
         * Troca as regras pelas [json] baixadas do espelho e guarda a cópia.
         * Arquivo com erro lança exceção e não muda nada.
         */
        fun update(context: Context, json: String) {
            val rules = parse(json)
            val target = File(context.filesDir, FILE)
            val temp = File(context.filesDir, "$FILE.tmp")
            temp.writeText(json)
            check(temp.renameTo(target)) { "não foi possível guardar $FILE" }
            current = rules
        }

        /**
         * Endereço aceito para baixar a grade: https, sem usuário e senha, num domínio do
         * governo do Ceará (ce.gov.br). Um erro no regras.json não manda o app baixar de
         * qualquer lugar.
         */
        fun validFeedUrl(text: String): Boolean = runCatching {
            val uri = java.net.URI(text.trim())
            val host = uri.host?.lowercase() ?: return false
            uri.scheme == "https" && uri.userInfo == null && (host == "ce.gov.br" || host.endsWith(".ce.gov.br"))
        }.getOrDefault(false)

        fun validFeedUrls(list: List<String>): List<String> = list.map { it.trim() }.filter(::validFeedUrl).distinct()

        const val SOURCE_GITHUB = "github"
        const val SOURCE_METROFOR = "metrofor"

        /** Só os nomes conhecidos, sem repetir; nenhum válido = o padrão. */
        fun validDownloadOrder(list: List<String>?): List<String> =
            list.orEmpty().map { it.trim().lowercase() }.filter { it == SOURCE_GITHUB || it == SOURCE_METROFOR }
                .distinct().ifEmpty { DEFAULT_DOWNLOAD_ORDER }

        /** De 0 a 5 esperas, cada uma de 1 a 30 s; fora disso, o padrão (um erro não deixa a pessoa esperando minutos). */
        fun validRetryWaits(seconds: List<Int>?): List<Long> =
            seconds?.takeIf { it.size <= 5 && it.all { s -> s in 1..30 } }?.map { it * 1_000L } ?: DEFAULT_RETRY_WAITS_MS

        fun parse(json: String): Regras {
            val root = JSONObject(json)
            val bike = root.getJSONObject("bike")
            val regulamentos = bike.getJSONObject("regulamentos").let { r ->
                r.keys().asSequence().filterNot { it.startsWith("_") }.associateWith { name ->
                    val o = r.getJSONObject(name)
                    BikeRule(
                        weekday = windows(o.getJSONArray("dias_uteis")),
                        saturday = windows(o.getJSONArray("sabado")),
                        sunday = windows(o.optJSONArray("domingo") ?: JSONArray()),
                        perTrip = o.optInt("limite_por_viagem").takeIf { it > 0 },
                        sourceId = o.optString("fonte_id").takeIf { it.isNotBlank() },
                    )
                }
            }
            fun byName(o: JSONObject): Map<String, BikeRule> =
                o.keys().asSequence().filterNot { it.startsWith("_") }
                    .associate { key -> key.trim().lowercase() to regulamentos.getValue(o.getString(key)) }
            val integracoes = root.getJSONArray("integracoes").let { list ->
                (0 until list.length()).map { i ->
                    val o = list.getJSONObject(i)
                    IntegracaoRegra(
                        a = o.getString("a"),
                        b = o.getString("b"),
                        walkMinutes = o.getInt("caminhada_min"),
                        note = o.optString("obs"),
                        aToB = fare(o, "a_para_b"),
                        bToA = fare(o, "b_para_a"),
                    )
                }
            }
            fun ranges(list: JSONArray?) = list?.let {
                (0 until it.length()).map { i ->
                    val w = it.getJSONArray(i)
                    clock(w.getString(0)) until clock(w.getString(1))
                }
            }.orEmpty()
            val pico = root.optJSONObject("pico")
            val peak = ranges(pico?.optJSONArray("faixas"))
            val mobility = root.optJSONObject("deslocamento")?.let { o ->
                o.keys().asSequence().filterNot { it.startsWith("_") }.associateWith { o.getDouble(it) }
            }.orEmpty()
            val specialDays = root.optJSONObject("datas_especiais")?.let { o ->
                o.keys().asSequence().filterNot { it.startsWith("_") }.associateWith { day ->
                    val d = o.getJSONObject(day)
                    val lines = d.optJSONArray("linhas") ?: JSONArray()
                    BikeSpecialDay(
                        lines = (0 until lines.length()).map { lines.getString(it).trim().lowercase() }.toSet(),
                        windows = windows(d.getJSONArray("bike")),
                    )
                }
            }.orEmpty()
            val stations = root.optJSONObject("estacoes")?.let { o ->
                o.keys().asSequence().filterNot { it.startsWith("_") }.associateWith { id ->
                    val s = o.getJSONObject(id)
                    val position = s.optJSONArray("posicao")
                    StationInfo(
                        name = s.getString("nome"),
                        address = s.getString("endereco"),
                        lat = position?.getDouble(0),
                        lon = position?.getDouble(1),
                        underground = s.optBoolean("subterranea"),
                        notice = s.optString("aviso").trim().takeIf { it.isNotEmpty() },
                        access = s.optJSONObject("acesso")?.let { a ->
                            StationAccess(
                                elevators = a.optInt("elevador"),
                                escalators = a.optInt("escada_rolante"),
                                ramps = a.optInt("rampa"),
                                stairs = a.optInt("escada"),
                                lifts = a.optInt("plataforma_elevatoria"),
                            )
                        },
                    )
                }
            }.orEmpty()
            val fareLines = root.optJSONObject("passagem")?.let { o ->
                o.keys().asSequence().filterNot { it.startsWith("_") }.map { it.trim() to o.getString(it) }.toList()
            }.orEmpty()
            val fares = fareLines.associate { (name, text) -> name.lowercase() to text }
            // Um guia com erro fica de fora sem derrubar o resto das regras.
            val fareGuide = root.optJSONObject("guia_passagem")?.let { o ->
                runCatching { parseFareGuide(o) }
                    .onFailure { DevLog.log("guia_passagem_erro", "erro" to it.toString()) }
                    .getOrNull()
            }
            val operations = root.optJSONObject("operacoes")?.let { o ->
                o.keys().asSequence().filterNot { it.startsWith("_") }.associateWith { day ->
                    val op = o.getJSONObject(day)
                    val stopped = op.optJSONArray("paradas") ?: JSONArray()
                    val byLine = op.optJSONObject("horarios")?.let { h ->
                        h.keys().asSequence().mapNotNull { name ->
                            val pair = h.optJSONArray(name) ?: return@mapNotNull null
                            val start = clockMinutes(pair.optString(0)) ?: return@mapNotNull null
                            val end = clockMinutes(pair.optString(1)) ?: return@mapNotNull null
                            name.trim() to (start to end)
                        }.toList()
                    }.orEmpty()
                    SpecialOperation(
                        title = op.getString("titulo"),
                        link = op.optString("link").takeIf { it.startsWith("https://") },
                        normal = op.optBoolean("normal"),
                        othersAsUsual = op.optBoolean("grade_comum"),
                        stopped = (0 until stopped.length()).map { stopped.getString(it).trim().lowercase() }.toSet(),
                        hours = byLine.associate { (name, h) -> name.lowercase() to h },
                        hoursByLine = byLine,
                        published = op.optString("publicada").takeIf { Regex("\\d{4}-\\d{2}-\\d{2}").matches(it) },
                    )
                }
            }.orEmpty()
            val colors = root.optJSONObject("cores")?.let { o ->
                o.keys().asSequence().filterNot { it.startsWith("_") }.associate { name ->
                    val c = o.getJSONObject(name)
                    val light = c.getString("claro").trim().removePrefix("#").lowercase()
                    name.trim().lowercase() to LineColor(light, c.optString("escuro", light).trim().removePrefix("#").lowercase())
                }
            }.orEmpty()
            return Regras(
                byName(bike.getJSONObject("linhas")), byName(bike.getJSONObject("estacoes")), integracoes, peak, specialDays,
                stations, fares, operations,
                calendar = root.optJSONObject("calendario")?.let { o ->
                    o.keys().asSequence().filterNot { it.startsWith("_") }.associateWith { o.optString(it) }
                }.orEmpty(),
                peakMax = ranges(pico?.optJSONArray("maximo")),
                peakTransferMinutes = pico?.optInt("integracao_min") ?: 0,
                peakMaxTransferMinutes = pico?.optInt("integracao_maximo_min") ?: 0,
                mobilityFactors = mobility,
                lineColors = colors,
                fareLines = fareLines,
                fareGuide = fareGuide,
                bikeForbidden = bike.optString("proibidas").trim().takeIf { it.isNotEmpty() },
                // Bloco com erro tira só o aviso de volumes, não as outras regras.
                volumes = root.optJSONObject("volumes")?.let { o ->
                    runCatching { parseVolumes(o) }
                        .onFailure { DevLog.log("volumes_erro", "erro" to it.toString()) }
                        .getOrNull()
                },
                landmarks = landmarks(root.optJSONObject("lugares")?.optJSONArray("lista")),
                // Fontes com erro tiram só as linhas de fonte, não as regras.
                sources = root.optJSONObject("fontes")?.let { o ->
                    runCatching { parseSources(o) }
                        .onFailure { DevLog.log("fontes_erro", "erro" to it.toString()) }
                        .getOrNull()
                }.orEmpty(),
                bikeShareSite = root.optJSONObject("bicicletar")?.optString("site")
                    ?.takeIf { it.startsWith("https://") } ?: BIKE_SHARE_SITE,
                nina = root.optJSONObject("nina")?.let { o ->
                    val number = o.optString("whatsapp").filter(Char::isDigit)
                    val lines = o.optJSONArray("linhas") ?: JSONArray()
                    Nina(number, (0 until lines.length()).map { lines.getString(it).trim().lowercase() }.toSet())
                        .takeIf { number.length >= 12 }
                },
                lineNotices = root.optJSONObject("avisos_das_linhas")?.let(::lineNotices).orEmpty(),
                wifiStations = root.optJSONObject("wifi_estacoes")?.let { o ->
                    runCatching {
                        o.keys().asSequence().filterNot { it.startsWith("_") }.flatMap { station ->
                            val list = o.getJSONArray(station)
                            (0 until list.length()).map { list.getString(it) to station }
                        }.toMap()
                    }.onFailure { DevLog.log("wifi_estacoes_erro", "erro" to it.toString()) }.getOrNull()
                }.orEmpty(),
                cooperative = root.optJSONObject("cooperativo")?.optBoolean("ligado", true) ?: true,
                showDelays = root.optJSONObject("cooperativo")?.optBoolean("mostrar_atraso", false) ?: false,
                measuredTimes = root.optJSONObject("tempos_medidos")?.let { o ->
                    runCatching { MeasuredTimes.parse(o) }
                        .onFailure { DevLog.log("tempos_medidos_erro", "erro" to it.toString()) }.getOrNull()
                },
                nameStories = root.optJSONObject("nomes")?.let(::nameStories).orEmpty(),
                news = root.optJSONArray("noticias")?.let { a ->
                    runCatching { news(a) }.onFailure { DevLog.log("noticias_erro", "erro" to it.toString()) }.getOrNull()
                }.orEmpty(),
                feedUrls = root.optJSONObject("download_grade")?.optJSONArray("enderecos")?.let { a ->
                    validFeedUrls((0 until a.length()).map { a.optString(it) })
                }.orEmpty(),
                downloadOrder = validDownloadOrder(
                    root.optJSONObject("download_grade")?.optJSONArray("ordem")?.let { a -> (0 until a.length()).map { a.optString(it) } },
                ),
                showScheduleStatus = root.optJSONObject("download_grade")?.optBoolean("mostrar_situacao", true) ?: true,
                retryWaitsMs = validRetryWaits(
                    root.optJSONObject("download_grade")?.optJSONArray("esperas_seg")?.let { a ->
                        (0 until a.length()).map { if (a.get(it) is Number) a.getInt(it) else -1 }
                    },
                ),
            )
        }

        /** Um nome sem texto fica de fora sem derrubar os outros. */
        internal fun nameStories(o: JSONObject): Map<String, NameStory> =
            o.keys().asSequence().filterNot { it.startsWith("_") }.mapNotNull { key ->
                val n = o.optJSONObject(key) ?: return@mapNotNull null
                val text = n.optString("texto").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                key to NameStory(key, text, n.optString("fonte").trim(), n.optString("link").takeIf { it.startsWith("https://") })
            }.toMap()

        /** Um aviso com erro (sem texto) fica de fora sem derrubar os outros. */
        internal fun lineNotices(o: JSONObject): Map<String, List<LineNotice>> =
            o.keys().asSequence().filterNot { it.startsWith("_") }.associate { line ->
                val list = o.optJSONArray(line) ?: JSONArray()
                line.trim().lowercase() to (0 until list.length()).mapNotNull { i ->
                    val n = list.optJSONObject(i) ?: return@mapNotNull null
                    val text = n.optString("texto").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    LineNotice(text, n.optString("fonte").trim().takeIf { it.isNotEmpty() })
                }
            }.filterValues { it.isNotEmpty() }

        /** Um lugar com erro (sem posição, sem estação) fica de fora sem derrubar os outros. */
        private fun landmarks(list: JSONArray?): List<Landmark> = (0 until (list?.length() ?: 0)).mapNotNull { i ->
            runCatching {
                val o = list!!.getJSONObject(i)
                val position = o.getJSONArray("posicao")
                Landmark(
                    name = o.getString("nome"),
                    type = o.optString("tipo"),
                    search = o.optString("busca"),
                    district = o.optString("bairro"),
                    city = o.optString("cidade"),
                    lat = position.getDouble(0),
                    lon = position.getDouble(1),
                    station = StationNames.official(o.getString("estacao")),
                    walkMeters = o.getInt("a_pe_m"),
                )
            }.getOrNull()
        }

        /** "Alto da Brasília" e "Alto Da Brasilia" viram o mesmo texto. */
        private fun plain(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("[^A-Za-z0-9]"), "").lowercase()

        /** "HH:MM" em minutos desde a meia-noite. */
        private fun clock(text: String): Int = text.split(":").let { (h, m) -> h.toInt() * 60 + m.toInt() }

        private fun news(a: JSONArray): List<MetroforNews> = (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            MetroforNews(
                day = o.getString("data"),
                title = o.getString("titulo").trim(),
                link = o.optString("link").takeIf { it.startsWith("https://") },
            )
        }.filter { it.title.isNotEmpty() }

        private fun parseVolumes(o: JSONObject) = VolumeRule(
            rule = BikeRule(
                weekday = windows(o.getJSONArray("dias_uteis")),
                saturday = windows(o.getJSONArray("sabado")),
                sunday = windows(o.optJSONArray("domingo") ?: JSONArray()),
                sourceId = o.optString("fonte_id").takeIf { it.isNotBlank() },
            ),
            sizes = o.optString("medidas").trim().takeIf { it.isNotEmpty() },
        )

        private fun windows(array: JSONArray): List<BikeWindow> = (0 until array.length()).map { i ->
            val w = array.getJSONArray(i)
            BikeWindow(w.getString(0), if (w.isNull(1)) null else w.getString(1))
        }

        private fun fare(o: JSONObject, way: String): TransferRule {
            val fare = when (o.optString("passagem_$way")) {
                "gratis" -> TransferFare.FREE
                "paga" -> TransferFare.PAID
                else -> TransferFare.UNKNOWN
            }
            val reason = o.optString("motivo_$way").takeIf { it.isNotBlank() }
            return TransferRule(fare, reason)
        }
    }
}

/** "10:30" em minutos desde a meia-noite; `null` se não for uma hora. */
private fun clockMinutes(text: String): Int? {
    val (h, m) = text.trim().split(":").takeIf { it.size == 2 }?.map { it.toIntOrNull() ?: return null } ?: return null
    return if (h in 0..23 && m in 0..59) h * 60 + m else null
}
