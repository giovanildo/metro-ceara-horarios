package io.github.giova.metroceara.data

/** Uma linha do sistema Metrofor. */
data class Route(
    val id: String,
    val name: String,
    val description: String,
    val colorHex: String,
)

/** Um sentido de uma linha, identificado pelo destino final. */
data class Direction(
    val id: Int,
    val headsign: String,
    /** `false`: o Metrofor publicou só a ida da linha hoje, e esta é a volta, sem horários. */
    val published: Boolean = true,
)

/** Uma estação na ordem em que a linha a percorre. */
data class Stop(
    val id: String,
    val name: String,
    val seq: Int,
)

/**
 * Uma partida programada.
 *
 * [minutes] são minutos desde a meia-noite do dia da partida, e [tomorrow] marca
 * as partidas que já pertencem ao dia seguinte (usado quando o serviço do dia
 * corrente acabou).
 */
data class Departure(
    val minutes: Int,
    val tomorrow: Boolean,
)

/**
 * Para quando não há mais partidas hoje: o último horário de hoje (`null` se
 * hoje não teve nenhum) e o primeiro do próximo dia com metrô — amanhã, ou a
 * segunda-feira quando amanhã é domingo ([nextIsMonday]); `null` se a grade
 * desse dia não é conhecida. [nextSpecial]: esse dia tem operação especial
 * anunciada, e a grade dele só sai depois da meia-noite. [sundaySpecial]: amanhã
 * é domingo e a linha roda (ENEM, eleição), com o horário aproximado da notícia em
 * [sundayHours] quando ela traz — aí o domingo vem antes da segunda.
 */
data class DayEnd(
    val lastToday: Int?,
    val nextFirst: Int?,
    val nextIsMonday: Boolean,
    val nextSpecial: Boolean = false,
    val sundaySpecial: Boolean = false,
    val sundayHours: Pair<Int, Int>? = null,
    /** O próximo dia com a linha parada pelo aviso: quando ela volta depois dele (25/12/2026). */
    val nextStopped: StopReturn? = null,
)

/**
 * Uma estação junto da linha que a serve.
 *
 * Uma parada pode pertencer a mais de uma linha (Campo dos Velhos, em Sobral),
 * então o par é o que identifica de forma não ambígua o que mostrar.
 */
data class Station(
    val stopId: String,
    val stopName: String,
    val lat: Double,
    val lon: Double,
    val routeId: String,
    val routeName: String,
    val routeColor: String,
)

/**
 * Uma estação do Bicicletar, o sistema de bicicletas compartilhadas de
 * Fortaleza.
 *
 * [slots] é a capacidade de vagas da estação, não quantas bicicletas estão lá
 * agora: não existe fonte pública de disponibilidade em tempo real.
 */
data class BikeStation(
    val number: Int,
    val name: String,
    val district: String,
    val slots: Int,
    val lat: Double,
    val lon: Double,
)

/** Um sentido de outra linha que se alcança a pé a partir de uma estação. */
data class TransferTarget(
    val stopId: String,
    val stopName: String,
    val walkMinutes: Int,
    val routeId: String,
    val routeName: String,
    val routeColor: String,
    val direction: Direction,
    /** Se trocar de linha aqui, neste sentido, exige nova passagem. */
    val fare: TransferRule = TransferRule(TransferFare.UNKNOWN),
)

/**
 * Como chamar o veículo da linha no texto: a Linha Sul é **metrô**; as
 * demais (Oeste, Nordeste, Aeroporto, Sobral e Cariri) são **VLT**. O
 * passageiro não fala "trem". Os dois são masculinos ("o metrô", "o VLT").
 */
fun vehicleName(routeName: String): String =
    if (routeName.trim().equals("Linha Sul", ignoreCase = true)) "metrô" else "VLT"

/**
 * A estação de referência do sentido: a primeira com integração no caminho; sem
 * nenhuma, a próxima depois da atual. [ahead]: as que faltam, em ordem, com o
 * terminal por último. O terminal não vale: já é o nome do sentido.
 */
fun <T> viaStation(ahead: List<T>, hasTransfer: (T) -> Boolean): T? {
    val middle = ahead.dropLast(1)
    return middle.firstOrNull(hasTransfer) ?: middle.firstOrNull()
}

/** "a Linha Nordeste", "o VLT Aeroporto": o nome da linha com o artigo certo ("vá para…"). */
fun lineWithArticle(routeName: String): String =
    (if (routeName.trim().startsWith("Linha", ignoreCase = true)) "a " else "o ") + routeName
