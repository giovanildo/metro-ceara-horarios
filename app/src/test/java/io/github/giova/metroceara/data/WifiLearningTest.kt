package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Aprender as redes Wi-Fi das estações (05/12/2026). */
class WifiLearningTest {

    private val min = 60_000L
    private val day = 24 * 60 * min
    private val start = 1_800_000_000_000L

    @Test
    fun `uma visita só não basta`() {
        val s = WifiLearning.State().observe("Carlito Benevides", listOf("aaaa1111"), start)
        assertTrue(s.learned().isEmpty())
    }

    @Test
    fun `buscas da mesma visita contam uma vez`() {
        var s = WifiLearning.State()
        for (i in 0 until 10) s = s.observe("Carlito Benevides", listOf("aaaa1111"), start + i * min)
        assertTrue(s.learned().isEmpty())
    }

    @Test
    fun `duas visitas em horas diferentes ensinam a rede`() {
        val s = WifiLearning.State()
            .observe("Carlito Benevides", listOf("aaaa1111"), start)
            .observe("Carlito Benevides", listOf("aaaa1111"), start + day)
        assertEquals(mapOf("aaaa1111" to "Carlito Benevides"), s.learned())
    }

    @Test
    fun `rede vista em duas estações fica de fora`() {
        val s = WifiLearning.State()
            .observe("Benfica", listOf("cccc3333"), start)
            .observe("Benfica", listOf("cccc3333"), start + day)
            .observe("São Benedito", listOf("cccc3333"), start + 2 * day)
        assertTrue(s.learned().isEmpty())
    }

    @Test
    fun `a enviada não volta no próximo texto e o convite some`() {
        val learned = WifiLearning.State()
            .observe("Carlito Benevides", listOf("aaaa1111"), start)
            .observe("Carlito Benevides", listOf("aaaa1111"), start + day)
        assertTrue(learned.inviteNow(start + day))
        val sent = learned.markSent(learned.toSend().keys)
        assertTrue(sent.toSend().isEmpty())
        assertFalse(sent.inviteNow(start + 30 * day))
    }

    @Test
    fun `convite no máximo uma vez por semana e para depois de dois agora não`() {
        val learned = WifiLearning.State()
            .observe("Couto Fernandes", listOf("bbbb2222"), start)
            .observe("Couto Fernandes", listOf("bbbb2222"), start + day)
        val shown = learned.onInviteShown(start + day).onLater()
        assertFalse(shown.inviteNow(start + 3 * day))
        assertTrue(shown.inviteNow(start + 9 * day))
        val twice = shown.onInviteShown(start + 9 * day).onLater()
        assertFalse(twice.inviteNow(start + 60 * day))
    }

    @Test
    fun `o texto mostra as estações e o bloco que o script lê`() {
        val text = WifiLearning.shareText(
            mapOf("aaaa1111" to "Carlito Benevides", "bbbb2222" to "Couto Fernandes", "dddd4444" to "Couto Fernandes"),
            device = "7f3a91c2", version = "1.137",
        )
        assertTrue(text.contains("• Carlito Benevides: 1 rede"))
        assertTrue(text.contains("• Couto Fernandes: 2 redes"))
        assertTrue(text.contains("--- redes-wifi v1 ---\nversao 1.137\naparelho 7f3a91c2\naaaa1111 | Carlito Benevides\n"))
        assertTrue(text.trimEnd().endsWith("--- fim ---"))
    }

    @Test
    fun `só as redes do Metrofor`() {
        assertTrue(WifiLearning.isMetrofor("METROFOR-WIFI"))
        assertTrue(WifiLearning.isMetrofor("metrofor"))
        assertFalse(WifiLearning.isMetrofor("@Metrolanches_Clientes"))
        assertFalse(WifiLearning.isMetrofor(null))
    }

    @Test
    fun `a tabela soma as redes de fora sem trocar as que já tem`() {
        val base = StationWifi(mapOf("1a3bc748" to "Alto Alegre"))
        val all = base.plus(mapOf("aaaa1111" to "Carlito Benevides", "1a3bc748" to "Outra"))
        assertEquals("Carlito Benevides", all.stationOf(listOf("aaaa1111" to -60)))
        assertEquals("Alto Alegre", all.stationOf(listOf("1a3bc748" to -60)))
    }
}
