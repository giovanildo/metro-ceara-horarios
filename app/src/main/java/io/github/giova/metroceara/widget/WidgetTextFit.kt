package io.github.giova.metroceara.widget

/** Os tamanhos de letra do widget pequeno, em dp (já com a letra do celular contada). */
internal data class WidgetTextFit(
    val station: Float,
    /** Os sentidos e o aviso do dia, que têm o mesmo tamanho. */
    val direction: Float,
    val time: Float,
    /** O ↻ não cresce: maior, tomava o lugar do nome da estação. */
    val refresh: Float,
    val dot: Float,
)

// Os tamanhos de widget_small.xml e o que cada linha de texto ocupa além da letra.
private const val STATION_SP = 15f
private const val DIRECTION_SP = 14f
private const val TIME_SP = 24f
private const val REFRESH_SP = 28f
private const val DOT_SP = 13f
private const val LINE = 1.4f
private const val PADDING_DP = 28f
private const val GAPS_DP = 12f
private const val NOTE_MARGIN_DP = 18f

/** O nome da estação e o dos sentidos crescem até aqui: maiores, viravam "Par…". */
private const val MAX_NAMES = 1.3f

/**
 * O 2×2 tem a altura fixa: estação, dois sentidos, dois horários e o aviso precisam caber
 * nela. Os nomes crescem até [MAX_NAMES], e o horário, que é o que a pessoa procura, fica com
 * o que sobrar. Nada passa do pedido pela letra do celular ([wanted], de sp para dp), nem
 * fica menor que na letra normal. [note]: há um aviso de até duas linhas embaixo.
 */
internal fun fitWidgetText(heightDp: Int, note: Boolean, wanted: (Float) -> Float): WidgetTextFit {
    fun atMost(sp: Float, scale: Float) = minOf(wanted(sp), sp * scale.coerceAtLeast(1f))
    var free = heightDp - PADDING_DP - GAPS_DP
    if (note) free -= NOTE_MARGIN_DP
    val smallLines = if (note) 4 else 2
    val all = free / (LINE * (STATION_SP + smallLines * DIRECTION_SP + 2 * TIME_SP))
    val names = all.coerceAtMost(MAX_NAMES)
    val station = atMost(STATION_SP, names)
    val direction = atMost(DIRECTION_SP, names)
    val time = atMost(TIME_SP, (free - LINE * (station + smallLines * direction)) / (LINE * 2 * TIME_SP))
    return WidgetTextFit(station, direction, time, atMost(REFRESH_SP, 1f), atMost(DOT_SP, names))
}
