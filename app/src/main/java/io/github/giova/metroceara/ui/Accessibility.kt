package io.github.giova.metroceara.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/**
 * Título de tela ou de seção para o leitor de tela (TalkBack): com ele, dá para pular
 * de título em título em vez de ouvir a tela inteira. Não muda nada no visual.
 */
fun Modifier.asHeading(): Modifier = semantics { heading() }
