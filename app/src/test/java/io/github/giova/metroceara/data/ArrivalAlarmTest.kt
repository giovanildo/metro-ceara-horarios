package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ArrivalAlarmTest {

    /** Uma linha reta para o norte: uma estação a cada ~1,1 km. */
    private fun line(vararg times: Int) = times.mapIndexed { i, t -> TripStop("s$i", "Estação $i", -3.8 + i * 0.01, -38.5, t) }

    private val t0 = 1_700_000_000_000L
    private fun sec(s: Int) = t0 + s * 1000L

    @Test
    fun `conferencia olha o Wi-Fi primeiro so se o caminho tem rede`() {
        val stops = line(600, 602, 604, 606)
        assertEquals(true, ArrivalAlarmMath.wifiFirst(stops, setOf("Estação 2")))
        // Só a partida tem rede: no caminho o Wi-Fi não acha o metrô, o GPS liga logo.
        assertEquals(false, ArrivalAlarmMath.wifiFirst(stops, setOf("Estação 0")))
        // VLT Nordeste: nenhuma estação com rede.
        assertEquals(false, ArrivalAlarmMath.wifiFirst(stops, emptySet()))
        // "Parangaba - NE" casa com a rede de Parangaba.
        val ne = listOf(TripStop("a", "Montese", -3.79, -38.55, 600), TripStop("b", "Parangaba - NE", -3.78, -38.56, 603))
        assertEquals(true, ArrivalAlarmMath.wifiFirst(ne, setOf("Parangaba")))
    }

    @Test
    fun `aviso duas estacoes antes quando elas estao espacadas`() {
        val stops = line(600, 602, 604, 606, 608, 610, 612, 614, 616, 618)
        // 2 estações antes = 614; 4 min antes = 614: as duas regras dão a mesma.
        assertEquals(7, ArrivalAlarmMath.alertIndex(stops, stations = 2, minutes = 4))
    }

    @Test
    fun `no tunel as estacoes coladas fazem a margem em minutos valer`() {
        // As três últimas a 1 min uma da outra: 2 estações antes daria só 2 min.
        val stops = line(600, 603, 606, 609, 612, 615, 618, 619, 620, 621)
        assertEquals(5, ArrivalAlarmMath.alertIndex(stops, stations = 2, minutes = 4))
    }

    @Test
    fun `trecho curto nunca avisa na partida`() {
        assertEquals(1, ArrivalAlarmMath.alertIndex(line(600, 602, 604), stations = 2, minutes = 4))
        assertEquals(1, ArrivalAlarmMath.alertIndex(line(600, 610), stations = 2, minutes = 4))
    }

    @Test
    fun `hora real soma o percurso da tabela a partida medida`() {
        val departed = sec(0)
        assertEquals(departed + 20 * 60_000L, ArrivalAlarmMath.timeAt(departed, 600.0, 620.0))
        assertEquals(departed + 90_000L, ArrivalAlarmMath.timeAt(departed, 600.5, 602.0))
    }

    @Test
    fun `posicao no meio do caminho vira minuto da tabela`() {
        val stops = line(600, 604, 608)
        val half = ArrivalAlarmMath.scheduledAt(stops, -3.795, -38.5)!!
        assertEquals(602.0, half, 0.1)
        // Longe da linha (1 km a leste): não dá para dizer.
        assertNull(ArrivalAlarmMath.scheduledAt(stops, -3.795, -38.49))
    }

    @Test
    fun `partida percebida por GPS e movimento juntos`() {
        val stops = line(600, 604, 608, 612)
        val d = DepartureDetector(stops)
        assertNull(d.gps(-3.8, -38.5, 10f, 0f, sec(0)))            // na plataforma
        assertNull(d.gps(-3.8003, -38.5, 10f, 0f, sec(30)))        // ainda na estação (33 m)
        assertNull(d.motion(true, sec(32)))                        // arrancou
        assertNull(d.motion(true, sec(54)))                        // 22 s balançando: um voto só
        val anchor = d.gps(-3.7975, -38.5, 10f, 12f, sec(56))     // 280 m adiante, rápido
        assertNotNull(anchor)
        assertEquals("gps+motion", anchor!!.method)
        assertEquals(600.0, anchor.scheduled, 0.0)
        assertEquals(sec(30), anchor.at)                           // o primeiro sinal: saiu da estação às 30 s
    }

    @Test
    fun `andar a pe para fora da estacao nao e partida`() {
        val d = DepartureDetector(line(600, 604, 608))
        assertNull(d.gps(-3.8, -38.5, 10f, 0f, sec(0)))
        assertNull(d.motion(true, sec(1)))
        assertNull(d.motion(true, sec(40)))                        // andando: balança
        assertNull(d.gps(-3.7975, -38.5, 10f, 1.4f, sec(200)))     // 280 m, mas a pé
        assertNull(d.gps(-3.7950, -38.5, 10f, 1.4f, sec(400)))
    }

    @Test
    fun `apertou ja dentro do metro longe da estacao`() {
        val d = DepartureDetector(line(600, 604, 608))
        val anchor = d.gps(-3.795, -38.5, 15f, 15f, sec(0))       // 550 m adiante, rápido, em cima da linha
        assertNotNull(anchor)
        assertEquals("gps", anchor!!.method)
        assertEquals(602.0, anchor.scheduled, 0.1)
    }

    @Test
    fun `chegando de carro perto da estacao nao e partida`() {
        val d = DepartureDetector(line(600, 604, 608))
        // 300 m antes da estação, rápido, mas nunca esteve nela.
        assertNull(d.gps(-3.7973, -38.5, 10f, 10f, sec(0)))
        // GPS ruim não conta.
        assertNull(d.gps(-3.79, -38.5, 200f, 15f, sec(5)))
    }

    @Test
    fun `wifi de outra estacao do caminho e medida certa`() {
        val d = DepartureDetector(line(600, 604, 608))
        assertNull(d.wifi("Estação 0", sec(0)))
        val anchor = d.wifi("Estação 1", sec(250))
        assertEquals(DepartureDetector.Anchor(604.0, sec(250), "wifi"), anchor)
    }

    @Test
    fun `wifi da estacao sumindo mais movimento e partida`() {
        val d = DepartureDetector(line(600, 604, 608))
        assertNull(d.wifi("Estação 0", sec(0)))
        assertNull(d.motion(true, sec(10)))
        assertNull(d.motion(true, sec(31)))
        val anchor = d.wifi(null, sec(70))
        assertEquals("motion+wifi", anchor!!.method)
        assertEquals(sec(0), anchor.at)
    }

    @Test
    fun `atraso medido e chegada prevista`() {
        val date = "2026-12-03"
        val stops = line(600, 610, 620, 630)
        val departed = millisAt(date, 600) + 3 * 60_000L
        val alarm = ArrivalAlarm(
            id = "a", date = date, routeId = "1", routeName = "Linha Sul", headsign = "X", stops = stops,
            transfer = false, alertIndex = 2, pressedAt = departed, measureUntil = departed,
            anchorScheduled = 600.0, anchorAt = departed, method = "gps", fireAt = departed,
        )
        assertEquals(3.0, alarm.delayMinutes()!!, 0.01)
        assertEquals(millisAt(date, 633), alarm.expectedArrival())
    }

    @Test
    fun `aviso nunca depois da chegada nem antes de agora`() {
        assertEquals(sec(10), clampFire(fireAt = sec(50), now = sec(0), arrival = sec(10)))
        assertEquals(sec(1), clampFire(fireAt = sec(-30), now = sec(0), arrival = sec(100)))
    }

    @Test
    fun `velocidade zerada do GPS nao esconde a partida`() {
        val d = DepartureDetector(line(600, 604, 608))
        assertNull(d.gps(-3.8, -38.5, 5f, 0f, sec(0)))
        // 600 m em 40 s (15 m/s) com o GPS dizendo 0 m/s: vale a velocidade calculada.
        val anchor = d.gps(-3.7946, -38.5, 5f, 0f, sec(40))
        assertEquals("gps", anchor!!.method)
    }

    @Test
    fun `conferencia marcada minutos antes do aviso`() {
        val fire = sec(20 * 60)
        assertEquals(fire - 8 * 60_000L, ArrivalAlarmMath.checkAt(fire, now = sec(0), beforeMinutes = 8))
    }

    @Test
    fun `sem conferencia desligada ou perto demais`() {
        val fire = sec(10 * 60)
        assertNull(ArrivalAlarmMath.checkAt(fire, now = sec(0), beforeMinutes = 0))
        // 8 min antes do aviso = daqui a 2 min: a medida da partida ainda vale.
        assertNull(ArrivalAlarmMath.checkAt(fire, now = sec(0), beforeMinutes = 8))
    }

    @Test
    fun `conferencia adianta o aviso sempre`() {
        val old = sec(600)
        assertEquals(old - 30_000L, ArrivalAlarmMath.recheckedFire(old, old - 30_000L))
        assertEquals(old - 4 * 60_000L, ArrivalAlarmMath.recheckedFire(old, old - 4 * 60_000L))
    }

    @Test
    fun `conferencia so atrasa o aviso passando de dois minutos`() {
        val old = sec(600)
        assertEquals(old, ArrivalAlarmMath.recheckedFire(old, old + 90_000L))
        assertEquals(old + 3 * 60_000L, ArrivalAlarmMath.recheckedFire(old, old + 3 * 60_000L))
    }

    @Test
    fun `conferencia pelo gps acha o ponto da tabela mesmo parado`() {
        val stops = line(600, 602, 604, 606)
        val check = PositionCheck(stops)
        // Em cima da estação 2: o ponto dela na tabela.
        val anchor = check.gps(-3.8 + 0.02, -38.5, accuracy = 20f, at = sec(0))
        assertNotNull(anchor)
        assertEquals(604.0, anchor!!.scheduled, 0.05)
        // Entre a 2 e a 3: metade do caminho.
        assertEquals(605.0, check.gps(-3.8 + 0.025, -38.5, accuracy = 20f, at = sec(0))!!.scheduled, 0.05)
    }

    @Test
    fun `conferencia ignora gps ruim ou fora da linha`() {
        val check = PositionCheck(line(600, 602, 604, 606))
        assertNull(check.gps(-3.8 + 0.02, -38.5, accuracy = 200f, at = sec(0)))
        assertNull(check.gps(-3.8 + 0.02, -38.45, accuracy = 20f, at = sec(0)))
    }

    @Test
    fun `conferencia pelo wifi de uma estacao do caminho`() {
        val check = PositionCheck(line(600, 602, 604, 606))
        assertEquals(604.0, check.wifi("Estação 2", sec(0))!!.scheduled, 0.0)
        assertNull(check.wifi("Outra", sec(0)))
        assertNull(check.wifi(null, sec(0)))
    }

    @Test
    fun `so confere aviso marcado que nao tocou nem foi adiado`() {
        val alarm = ArrivalAlarm(
            id = "a", date = "2026-12-05", routeId = "r", routeName = "Sul", headsign = "Carlito",
            stops = line(600, 602, 604), transfer = false, alertIndex = 1, pressedAt = sec(0), measureUntil = sec(60),
        )
        assertEquals(false, alarm.canCheck(sec(10)))
        assertEquals(true, alarm.copy(fireAt = sec(300)).canCheck(sec(10)))
        assertEquals(false, alarm.copy(fireAt = sec(300)).canCheck(sec(400)))
        assertEquals(false, alarm.copy(fireAt = sec(300), snoozes = 1).canCheck(sec(10)))
    }
}
