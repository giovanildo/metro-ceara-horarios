package io.github.giova.metroceara.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** O servidor respondeu, mas recusou (403 do Metrofor em 21/12): não é falta de internet. */
class HttpRefused(val code: Int, url: String) : java.io.IOException("HTTP $code em $url")

/** Tipo de dia, para escolher a grade guardada mais parecida com hoje. */
enum class DayType { WEEKDAY, SATURDAY, SUNDAY }

/** De onde vêm os horários que o app está mostrando. */
data class ScheduleSource(
    val kind: Kind,
    /** Dia em que a grade foi baixada (`yyyy-MM-dd`), ou `null` para a do APK. */
    val date: String?,
    /** Quando foi baixada, em millis, ou 0 para a do APK. Da cópia: a hora em que a cópia foi feita. */
    val syncedAt: Long,
    /** Veio da cópia do GitHub, porque o Metrofor não liberou (21/12/2026). */
    val mirror: Boolean = false,
    /** Com [mirror]: a última vez que a cópia conseguiu a grade do Metrofor, em millis (0 = não se sabe). */
    val metroforOkAt: Long = 0L,
    /** Com [mirror]: a grade foi montada pelo gerador da tarefa (planos + avisos), não baixada (23/12/2026). */
    val generated: Boolean = false,
) {
    /**
     * A cópia é a grade que a tarefa leu do Metrofor naquela hora (não uma feita à mão
     * com ele recusando): a tela trata como grade do Metrofor (22/12/2026).
     */
    val relayed: Boolean get() = mirror && metroforOkAt > 0 && metroforOkAt >= syncedAt

    enum class Kind {
        /** Baixada hoje: é a grade do dia. */
        TODAY,

        /** Baixada num dia anterior do mesmo tipo (dia útil, sábado ou domingo). */
        SAME_DAY_TYPE,

        /** A que veio dentro do APK (gerada num dia útil). */
        BUNDLED,
    }
}

/**
 * Grades de horário baixadas no próprio celular.
 *
 * O GTFS do Metrofor é gerado a cada requisição e traz a grade **do dia**:
 * dia útil, sábado, ou a operação especial de um domingo de eleição — mesmo
 * com o `calendar.txt` dizendo que vale para todos os dias. Uma tarefa do
 * GitHub (`.github/workflows/dados-web.yml`) busca o feed nos horários de
 * `download_grade.copias` do regras.json e guarda o zip de cada tipo de dia no
 * ramo `dados` (o espelho). Sem a grade real do dia, publica ali a montada pelo
 * gerador (`tools/publicar_gerada.py`, [ScheduleSource.generated]).
 *
 * Desde 22/12/2026 o app baixa a grade do espelho, e o Metrofor é a reserva: na
 * véspera ele passou a recusar o app com 403. A ordem, as tentativas e as esperas
 * vêm do regras.json (ver [sync]) e mudam sem versão nova. O espelho também serve
 * a lite e o regras.json. A grade pode mudar durante o dia (em 04/11, o Metrofor
 * fez seis versões da Linha Sul até as 12h27), por isso o app confere a cada
 * abertura. Sem nenhum servidor, fica a última grade guardada. A grade de um dia
 * comum também é guardada à parte: é a previsão de amanhã quando a guardada for de
 * um dia especial (feriado, eleição).
 */
object ScheduleStore {

    /** O espelho dos dados no GitHub (ramo `dados`): a grade do dia e o regras.json. */
    const val MIRROR_GITHUB = "https://raw.githubusercontent.com/giovanildo/metro-ceara-horarios/dados/"

    /**
     * Só na versão de teste: um espelho local no lugar do GitHub, para simular dias passados
     * (`tools/emulador/maquina_do_tempo.py`, lido de files/debug_mirror.txt em [MetroApp]).
     * Na versão da loja fica sempre `null`.
     */
    @Volatile var debugMirror: String? = null

    /** O espelho em uso: o do GitHub ou, só na versão de teste, o [debugMirror]. */
    val MIRROR: String get() = debugMirror ?: MIRROR_GITHUB

    /** O GTFS do Metrofor: gerado a cada pedido, com a grade do dia. Padrão, se o regras.json não disser outro. */
    const val FEED_URL = "https://info.metrofor.ce.gov.br/gtfs_file"

    /**
     * Como o app se identifica nos pedidos (Metrofor, cópia no GitHub, site): diz que é um
     * app não oficial e onde achar o responsável. O mesmo dos scripts (tools/agente.py),
     * desde 22/12/2026; antes, "metro-ceara-horarios/1.0".
     */
    const val USER_AGENT = "metro-ceara-horarios/1.0 (app nao oficial; +https://metrocearahorarios.com.br)"

    /** Onde baixar a grade: os endereços do regras.json ("download_grade") ou, sem eles, [FEED_URL]. */
    fun feedUrls(): List<String> = Regras.current.feedUrls.ifEmpty { listOf(FEED_URL) }

    /** O endereço da tentativa [attempt] (1, 2, 3…): com mais de um, alterna entre eles. */
    fun feedUrlFor(urls: List<String>, attempt: Int): String = urls[(attempt - 1) % urls.size]

    /**
     * Antes disto (minutos depois da meia-noite) o Metrofor pode ainda servir a
     * grade de ontem, e o feed não diz de que dia é: nesse intervalo, não baixa.
     */
    private const val DIRECT_AFTER_MINUTES = 40
    private val zone: TimeZone = TimeZone.getTimeZone("America/Fortaleza")

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        .apply { timeZone = zone }
        .format(Date())

    /**
     * Antes das 00:40 o app não baixa a grade (o Metrofor pode ainda servir a de
     * ontem): a tela diz isso, em vez de pedir internet.
     */
    fun beforeFeedTime(): Boolean {
        val now = Calendar.getInstance(zone)
        return now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE) < DIRECT_AFTER_MINUTES
    }

    fun todayType(): DayType = typeOf(Calendar.getInstance(zone))

    fun tomorrow(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        .apply { timeZone = zone }
        .format(Calendar.getInstance(zone).apply { add(Calendar.DAY_OF_MONTH, 1) }.time)

    /** O dia [days] dias atrás ("AAAA-MM-DD"): o mais antigo das notícias recentes. */
    fun daysAgo(days: Int): String = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        .apply { timeZone = zone }
        .format(Calendar.getInstance(zone).apply { add(Calendar.DAY_OF_MONTH, -days) }.time)

    fun tomorrowType(): DayType = typeOf(Calendar.getInstance(zone).apply { add(Calendar.DAY_OF_MONTH, 1) })

    /** A data daqui a [days] dias ("AAAA-MM-DD"), no horário de Fortaleza. */
    fun daysAhead(days: Int): String = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        .apply { timeZone = zone }
        .format(Calendar.getInstance(zone).apply { add(Calendar.DAY_OF_MONTH, days) }.time)

    /** O tipo de dia daqui a [days] dias. */
    fun typeAhead(days: Int): DayType = typeOf(Calendar.getInstance(zone).apply { add(Calendar.DAY_OF_MONTH, days) })

    /** Depois de amanhã: a segunda, quando amanhã é domingo. */
    fun dayAfterTomorrow(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        .apply { timeZone = zone }
        .format(Calendar.getInstance(zone).apply { add(Calendar.DAY_OF_MONTH, 2) }.time)

    /**
     * O Metrofor anunciou operação especial nesse dia (feriado, ENEM, eleição) e
     * a notícia não diz que o horário é o de sempre. A grade desse dia só sai
     * depois da meia-noite, e a grade baixada nele não serve de previsão.
     */
    fun isSpecial(date: String?): Boolean = date != null && Regras.current.operations[date]?.normal == false

    /**
     * Aviso que mantém a grade comum nas linhas que rodam ("grade_comum": a escala 5x2, que só
     * para os VLTs do interior): para essas linhas, o horário não é especial (25/12/2026).
     */
    fun commonGrade(date: String?): Boolean = date != null && Regras.current.operations[date]?.othersAsUsual == true

    private fun typeOf(calendar: Calendar): DayType = when (calendar.get(Calendar.DAY_OF_WEEK)) {
        Calendar.SATURDAY -> DayType.SATURDAY
        Calendar.SUNDAY -> DayType.SUNDAY
        else -> DayType.WEEKDAY
    }

    /** A última grade baixada de [type], se houver. */
    fun stored(context: Context, type: DayType): File? =
        file(context, type).takeIf { it.exists() && prefs(context).getString(keyDate(type), null) != null }

    /**
     * A grade para prever um dia de [type]: a última de dia comum, guardada à parte. Sem isso,
     * a grade de Finados virou a previsão da terça seguinte. A data da última baixada não
     * basta para saber se ela é comum: o aviso de um dia que passou sai do regras.json, e a
     * véspera de Natal, que fecha às 18:48, virava a previsão da segunda (27/12/2026).
     */
    fun forecast(context: Context, type: DayType): File? {
        val p = prefs(context)
        normalFile(context, type).takeIf { it.exists() && p.getString(keyNormalDate(type), null) != null }?.let { return it }
        return stored(context, type)?.takeIf { p.getString(keyDate(type), null).let { d -> !isSpecial(d) || commonGrade(d) } }
    }

    /** O arquivo da grade a usar agora e de onde ele veio. `null` = usar a do APK. */
    fun current(context: Context): Pair<File, ScheduleSource>? {
        val type = todayType()
        val file = file(context, type)
        val date = prefs(context).getString(keyDate(type), null)
        if (!file.exists() || date == null) return null
        val kind = if (date == today()) ScheduleSource.Kind.TODAY else ScheduleSource.Kind.SAME_DAY_TYPE
        val p = prefs(context)
        return file to ScheduleSource(
            kind, date, p.getLong(keySyncedAt(type), 0L),
            mirror = p.getBoolean(keyMirror(type), false), metroforOkAt = p.getLong(keyMetroforOk(type), 0L),
            generated = p.getBoolean(keyGenerated(type), false),
        )
    }

    /**
     * O último download da grade chegou ao Metrofor e ele recusou. A tela diz isso em
     * vez de "Conecte-se à internet", que culparia a conexão da pessoa (21/12/2026).
     */
    @Volatile
    var metroforRefused: Boolean = false
        private set

    /**
     * Passo do download, para a tela: 1 a 3 = tentativa no Metrofor; [STEP_MIRROR] = a cópia,
     * depois de o Metrofor falhar; [STEP_MIRROR_FIRST] = a cópia como servidor primário; 0 = parado.
     */
    val syncStep = MutableStateFlow(0)
    const val STEP_MIRROR = 9
    const val STEP_MIRROR_FIRST = 10

    /** Internet de verdade (rede validada). Sem ela, não repete nem vai à cópia: falharia igual. */
    fun hasInternet(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }.getOrDefault(true)

    /**
     * Baixa a grade de hoje dos servidores na ordem do regras.json ([Regras.downloadOrder]).
     * O primeiro (primário) tem as tentativas de [Regras.retryWaitsMs]; os outros, uma só
     * (pedido do dono em 22/12/2026). A cópia do GitHub vale se for de hoje, de qualquer
     * hora.
     *
     * Do GitHub, lê antes o indice.json (~1,5 KB) e só baixa o zip (~30 KB) se a cópia for
     * mais nova que a grade guardada ([mirrorIsBetter]): o app confere a cada abertura, mas
     * só baixa quando saiu grade nova. Do Metrofor, baixa sempre o zip inteiro: o servidor
     * dele não diz se a grade mudou.
     *
     * Bloqueia: chamar fora da main. Qualquer falha — servidores fora do ar, download
     * cortado, zip incompleto, banco sem viagens, antes das 00:40 — lança exceção e mantém
     * a grade anterior intacta.
     */
    suspend fun sync(context: Context, bikeSource: File?) {
        val type = todayType()
        check(!beforeFeedTime()) { "antes de 00:40 o Metrofor pode servir a grade de ontem" }
        val order = Regras.current.downloadOrder
        var failure: Exception? = null
        try {
            for ((index, source) in order.withIndex()) {
                // Sem internet, o próximo servidor falharia igual.
                if (index > 0 && !hasInternet(context)) break
                val waits = if (index == 0) Regras.current.retryWaitsMs else emptyList()
                try {
                    when (source) {
                        Regras.SOURCE_GITHUB -> {
                            val step = if (failure == null) STEP_MIRROR_FIRST else STEP_MIRROR
                            val today = withRetries(context, waits, { syncStep.value = step }) {
                                syncFromMirror(context, type, bikeSource)
                            }
                            if (today) return
                            if (failure == null) failure = IllegalStateException("a cópia do GitHub não tem a grade de hoje")
                        }
                        Regras.SOURCE_METROFOR -> {
                            val (zip, url) = withRetries(context, waits, { syncStep.value = it }) { fetchMetrofor(it) }
                            metroforRefused = false
                            val target = install(context, type, zip, bikeSource, url, System.currentTimeMillis(), mirror = false, metroforOkAt = 0L)
                            if (DevLog.isEnabled) {
                                DevLog.log("sync_ok", "source" to "metrofor", "day_type" to type.name, "date" to today(), "bytes" to zip.size, "lines" to summary(target))
                            }
                            return
                        }
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    if (source == Regras.SOURCE_METROFOR) metroforRefused = e is HttpRefused
                    DevLog.log("sync_source_fail", "source" to source, "reason" to (e.message ?: e.javaClass.simpleName))
                    failure = e
                }
            }
            throw failure ?: IllegalStateException("nenhum servidor da grade configurado")
        } finally {
            syncStep.value = 0
        }
    }

    /**
     * Roda [block] até dar certo: uma tentativa a mais que [waits], esperando cada uma entre
     * elas. Sem internet não repete (falharia igual). [onAttempt] recebe o número da tentativa.
     */
    private suspend fun <T> withRetries(context: Context, waits: List<Long>, onAttempt: (Int) -> Unit, block: (Int) -> T): T {
        var attempt = 1
        while (true) {
            onAttempt(attempt)
            try {
                return block(attempt)
            } catch (e: Exception) {
                if (e is CancellationException || attempt > waits.size || !hasInternet(context)) throw e
                DevLog.log("sync_retry", "attempt" to attempt, "reason" to (e.message ?: e.javaClass.simpleName))
                delay(waits[attempt - 1])
                attempt++
            }
        }
    }

    /** Um pedido ao Metrofor, alternando entre os endereços do regras.json a cada tentativa. */
    private fun fetchMetrofor(attempt: Int): Pair<ByteArray, String> {
        val url = feedUrlFor(feedUrls(), attempt)
        return fetch(url, connectTimeout = 8_000, readTimeout = 15_000) to url
    }

    /** A chave do tipo de dia no indice.json do espelho. */
    fun mirrorKey(type: DayType) = when (type) {
        DayType.WEEKDAY -> "dia-util"
        DayType.SATURDAY -> "sabado"
        DayType.SUNDAY -> "domingo"
    }

    /**
     * Usar a cópia? Só se ela é de hoje e mais nova que a grade de hoje já guardada:
     * uma cópia velha não pode tomar o lugar de uma grade baixada depois dela.
     */
    fun mirrorIsBetter(copyDate: String?, copiedAt: Long, today: String, storedDate: String?, storedAt: Long): Boolean =
        copyDate == today && copiedAt > 0 && !(storedDate == today && storedAt >= copiedAt)

    /** "2026-12-21T11:25:00-03:00" em millis, ou 0. */
    fun parseStamp(text: String?): Long = runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).parse(text!!)!!.time
    }.getOrDefault(0L)

    /**
     * A grade de hoje pela cópia do GitHub. true = a grade de hoje está em dia (instalada
     * agora, ou a guardada já é essa ou mais nova); false = a cópia não é de hoje.
     */
    private fun syncFromMirror(context: Context, type: DayType, bikeSource: File?): Boolean {
        val indice = JSONObject(String(fetch(MIRROR + "indice.json")))
        updateForecasts(context, indice, type, bikeSource)
        val info = indice.optJSONObject("tipos")?.optJSONObject(mirrorKey(type))
        val copiedAt = parseStamp(info?.optString("atualizado"))
        if (info == null || info.optString("data") != today() || copiedAt <= 0) {
            DevLog.log("mirror_skip", "date" to info?.optString("data"), "copied_at" to info?.optString("atualizado"))
            return false
        }
        val p = prefs(context)
        if (!mirrorIsBetter(info.optString("data"), copiedAt, today(), p.getString(keyDate(type), null), p.getLong(keySyncedAt(type), 0L))) {
            DevLog.log("mirror_current", "copied_at" to info.optString("atualizado"))
            return true
        }
        val zip = fetch(MIRROR + info.getString("gtfs"))
        val okAt = parseStamp(indice.optJSONObject("saude")?.optString("grade"))
        val target = install(
            context, type, zip, bikeSource, MIRROR + info.getString("gtfs"), copiedAt, mirror = true, metroforOkAt = okAt,
            generated = info.optBoolean("gerada"),
        )
        if (DevLog.isEnabled) {
            DevLog.log("sync_ok", "source" to "mirror", "day_type" to type.name, "date" to today(), "copied_at" to info.optString("atualizado"), "bytes" to zip.size, "lines" to summary(target))
        }
        return true
    }

    /**
     * No domingo sem operação não há grade do dia para baixar, mas a tela mostra a semana: só
     * confere se as previsões de dia útil e de sábado estão em dia. Bloqueia. true = guardou alguma.
     */
    fun syncForecasts(context: Context, bikeSource: File?): Boolean =
        updateForecasts(context, JSONObject(String(fetch(MIRROR + "indice.json"))), todayType(), bikeSource)

    /** Uma grade do espelho: de que dia, com quantas viagens e se é a comum num dia de aviso (escala 5x2). */
    data class MirrorCopy(val date: String, val trips: Int, val commonGrade: Boolean)

    /**
     * Das duas grades de um tipo de dia no espelho, a melhor previsão é a do último dia comum
     * ([normal]); a [latest], só se for a comum num dia de aviso, mais nova e inteira. A mesma
     * regra da lite (carregarGrade, dados.js).
     */
    fun bestForecast(latest: MirrorCopy?, normal: MirrorCopy?): MirrorCopy? = when {
        normal == null -> latest
        latest != null && latest.commonGrade && latest.date > normal.date && latest.trips >= normal.trips * 0.9 -> latest
        else -> normal
    }

    /**
     * As previsões de dia útil e de sábado pelas do espelho ([bestForecast]): sem isso, quem só
     * abre o app na semana ficava com um sábado antigo. A grade de hoje já guardada fica. Tipo
     * de dia nunca baixado (celular recém-instalado) ganha também a grade dele, para não usar a
     * de dia útil do APK num sábado (o VLT Aeroporto aparecia com horários num sábado, visto na
     * simulação de 24/10/2026). A de [today] o resto de [syncFromMirror] cuida. Falhar aqui não
     * atrapalha. true = guardou alguma.
     */
    private fun updateForecasts(context: Context, indice: JSONObject, today: DayType, bikeSource: File?): Boolean {
        val p = prefs(context)
        var changed = false
        for (type in listOf(DayType.WEEKDAY, DayType.SATURDAY)) {
            fun info(group: String) = indice.optJSONObject(group)?.optJSONObject(mirrorKey(type))
            fun copy(o: JSONObject?) = o?.optString("data")?.takeIf { it.isNotEmpty() }
                ?.let { MirrorCopy(it, o.optInt("viagens"), o.optBoolean("grade_comum")) }
            val latest = copy(info("tipos"))
            val best = bestForecast(latest, copy(info("normais"))) ?: continue
            if (best.date == today() && type == today) continue
            // Espelho sem "normais": a de um dia especial (véspera cortada) não serve para outro dia.
            if (isSpecial(best.date) && !best.commonGrade && !commonGrade(best.date)) continue
            val never = p.getString(keyDate(type), null) == null
            val forecastDate = p.getString(keyNormalDate(type), null)
            if (!never && (forecastDate == best.date || forecastDate == today())) continue
            val from = info(if (best == latest) "tipos" else "normais") ?: continue
            runCatching {
                val url = MIRROR + from.getString("gtfs")
                val zip = fetch(url)
                if (never) {
                    install(context, type, zip, bikeSource, url, parseStamp(from.optString("atualizado")),
                        mirror = true, metroforOkAt = 0L, generated = from.optBoolean("gerada"), date = best.date)
                }
                installZip(zip, normalFile(context, type), bikeSource, url)
                p.edit { putString(keyNormalDate(type), best.date) }
                changed = true
                DevLog.log("mirror_seed", "day_type" to type.name, "date" to best.date)
            }
        }
        return changed
    }

    /** Instala a grade de hoje (ou a do dia [date], ao guardar uma que faltava) e guarda de onde veio. */
    private fun install(
        context: Context, type: DayType, zip: ByteArray, bikeSource: File?, sourceUrl: String,
        syncedAt: Long, mirror: Boolean, metroforOkAt: Long, generated: Boolean = false, date: String = today(),
    ): File {
        val target = file(context, type)
        installZip(zip, target, bikeSource, sourceUrl)
        prefs(context).edit {
            putString(keyDate(type), date)
            putLong(keySyncedAt(type), syncedAt)
            putBoolean(keyMirror(type), mirror)
            putLong(keyMetroforOk(type), metroforOkAt)
            putBoolean(keyGenerated(type), generated)
        }
        // Dia comum: guarda também à parte, para a previsão depois de um dia
        // especial. Falhar aqui não desfaz a grade de hoje.
        if (!isSpecial(date) || commonGrade(date)) {
            runCatching {
                // Copia e renomeia: quem estiver lendo a previsão não vê um arquivo pela metade.
                val normal = normalFile(context, type)
                val temp = File(normal.parentFile, "${normal.name}.tmp")
                target.copyTo(temp, overwrite = true)
                check(temp.renameTo(normal)) { "não foi possível guardar ${normal.name}" }
                prefs(context).edit { putString(keyNormalDate(type), date) }
            }.onFailure { DevLog.log("previsao_sync_fail", "reason" to (it.message ?: it.javaClass.simpleName)) }
        }
        return target
    }

    /** Monta o banco em [target] a partir do zip; só troca o atual se o novo tiver viagens. */
    private fun installZip(zip: ByteArray, target: File, bikeSource: File?, sourceUrl: String) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        try {
            GtfsImporter.import(zip, temp, bikeSource, sourceUrl)
            // Só troca se o banco novo é utilizável e tem viagens; senão fica a
            // grade que já existe.
            check(MetroforDatabase.hasSchedule(temp)) { "grade baixada sem viagens ou corrompida" }
            // Renomear no fim: um banco pela metade nunca fica no lugar do bom.
            check(temp.renameTo(target)) { "não foi possível instalar ${target.name}" }
        } finally {
            temp.delete()
            File(temp.path + "-journal").delete()
        }
    }

    /** Por linha: viagens, primeira e última partida — para comparar grades no registro. */
    private fun summary(file: File): String = runCatching {
        android.database.sqlite.SQLiteDatabase.openDatabase(
            file.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY,
        ).use { db ->
            db.rawQuery(
                """
                SELECT r.name, COUNT(DISTINCT d.trip_id), MIN(d.minutes), MAX(d.minutes)
                FROM departure d JOIN route r ON r.route_id = d.route_id
                GROUP BY r.route_id ORDER BY r.sort_order
                """.trimIndent(),
                null,
            ).use { c ->
                buildList {
                    while (c.moveToNext()) add("${c.getString(0)}: ${c.getInt(1)} viagens ${formatTime(c.getInt(2))}-${formatTime(c.getInt(3))}")
                }.joinToString(" | ")
            }
        }
    }.getOrDefault("?")

    private fun fetch(url: String, connectTimeout: Int = 20_000, readTimeout: Int = 30_000): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = connectTimeout
        connection.readTimeout = readTimeout
        connection.useCaches = false
        connection.setRequestProperty("User-Agent", USER_AGENT)
        return try {
            val code = connection.responseCode
            if (code != 200) throw HttpRefused(code, url)
            val bytes = connection.inputStream.use { it.readBytes() }
            // Conexão que cai no meio pode entregar menos bytes sem dar erro.
            val expected = connection.contentLengthLong
            check(expected <= 0 || bytes.size.toLong() == expected) {
                "download incompleto: ${bytes.size} de $expected bytes"
            }
            bytes
        } finally {
            connection.disconnect()
        }
    }

    /** Apaga a grade guardada de [type] (arquivo e datas), por exemplo se ela estiver corrompida. */
    fun forget(context: Context, type: DayType) {
        file(context, type).delete()
        prefs(context).edit {
            remove(keyDate(type))
            remove(keySyncedAt(type))
        }
    }

    private fun file(context: Context, type: DayType) =
        File(context.applicationContext.noBackupFilesDir, "schedules/${type.name.lowercase()}.db")

    private fun normalFile(context: Context, type: DayType) =
        File(context.applicationContext.noBackupFilesDir, "schedules/normal_${type.name.lowercase()}.db")

    /**
     * Baixa do espelho as regras do Metrofor (bike, integrações, passagem, pico)
     * e passa a usá-las. Bloqueia; falha (rede ou arquivo com erro) lança e
     * mantém as anteriores.
     *
     * Só baixa se mudou: manda a etiqueta (ETag) da cópia guardada e, se o
     * GitHub responder 304, fica com ela. O arquivo tem ~120 KB e o app o pedia
     * a cada abertura; assim quase sempre a resposta é só "não mudou".
     */
    fun syncRules(context: Context) {
        val url = MIRROR + "regras.json"
        val saved = File(context.applicationContext.filesDir, "regras.json")
        // Sem a cópia guardada, a etiqueta não vale: baixa inteiro.
        val etag = prefs(context).getString(KEY_RULES_ETAG, null)?.takeIf { saved.exists() }
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        connection.useCaches = false
        connection.setRequestProperty("User-Agent", USER_AGENT)
        if (etag != null) connection.setRequestProperty("If-None-Match", etag)
        try {
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                DevLog.log("regras_sync", "status" to 304)
                return
            }
            check(code == 200) { "HTTP $code em $url" }
            val bytes = connection.inputStream.use { it.readBytes() }
            val expected = connection.contentLengthLong
            check(expected <= 0 || bytes.size.toLong() == expected) {
                "download incompleto: ${bytes.size} de $expected bytes"
            }
            Regras.update(context, String(bytes))
            // Só depois de guardar: arquivo com erro não deixa etiqueta para trás.
            prefs(context).edit { putString(KEY_RULES_ETAG, connection.getHeaderField("ETag")) }
            DevLog.log("regras_sync", "status" to 200, "bytes" to bytes.size)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * A notícia do Metrofor que explica a operação especial dos dias [days]
     * ("AAAA-MM-DD", em ordem): um aviso só para todos os dias com a mesma notícia.
     */
    data class Notice(val title: String, val link: String?, val days: List<String>) {
        val isToday: Boolean get() = days.first() == today()
    }

    /**
     * As notícias de operação especial (feriado, ENEM, eleição) de hoje em diante, do
     * regras.json baixado: avisadas assim que aparecem, não só na véspera (quem vai
     * fazer o ENEM no domingo quer saber na quinta). Dias com a mesma notícia viram um
     * aviso só, hoje incluído ([Notice.isToday]). [onlySpecial] tira os dias de "funcionamento normal". Sem operação
     * anunciada, nada: notícia sem critério não entra.
     */
    fun notices(onlySpecial: Boolean = false): List<Notice> {
        val today = today()
        return Regras.current.operations.filter { (day, op) -> day >= today && !(onlySpecial && op.normal) }
            .toSortedMap().entries
            .groupBy { (_, op) -> op.title to op.link }
            .map { (key, days) -> Notice(key.first, key.second, days.map { it.key }) }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("metrofor_schedules", Context.MODE_PRIVATE)

    private const val KEY_RULES_ETAG = "regras_etag"

    private fun keyDate(type: DayType) = "date_${type.name.lowercase()}"
    private fun keySyncedAt(type: DayType) = "synced_at_${type.name.lowercase()}"
    private fun keyNormalDate(type: DayType) = "normal_date_${type.name.lowercase()}"
    private fun keyMirror(type: DayType) = "mirror_${type.name.lowercase()}"
    private fun keyGenerated(type: DayType) = "generated_${type.name.lowercase()}"
    private fun keyMetroforOk(type: DayType) = "metrofor_ok_${type.name.lowercase()}"
}
