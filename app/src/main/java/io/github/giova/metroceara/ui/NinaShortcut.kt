package io.github.giova.metroceara.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.giova.metroceara.R
import io.github.giova.metroceara.data.Nina

/**
 * Atalho "Nina" ao segurar o dedo no ícone do app: abre o WhatsApp da Super NINA
 * sem passar pelo app (premissa de 06/12: acionar tem de ser ridiculamente simples).
 * Some longe das linhas onde a Super NINA atende, como o item da barra.
 */
object NinaShortcut {
    private const val ID = "nina"

    fun update(context: Context, nina: Nina?) {
        runCatching {
            if (nina == null) {
                ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(ID))
                return
            }
            val shortcut = ShortcutInfoCompat.Builder(context, ID)
                .setShortLabel(context.getString(R.string.menu_nina))
                .setLongLabel(context.getString(R.string.menu_nina_desc))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_nina))
                .setIntent(Intent(Intent.ACTION_VIEW, Uri.parse(nina.link)))
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        }
    }
}
