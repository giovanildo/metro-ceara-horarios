package io.github.giova.metroceara.data

/**
 * O aviso do Metrofor em uma linha, para quem ele não afeta: "sem VLT em Sobral e no
 * Cariri". O mesmo na lite (avisoCurto, dados.js).
 */
object ShortNotice {

    private val SOBRAL = setOf("vlt sobral - linha norte", "vlt sobral - linha sul")
    private val CARIRI = setOf("vlt cariri")

    /**
     * null = mostra o aviso inteiro: a operação muda o horário de outras linhas (feriado,
     * ENEM, eleição), para uma linha da rede de Fortaleza, para só uma das duas linhas de
     * Sobral, ou para uma linha da pessoa ([mine], vazio quando não se sabe onde ela está).
     */
    fun of(operations: List<SpecialOperation>, mine: Set<String>): String? {
        val stopped = operations.map { it.stopped }.distinct().singleOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        if (operations.any { it.normal || !it.othersAsUsual || it.hours.isNotEmpty() }) return null
        if (mine.any { it.trim().lowercase() in stopped }) return null
        return when (stopped) {
            SOBRAL + CARIRI -> "sem VLT em Sobral e no Cariri"
            SOBRAL -> "sem VLT em Sobral"
            CARIRI -> "sem VLT no Cariri"
            else -> null
        }
    }
}
