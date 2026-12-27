package io.github.giova.metroceara.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString

/**
 * Título de tela ou de seção para o leitor de tela (TalkBack): com ele, dá para pular
 * de título em título em vez de ouvir a tela inteira. Não muda nada no visual.
 */
fun Modifier.asHeading(): Modifier = semantics { heading() }

/**
 * O leitor de tela diz [text] no lugar do que está escrito, sem mudar nada no visual.
 * Vai por último no modificador, para não apagar o toque nem o "é um título".
 */
fun Modifier.spokenAs(text: String): Modifier = clearAndSetSemantics { this.text = AnnotatedString(text) }

/** "Parangaba → Caucaia" se ouve "Parangaba para Caucaia", e não "seta para a direita". */
internal fun spokenArrows(text: String): String = text.replace(" → ", " para ")

private val DAY_WORDS = mapOf(
    "seg" to "segunda", "ter" to "terça", "qua" to "quarta", "qui" to "quinta", "sex" to "sexta", "sáb" to "sábado", "dom" to "domingo",
)
private val DAY_SHORT_WORD = Regex("(?<!\\p{L})(${DAY_WORDS.keys.joinToString("|")})(?!\\p{L})")

/** "seg a sex" se ouve "segunda a sexta". */
internal fun spokenDays(text: String): String = DAY_SHORT_WORD.replace(text) { DAY_WORDS.getValue(it.value) }

/** Largura, em dp, do celular comum em que as telas foram desenhadas. */
private const val COMMON_WIDTH_DP = 411f

/**
 * A letra do celular está grande demais para duas colunas de texto lado a lado? Aí o
 * horário desce para baixo do sentido, em vez de quebrar o nome no meio da palavra.
 * Vale a partir de uns 150%; em tela estreita, antes (cabe menos texto na linha).
 */
internal fun isBigText(fontScale: Float, screenWidthDp: Int): Boolean =
    fontScale > 1f && fontScale * COMMON_WIDTH_DP / screenWidthDp >= 1.45f

@Composable
internal fun bigText(): Boolean = isBigText(LocalDensity.current.fontScale, LocalConfiguration.current.screenWidthDp)

/**
 * Até onde cresce a letra da barra de baixo: cada botão tem um quinto da tela, e acima
 * disso "Planeje sua viagem" saía cortado. O ícone continua lá, e o TalkBack lê inteiro.
 */
internal fun tabFontScale(fontScale: Float, screenWidthDp: Int): Float =
    fontScale.coerceAtMost((1.3f * screenWidthDp / COMMON_WIDTH_DP).coerceIn(1f, 1.3f))
