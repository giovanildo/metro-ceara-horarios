package io.github.giova.metroceara.data

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import io.github.giova.metroceara.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * Registro de testes de campo, só para o desenvolvedor.
 *
 * Desligado por padrão e escondido (as opções aparecem depois de tocar 7 vezes
 * na versão, na tela Sobre). Ligado, grava um evento por linha (JSON Lines) em
 * `files/devlog/AAAA-MM-DD.jsonl`, com hora, o nome do evento e os dados —
 * posições de GPS exatas incluídas. Fica no aparelho; o botão "Salvar" copia para a pasta Downloads,
 * e, com uma pasta escolhida (de preferência no Google Drive), [DevLogCloud] mantém lá uma cópia
 * de cada dia.
 * Guarda no máximo [MAX_DAYS] dias e [MAX_BYTES] no total; o mais antigo sai.
 */
object DevLog {

    private const val MAX_DAYS = 7

    /** Começo do nome dos arquivos que saem do app (registro salvo, cópia na nuvem, zip das viagens). */
    val filePrefix: String = "metro-ceara"
    /** 20 MB (27/11/2026): com movimento e sinais de rádio, uma viagem de 40 min passa de 1 MB. */
    private const val MAX_BYTES = 20L * 1024 * 1024

    private val writer = Executors.newSingleThreadExecutor()
    private val zone = TimeZone.getTimeZone("America/Fortaleza")

    @Volatile private var dir: File? = null
    @Volatile private var appContext: Context? = null
    /** A versão do app, em toda linha: um log ligado no meio do dia não tem o `app_start`. */
    @Volatile private var version: String? = null

    /** Eventos que levam a cópia na pasta da nuvem na hora, sem esperar o intervalo. */
    private val CLOUD_NOW = setOf("app_start", "log_on", "trip_end", "sync_ok", "sensors")
    @Volatile private var enabled = false

    /** Para evitar calcular dados caros quando o registro está desligado. */
    val isEnabled: Boolean get() = enabled

    private val _unlocked = MutableStateFlow(false)
    /** Se as opções de desenvolvedor já foram liberadas neste aparelho. */
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    private val _enabledFlow = MutableStateFlow(false)
    val enabledFlow: StateFlow<Boolean> = _enabledFlow.asStateFlow()

    @Volatile private var motion = false
    private val _motionFlow = MutableStateFlow(false)
    /** A opção "Gravar movimento nas viagens" (acelerômetro), à parte do registro. */
    val motionFlow: StateFlow<Boolean> = _motionFlow.asStateFlow()

    /** Gravar o movimento nas viagens: só com o registro ligado e a opção marcada. */
    val motionEnabled: Boolean get() = enabled && motion

    @Volatile private var radio = false
    private val _radioFlow = MutableStateFlow(false)
    /** A opção "Gravar torres e redes nas viagens", à parte do registro. */
    val radioFlow: StateFlow<Boolean> = _radioFlow.asStateFlow()

    /** Gravar torres e Wi-Fi nas viagens: registro ligado e a opção marcada. */
    val radioEnabled: Boolean get() = enabled && radio

    /**
     * Teste do Wi-Fi das estações (06/12/2026): 1 visita basta para a rede valer neste
     * celular ([WifiLearning.visitsToLearn]). Não depende do registro.
     */
    @Volatile var wifiQuick = false
        private set
    private val _wifiQuickFlow = MutableStateFlow(false)
    val wifiQuickFlow: StateFlow<Boolean> = _wifiQuickFlow.asStateFlow()

    /**
     * Teste do túnel (10/12/2026): o modo viagem ignora o GPS (satélite e rede) e anda só
     * pelo Wi-Fi das estações e pela tabela, com a localização do celular ligada (sem ela
     * o Android não mostra o Wi-Fi ao app). As posições continuam no registro, marcadas
     * `ignored`, para comparar depois. Não depende do registro.
     */
    @Volatile var ignoreGps = false
        private set
    private val _ignoreGpsFlow = MutableStateFlow(false)
    val ignoreGpsFlow: StateFlow<Boolean> = _ignoreGpsFlow.asStateFlow()

    /**
     * Mostra "pelo GPS" e "pelo Wi-Fi da estação" na tela inicial, no trilho e na
     * notificação da viagem. Desligado, só aparece quando a posição é estimada.
     */
    private val _showSource = MutableStateFlow(false)
    val showSource: StateFlow<Boolean> = _showSource.asStateFlow()

    /** Mostra na tela inicial o atraso medido por outros passageiros ([DelayNotes]), em teste. */
    private val _showDelays = MutableStateFlow(false)
    val showDelays: StateFlow<Boolean> = _showDelays.asStateFlow()

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        version = appVersion(app)
        dir = File(app.filesDir, "devlog")
        DevLogCloud.init(app)
        val prefs = prefs(app)
        enabled = prefs.getBoolean(KEY_ENABLED, false)
        _enabledFlow.value = enabled
        _unlocked.value = prefs.getBoolean(KEY_UNLOCKED, false)
        motion = prefs.getBoolean(KEY_MOTION, false)
        _motionFlow.value = motion
        radio = prefs.getBoolean(KEY_RADIO, false)
        _radioFlow.value = radio
        wifiQuick = prefs.getBoolean(KEY_WIFI_QUICK, false)
        _wifiQuickFlow.value = wifiQuick
        ignoreGps = prefs.getBoolean(KEY_IGNORE_GPS, false)
        _ignoreGpsFlow.value = ignoreGps
        _showSource.value = prefs.getBoolean(KEY_SHOW_SOURCE, false)
        _showDelays.value = prefs.getBoolean(KEY_SHOW_DELAYS, BuildConfig.TESTERS)
        _motionCount.value = prefs.getInt(KEY_MOTION_TRIPS, 0) to prefs.getInt(KEY_MOTION_TUNNEL, 0)
    }

    private val _motionCount = MutableStateFlow(0 to 0)
    /** Viagens com o movimento gravado: (todas, as que passaram pelo túnel). */
    val motionCount: StateFlow<Pair<Int, Int>> = _motionCount.asStateFlow()

    /**
     * Conta uma viagem com o movimento gravado ([tunnel] = entrou ou saiu do
     * túnel nela). Devolve `true` quando a das que passaram pelo túnel chega a
     * [MOTION_GOAL] agora, para avisar uma vez só.
     */
    fun countMotionTrip(context: Context, tunnel: Boolean): Boolean {
        val (all, inTunnel) = _motionCount.value
        val next = (all + 1) to (inTunnel + if (tunnel) 1 else 0)
        prefs(context).edit {
            putInt(KEY_MOTION_TRIPS, next.first)
            putInt(KEY_MOTION_TUNNEL, next.second)
        }
        _motionCount.value = next
        log("motion_count", "trips" to next.first, "tunnel" to next.second, "this_tunnel" to tunnel)
        return tunnel && next.second == MOTION_GOAL
    }

    fun resetMotionCount(context: Context) {
        prefs(context).edit {
            putInt(KEY_MOTION_TRIPS, 0)
            putInt(KEY_MOTION_TUNNEL, 0)
        }
        _motionCount.value = 0 to 0
        log("motion_count_reset")
    }

    /** Liga ou desliga a gravação do movimento; vale a partir da próxima viagem. */
    fun setMotion(context: Context, on: Boolean) {
        motion = on
        prefs(context).edit { putBoolean(KEY_MOTION, on) }
        _motionFlow.value = on
        log("motion_option", "on" to on)
    }

    /** Liga ou desliga a gravação de torres e redes; vale a partir da próxima viagem. */
    fun setRadio(context: Context, on: Boolean) {
        radio = on
        prefs(context).edit { putBoolean(KEY_RADIO, on) }
        _radioFlow.value = on
        log("radio_option", "on" to on)
    }

    /** Liga ou desliga o teste do Wi-Fi com 1 visita ([wifiQuick]). */
    fun setWifiQuick(context: Context, on: Boolean) {
        wifiQuick = on
        prefs(context).edit { putBoolean(KEY_WIFI_QUICK, on) }
        _wifiQuickFlow.value = on
        log("wifi_quick_option", "on" to on)
    }

    /** Liga ou desliga o teste do túnel ([ignoreGps]); vale já, na viagem em andamento. */
    fun setIgnoreGps(context: Context, on: Boolean) {
        ignoreGps = on
        prefs(context).edit { putBoolean(KEY_IGNORE_GPS, on) }
        _ignoreGpsFlow.value = on
        log("ignore_gps_option", "on" to on)
    }

    /** Liga ou desliga a origem da posição na tela ([showSource]). */
    fun setShowSource(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean(KEY_SHOW_SOURCE, on) }
        _showSource.value = on
        log("show_source_option", "on" to on)
    }

    fun setShowDelays(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean(KEY_SHOW_DELAYS, on) }
        _showDelays.value = on
        log("show_delays_option", "on" to on)
    }

    fun unlock(context: Context) {
        prefs(context).edit { putBoolean(KEY_UNLOCKED, true) }
        _unlocked.value = true
    }

    fun setEnabled(context: Context, on: Boolean) {
        if (on && !enabled) {
            enabled = true
            log("log_on", *deviceInfo(context))
            logSensors(context, force = true)
            DeviceStateLog.snapshot(context, "log_on")
        } else if (!on && enabled) {
            log("log_off")
            enabled = false
        }
        prefs(context).edit { putBoolean(KEY_ENABLED, on) }
        _enabledFlow.value = on
    }

    /**
     * Grava um evento, se o registro estiver ligado. Barato quando desligado.
     * Os eventos de viagem vão também para o [TripLog], que vem ligado.
     */
    fun log(event: String, vararg fields: Pair<String, Any?>) {
        val trip = TripLog.target(event, fields)
        val toDevLog = enabled
        if (!toDevLog && trip == null) return
        val target = dir ?: return
        val now = System.currentTimeMillis()
        val line = JSONObject().apply {
            put("t", timestamp(now))
            put("ev", event)
            put("v", version ?: JSONObject.NULL)
            fields.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        }.toString()
        writer.execute {
            trip?.let { TripLog.write(it, line) }
            if (!toDevLog) return@execute
            runCatching {
                target.mkdirs()
                File(target, day(now) + ".jsonl").appendText(line + "\n")
                trim(target)
            }
            appContext?.let { ctx -> runCatching { DevLogCloud.sync(ctx, target, force = event in CLOUD_NOW) } }
        }
    }

    /** Copia já para a pasta da nuvem (botão "Enviar agora"). */
    fun syncCloudNow() {
        val target = dir ?: return
        val ctx = appContext ?: return
        writer.execute { runCatching { DevLogCloud.sync(ctx, target, force = true) } }
    }

    /** Erro que derrubou o app: grava na hora, sem fila, antes de o processo morrer. */
    fun crash(error: Throwable) {
        if (!enabled) return
        val target = dir ?: return
        val now = System.currentTimeMillis()
        val line = JSONObject()
            .put("t", timestamp(now))
            .put("ev", "crash")
            .put("v", version ?: JSONObject.NULL)
            .put("error", error.stackTraceToString())
            .toString()
        runCatching {
            target.mkdirs()
            File(target, day(now) + ".jsonl").appendText(line + "\n")
        }
    }

    /** Tamanho total guardado, em bytes, e quantos dias. */
    fun stats(): Pair<Long, Int> {
        val files = dir?.listFiles { f -> f.name.endsWith(".jsonl") }.orEmpty()
        return files.sumOf { it.length() } to files.size
    }

    /** Junta tudo num arquivo só (em [outDir]) para enviar. `null` se não há nada. */
    fun export(outDir: File): File? {
        val files = dir?.listFiles { f -> f.name.endsWith(".jsonl") }.orEmpty().sortedBy { it.name }
        if (files.isEmpty()) return null
        outDir.mkdirs()
        val out = File(outDir, "$filePrefix-log-${day(System.currentTimeMillis())}.log")
        out.writeText("")
        files.forEach { out.appendText(it.readText()) }
        return out
    }

    fun clear() {
        writer.execute { dir?.listFiles()?.forEach { it.delete() } }
    }

    private fun appVersion(context: Context): String? = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()

    /** Dados do aparelho e do app, para abrir cada sessão do registro. */
    fun deviceInfo(context: Context): Array<Pair<String, Any?>> {
        return arrayOf(
            "app" to appVersion(context),
            "android" to Build.VERSION.RELEASE,
            "sdk" to Build.VERSION.SDK_INT,
            "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
        )
    }

    /**
     * Grava, num evento `sensors`, todos os sensores que o Android oferece aos apps
     * neste aparelho (para saber o que dá para usar nos testes de campo: o S20 FE não
     * tem barômetro, o A36 tem). Um por dia e por versão, ou ao ligar o registro
     * ([force]). Cada item: tipo (sem o "android.sensor."), nome e, se acorda o
     * celular, "wakeup". Só com o registro ligado.
     */
    fun logSensors(context: Context, force: Boolean = false) {
        if (!enabled) return
        val stamp = "${day(System.currentTimeMillis())} ${appVersion(context)}"
        val p = prefs(context)
        if (!force && p.getString(KEY_SENSORS_LOGGED, null) == stamp) return
        val manager = context.getSystemService(android.hardware.SensorManager::class.java) ?: return
        val sensors = manager.getSensorList(android.hardware.Sensor.TYPE_ALL)
        log(
            "sensors",
            "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "count" to sensors.size,
            "list" to sensors.joinToString("; ") { s ->
                val type = s.stringType.removePrefix("android.sensor.")
                type + " | " + s.name + (if (s.isWakeUpSensor) " | wakeup" else "")
            },
        )
        p.edit { putString(KEY_SENSORS_LOGGED, stamp) }
    }

    private fun trim(target: File) {
        val files = target.listFiles { f -> f.name.endsWith(".jsonl") }.orEmpty().sortedBy { it.name }.toMutableList()
        while (files.size > MAX_DAYS || (files.sumOf { it.length() } > MAX_BYTES && files.size > 1)) {
            files.removeAt(0).delete()
        }
    }

    private fun timestamp(millis: Long) = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US)
        .apply { timeZone = zone }.format(Date(millis))

    private fun day(millis: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        .apply { timeZone = zone }.format(Date(millis))

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("metrofor_devlog", Context.MODE_PRIVATE)

    private const val KEY_ENABLED = "enabled"
    private const val KEY_UNLOCKED = "unlocked"
    private const val KEY_MOTION = "motion"
    private const val KEY_RADIO = "radio"
    private const val KEY_WIFI_QUICK = "wifi_quick"
    private const val KEY_IGNORE_GPS = "ignore_gps"
    private const val KEY_SHOW_SOURCE = "show_source"
    private const val KEY_SHOW_DELAYS = "show_delays"
    private const val KEY_SENSORS_LOGGED = "sensors_logged"
    private const val KEY_MOTION_TRIPS = "motion_trips"
    private const val KEY_MOTION_TUNNEL = "motion_tunnel"
    /** Viagens pelo túnel com o movimento gravado para começar a estudar as paradas. */
    const val MOTION_GOAL = 10
}
