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

    /** [n] visitas em dias seguidos, a partir do dia [from]. */
    private fun WifiLearning.State.visits(station: String, hash: String, n: Int, from: Int = 0): WifiLearning.State {
        var s = this
        for (i in 0 until n) s = s.observe(station, listOf(hash), start + (from + i) * day)
        return s
    }

    @Test
    fun `posição de mais de 15 s não confirma a estação`() {
        assertTrue(WifiLearning.isSure(distanceMeters = 20.0, accuracyMeters = 10f, ageMillis = 15_000L))
        // 23/12/2026: 37 s depois de sair de Padre Cícero o metrô já via as redes do túnel de Benfica.
        assertFalse(WifiLearning.isSure(distanceMeters = 20.0, accuracyMeters = 10f, ageMillis = 37_000L))
        assertFalse(WifiLearning.isSure(distanceMeters = 101.0, accuracyMeters = 10f, ageMillis = 0L))
        assertFalse(WifiLearning.isSure(distanceMeters = 20.0, accuracyMeters = 31f, ageMillis = 0L))
    }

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
    fun `quatro visitas ainda não bastam e a quinta ensina a rede`() {
        val four = WifiLearning.State().visits("Carlito Benevides", "aaaa1111", 4)
        assertTrue(four.learned().isEmpty())
        val five = four.visits("Carlito Benevides", "aaaa1111", 1, from = 4)
        assertEquals(mapOf("aaaa1111" to "Carlito Benevides"), five.learned())
    }

    @Test
    fun `rede vista em duas estações fica de fora`() {
        val s = WifiLearning.State()
            .visits("Benfica", "cccc3333", 5)
            .visits("São Benedito", "cccc3333", 3, from = 5)
        assertTrue(s.learned().isEmpty())
    }

    @Test
    fun `a enviada não volta no próximo texto e o convite some`() {
        val learned = WifiLearning.State().observe("Carlito Benevides", listOf("aaaa1111"), start, sure = true)
        assertTrue(learned.inviteNow(start))
        val sent = learned.markSent(learned.toSend().keys)
        assertTrue(sent.toSend().isEmpty())
        assertFalse(sent.inviteNow(start + 30 * day))
    }

    @Test
    fun `convite no máximo uma vez por semana e para depois de dois agora não`() {
        val learned = WifiLearning.State().observe("Couto Fernandes", listOf("bbbb2222"), start + 4 * day, sure = true)
        val shown = learned.onInviteShown(start + 4 * day).onLater()
        assertFalse(shown.inviteNow(start + 7 * day))
        assertTrue(shown.inviteNow(start + 12 * day))
        val twice = shown.onInviteShown(start + 12 * day).onLater()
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

    @Test
    fun `pergunta a estação no máximo a cada 6 horas`() {
        val s = WifiLearning.State()
        assertTrue(s.askNow(listOf("eeee5555"), start))
        val asked = s.onAsked(start)
        assertFalse(asked.askNow(listOf("eeee5555"), start + 5 * 60 * min))
        assertTrue(asked.askNow(listOf("eeee5555"), start + 6 * 60 * min))
    }

    @Test
    fun `não estou numa estação cala aquelas redes e não perguntar mais cala todas`() {
        val s = WifiLearning.State().onNotStation(listOf("eeee5555"))
        assertFalse(s.askNow(listOf("eeee5555"), start))
        assertTrue(s.askNow(listOf("eeee5555", "ffff6666"), start))
        assertFalse(s.onAskNever().askNow(listOf("ffff6666"), start))
    }

    @Test
    fun `a resposta anterior vira o palpite da próxima pergunta`() {
        val s = WifiLearning.State().visits("Pirambu", "eeee5555", 2)
        assertEquals("Pirambu", s.guess(listOf("eeee5555", "ffff6666")))
        assertEquals(null, WifiLearning.State().guess(listOf("eeee5555")))
    }

    @Test
    fun `rede confirmada pelo GPS já pode ser enviada antes das 5 visitas`() {
        val s = WifiLearning.State().observe("Pirambu", listOf("eeee5555"), start, sure = true)
        assertTrue(s.learned().isEmpty())
        assertEquals(mapOf("eeee5555" to "Pirambu"), s.toSend())
        assertTrue(s.inviteNow(start))
    }

    @Test
    fun `resposta da pessoa vale no celular mas nunca vai no envio`() {
        val s = WifiLearning.State().visits("Pirambu", "eeee5555", 5)
        assertEquals(mapOf("eeee5555" to "Pirambu"), s.learned())
        assertTrue(s.toSend().isEmpty())
    }

    @Test
    fun `GPS em duas estações para a mesma rede não vai no envio`() {
        val s = WifiLearning.State()
            .observe("Benfica", listOf("cccc3333"), start, sure = true)
            .observe("São Benedito", listOf("cccc3333"), start + day, sure = true)
        assertTrue(s.toSend().isEmpty())
    }

    @Test
    fun `no teste do Wi-Fi uma visita basta`() {
        val s = WifiLearning.State().observe("Benfica", listOf("dddd4444"), start)
        assertEquals(mapOf("dddd4444" to "Benfica"), s.learned(WifiLearning.QUICK_VISITS_TO_LEARN))
    }

    @Test
    fun `no teste a pergunta volta em 2 min mesmo com não perguntar mais`() {
        val s = WifiLearning.State().onAsked(start).onAskNever()
        val unknown = listOf("eeee5555")
        assertFalse(s.askNow(unknown, start + 3 * min))
        assertTrue(s.askNow(unknown, start + 3 * min, WifiLearning.QUICK_ASK_EVERY_MILLIS, quick = true))
        assertFalse(s.askNow(unknown, start + 1 * min, WifiLearning.QUICK_ASK_EVERY_MILLIS, quick = true))
    }
}
