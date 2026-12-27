package io.github.giova.metroceara.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.giova.metroceara.ui.theme.onRouteColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O texto por cima da cor da linha tem de ser legível nas cores de regras.json, "cores". */
class RouteTextColorTest {
    private val red = Color(0xFFCE0F2E)
    private val orange = Color(0xFFFF8402)
    private val lines = listOf(red, Color(0xFF01823F), Color(0xFF014687), orange, Color(0xFF2FA866), Color(0xFF3D7FD1))

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun everyLineReachesMinimumContrast() = lines.forEach {
        assertTrue("$it: ${contrast(it, onRouteColor(it))}", contrast(it, onRouteColor(it)) >= 4.5f)
    }

    @Test
    fun redKeepsWhiteAndOrangeDoesNot() {
        assertEquals(Color.White, onRouteColor(red))
        assertTrue(onRouteColor(orange) != Color.White)
    }
}
