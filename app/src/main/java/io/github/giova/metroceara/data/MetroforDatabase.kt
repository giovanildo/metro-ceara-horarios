package io.github.giova.metroceara.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.content.edit
import java.io.File

/**
 * Abre o banco de horários: a grade baixada hoje (ou a última do mesmo tipo de
 * dia) quando existe, e a embarcada em `assets/metrofor.db` como reserva.
 *
 * A embarcada é gerada por `tools/build_db.py` a partir do GTFS oficial; aqui
 * ela só é copiada para um diretório gravável e aberta somente para leitura. A
 * cópia é refeita quando o carimbo de geração gravado junto ao asset difere do
 * que já está instalado.
 */
internal object MetroforDatabase {

    private const val ASSET_NAME = "metrofor.db"
    private const val VERSION_ASSET_NAME = "metrofor.db.version"
    private const val PREFS_NAME = "metrofor_db"
    private const val KEY_INSTALLED_VERSION = "installed_data_version"

    private val opened = mutableMapOf<String, SQLiteDatabase>()

    /**
     * O banco a usar agora: a grade baixada para o tipo de dia de hoje, se houver
     * ([ScheduleStore]), senão a que veio no APK.
     */
    fun open(context: Context): Pair<SQLiteDatabase, ScheduleSource> {
        val app = context.applicationContext
        // Grade baixada corrompida: descarta e usa a do APK até baixar de novo.
        val downloaded = ScheduleStore.current(app)?.takeIf { (file, _) ->
            isValid(file).also { ok -> if (!ok) ScheduleStore.forget(app, ScheduleStore.todayType()) }
        }
        val (file, source) = downloaded
            ?: (bundledFile(app) to ScheduleSource(ScheduleSource.Kind.BUNDLED, date = null, syncedAt = 0L))
        return openFile(file) to source
    }

    /**
     * O banco com a grade mais provável de amanhã. `null` quando não há como
     * saber (sábado nunca baixado, operação especial anunciada) e quando amanhã
     * é domingo: metrô e VLT normalmente não circulam, embora o GTFS diga que sim.
     */
    fun openTomorrow(context: Context): SQLiteDatabase? {
        val type = ScheduleStore.tomorrowType()
        val date = ScheduleStore.tomorrow()
        return if (type == DayType.SUNDAY) null else openForecast(context, date, type, commonGrade = ScheduleStore.commonGrade(date))
    }

    /**
     * A grade prevista para [date], de tipo [type]: a última comum baixada, ou a
     * do APK para dia útil (é a grade dela). `null` para sábado nunca baixado e
     * para dia de operação especial anunciada: a grade dele só sai depois da
     * meia-noite, e prever com a de um dia comum daria horário errado.
     */
    fun openForecast(context: Context, date: String, type: DayType, commonGrade: Boolean = false): SQLiteDatabase? {
        // Aviso que mantém a grade comum nas linhas que rodam (escala 5x2): a previsão vale.
        if (ScheduleStore.isSpecial(date) && !commonGrade) return null
        return openCommon(context, type)
    }

    /** A última grade comum de [type] baixada, ou a do APK para dia útil; `null` para sábado nunca baixado. */
    fun openCommon(context: Context, type: DayType): SQLiteDatabase? {
        val app = context.applicationContext
        val file = ScheduleStore.forecast(app, type)?.takeIf(::isValid)
            ?: bundledFile(app).takeIf { type == DayType.WEEKDAY }
            ?: return null
        return openFile(file)
    }

    /** O banco do APK aberto: as estações e integrações de toda linha, mesmo fora da grade do dia. */
    fun openBundled(context: Context): SQLiteDatabase = openFile(bundledFile(context))

    /** O banco do APK já copiado para o disco; serve também de fonte do Bicicletar. */
    fun bundledFile(context: Context): File = synchronized(this) {
        val app = context.applicationContext
        val file = File(app.noBackupFilesDir, ASSET_NAME)
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // Comparar a versao dos DADOS, e nao o versionCode do app, faz o
        // banco se atualizar sempre que tools/build_db.py rodar de novo --
        // inclusive entre builds de debug com o mesmo versionCode.
        val assetVersion = app.assets.open(VERSION_ASSET_NAME).use {
            it.readBytes().decodeToString().trim()
        }
        // Recopia também se a cópia estiver ruim (0 bytes, sem tabelas): já
        // vimos uma assim derrubar o app ao abrir, sem saber como se formou.
        if (!file.exists() || prefs.getString(KEY_INSTALLED_VERSION, null) != assetVersion || !isValid(file)) {
            copyAsset(app, file)
            prefs.edit { putString(KEY_INSTALLED_VERSION, assetVersion) }
        }
        file
    }

    /**
     * Abre (ou reaproveita) um banco somente-leitura. A chave inclui a data de
     * modificação, então uma grade recém-baixada abre um handle novo. O antigo
     * fica aberto de propósito: alguma tela ainda pode estar lendo dele, e um
     * handle esquecido por dia não custa nada.
     */
    private fun openFile(file: File): SQLiteDatabase = synchronized(this) {
        val key = "${file.path}@${file.lastModified()}"
        opened.getOrPut(key) {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        }
    }

    /**
     * Se [file] é um banco de horários utilizável: tem tamanho e as tabelas que
     * o app consulta. Um arquivo vazio abre "com sucesso" no SQLite e só falha
     * na primeira consulta — por isso conferir antes.
     */
    /** Utilizável e com pelo menos uma linha e uma viagem: serve para substituir a grade atual. */
    fun hasSchedule(file: File): Boolean = isValid(file) && runCatching {
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT (SELECT COUNT(*) FROM route) > 0 AND (SELECT COUNT(*) FROM departure) > 0", null)
                .use { it.moveToFirst() && it.getInt(0) == 1 }
        }
    }.getOrDefault(false)

    private fun isValid(file: File): Boolean {
        if (!file.isFile || file.length() == 0L) return false
        return runCatching {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN ('route', 'stop', 'departure')",
                    null,
                ).use { it.moveToFirst() && it.getInt(0) == 3 }
            }
        }.getOrDefault(false)
    }

    private fun copyAsset(context: Context, target: File) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "$ASSET_NAME.tmp")
        context.assets.open(ASSET_NAME).use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
        }
        // Renomear no fim evita deixar um banco truncado se o processo morrer aqui.
        if (target.exists()) target.delete()
        check(temp.renameTo(target)) { "não foi possível instalar $ASSET_NAME" }
    }
}
