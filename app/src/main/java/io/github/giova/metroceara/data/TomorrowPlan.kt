package io.github.giova.metroceara.data

/** Como o metrô volta na segunda, para os avisos de domingo. */
sealed interface MondayReturn {
    /** Primeiro metrô da segunda, em minutos do dia. */
    data class At(val minutes: Int) : MondayReturn

    /** O Metrofor avisou que a linha não circula na segunda. */
    data object Stopped : MondayReturn

    /** Operação especial: a grade da segunda só sai depois da meia-noite. */
    data object Special : MondayReturn

    /** Não há grade para saber. */
    data object Unknown : MondayReturn
}

/**
 * Quando volta uma linha parada hoje pelo aviso do Metrofor (Natal, Ano-Novo, sábados sem VLT
 * no interior): o primeiro dia, nos próximos 7, em que ela roda (25/12/2026). Sem isto, a tela
 * mostrava "sai em 5h26" com a grade comum do dia, ao lado do aviso de que a linha não circula.
 */
sealed interface StopReturn {
    /** Volta daqui a [daysAhead] dias, em [date], a partir de [minutes]. */
    data class At(val daysAhead: Int, val date: String, val minutes: Int) : StopReturn

    /** Volta em [date], mas sem grade prevista para dizer a hora (sábado nunca baixado). */
    data class Day(val daysAhead: Int, val date: String) : StopReturn

    /** Volta em [date], com operação especial anunciada: o horário sai na notícia. */
    data class Special(val daysAhead: Int, val date: String) : StopReturn

    /** Sem como saber (sem grade prevista, ou parada a semana toda). */
    data object Unknown : StopReturn
}

/** A linha parada vem antes: é ela que decide se a pessoa tem metrô na segunda. */
fun mondayReturn(stopped: Boolean, special: Boolean, first: Int?): MondayReturn = when {
    stopped -> MondayReturn.Stopped
    special -> MondayReturn.Special
    first != null -> MondayReturn.At(first)
    else -> MondayReturn.Unknown
}

/** O que o roteiro pode mostrar de amanhã. */
enum class TomorrowStatus {
    /** Dia comum: horários previstos pela última grade comum. */
    FORECAST,

    /** Operação especial anunciada: a grade dela só sai depois da meia-noite. */
    SPECIAL,

    /** Domingo sem operação anunciada: metrô e VLT não circulam. */
    SUNDAY,

    /** Não há grade para prever (sábado nunca baixado, por exemplo). */
    UNKNOWN,
}

/**
 * [special]: operação anunciada que muda o horário; [sunday]: amanhã é domingo;
 * [announced]: há qualquer operação anunciada amanhã; [hasForecast]: há grade prevista.
 */
fun tomorrowStatus(special: Boolean, sunday: Boolean, announced: Boolean, hasForecast: Boolean): TomorrowStatus = when {
    special -> TomorrowStatus.SPECIAL
    sunday && !announced -> TomorrowStatus.SUNDAY
    hasForecast -> TomorrowStatus.FORECAST
    else -> TomorrowStatus.UNKNOWN
}

/**
 * O próximo dia, a partir de amanhã, em que uma viagem tem metrô, para planejar quando hoje
 * não dá (Natal) ou para depois: pula domingo sem operação, dia em que o aviso para uma das
 * linhas e dia cuja grade não tem a linha (o VLT Aeroporto, no sábado). [ahead]: quantos dias
 * depois de hoje; [date]: "2026-12-26".
 */
sealed interface ServiceDay {
    /** Dia comum: horários pela grade prevista do tipo dele. */
    class Forecast(val ahead: Int, val date: String, val db: android.database.sqlite.SQLiteDatabase, val timetable: Timetable) : ServiceDay
    /** Operação especial anunciada: a grade dela só sai depois da meia-noite. */
    class Special(val ahead: Int, val date: String, val link: String?) : ServiceDay
    /** Sem grade para prever esse tipo de dia (sábado nunca baixado). */
    class Unknown(val ahead: Int, val date: String) : ServiceDay
    /** Nenhum dia com metrô para esta viagem na próxima semana. */
    data object None : ServiceDay
}
