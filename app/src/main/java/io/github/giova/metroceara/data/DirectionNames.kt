package io.github.giova.metroceara.data

/**
 * Nome do sentido como as placas da estação dizem, quando difere da ponta da
 * linha que o GTFS traz. Só a Linha Sul de Fortaleza: "sentido Maracanaú" e
 * "sentido Centro" (placas dos bloqueios da Parangaba), no lugar de Carlito
 * Benevides e Chico da Silva. O mesmo na lite (dados.js) e no site (site.py).
 */
object DirectionNames {
    private val renamed = mapOf(
        "Linha Sul" to mapOf("Carlito Benevides" to "Maracanaú", "Chico da Silva" to "Centro"),
    )

    /** O nome do sentido [headsign] da linha [routeName] para mostrar. */
    fun shown(routeName: String?, headsign: String): String =
        renamed[routeName?.trim()]?.get(headsign.trim()) ?: headsign
}
