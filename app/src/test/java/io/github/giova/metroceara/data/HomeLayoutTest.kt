package io.github.giova.metroceara.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {

    @Test
    fun `tela inicial tem trabalho e casa e horário, busca e linhas ficam nas abas`() {
        assertEquals(
            listOf(HomeBlock.NOTICES, HomeBlock.PLACES, HomeBlock.STATIONS, HomeBlock.ROUTINES, HomeBlock.BIKE),
            HomeLayout().homeOrder,
        )
        assertTrue(HomeBlock.SEARCH.inRoutes && HomeBlock.LINES.inRoutes)
        assertFalse(HomeBlock.PLACES.inRoutes)
    }

    @Test
    fun `ordem antiga guardada perde a busca e as linhas na tela inicial`() {
        val old = HomeLayout(order = listOf(HomeBlock.NOTICES, HomeBlock.PLACES, HomeBlock.STATIONS, HomeBlock.SEARCH,
            HomeBlock.ROUTINES, HomeBlock.BIKE, HomeBlock.LINES))
        assertEquals(listOf(HomeBlock.NOTICES, HomeBlock.PLACES, HomeBlock.STATIONS, HomeBlock.ROUTINES, HomeBlock.BIKE), old.homeOrder)
        assertTrue(old.isDefaultOrder)
    }

    @Test
    fun `quem nunca mudou a ordem fica com os avisos em cima`() {
        val old = listOf(HomeBlock.PLACES, HomeBlock.STATIONS, HomeBlock.NOTICES, HomeBlock.SEARCH,
            HomeBlock.ROUTINES, HomeBlock.BIKE, HomeBlock.LINES)
        assertEquals(HomeLayout.DEFAULT_ORDER, HomeLayout.withNoticesOnTop(old))
    }

    @Test
    fun `ordem escolhida pela pessoa não muda`() {
        val mine = listOf(HomeBlock.STATIONS, HomeBlock.PLACES, HomeBlock.NOTICES, HomeBlock.ROUTINES, HomeBlock.BIKE,
            HomeBlock.SEARCH, HomeBlock.LINES)
        assertEquals(mine, HomeLayout.withNoticesOnTop(mine))
    }

    @Test
    fun `busca escondida em versão antiga volta a aparecer`() {
        val layout = HomeLayout(hidden = setOf(HomeBlock.SEARCH, HomeBlock.LINES))
        assertTrue(layout.shows(HomeBlock.SEARCH))
        assertTrue(layout.isDefaultOrder)
    }

    @Test
    fun `subir e descer não passam das pontas`() {
        val l = HomeLayout()
        assertEquals(l, l.moved(HomeBlock.NOTICES, -1))
        assertEquals(l, l.moved(HomeBlock.BIKE, 1))
        assertEquals(l, l.moved(HomeBlock.LINES, -1))
        assertEquals(HomeBlock.PLACES, l.moved(HomeBlock.PLACES, -1).homeOrder.first())
    }

    @Test
    fun `estações não podem ser escondidas`() {
        val l = HomeLayout().withVisible(HomeBlock.STATIONS, false)
        assertTrue(l.shows(HomeBlock.STATIONS))
    }

    @Test
    fun `bicicletar só aparece com levo bike`() {
        assertFalse(HomeLayout().shows(HomeBlock.BIKE))
        assertTrue(HomeLayout(bike = true).shows(HomeBlock.BIKE))
        assertFalse(HomeLayout(bike = true).withVisible(HomeBlock.BIKE, false).shows(HomeBlock.BIKE))
    }

    @Test
    fun `sem resposta a regra da bike e o elevador aparecem, o bicicletar não`() {
        val l = HomeLayout()
        assertTrue(l.bikeRule && l.accessInfo)
        assertFalse(l.shows(HomeBlock.BIKE))
        val no = HomeLayout(bike = false, access = false)
        assertFalse(no.bikeRule || no.accessInfo)
    }

    @Test
    fun `ligar o bicicletar na ordem vale como levo bike`() {
        val l = HomeLayout().withVisible(HomeBlock.BIKE, true)
        assertTrue(l.shows(HomeBlock.BIKE) && l.bikeRule)
    }

    @Test
    fun `voltar ao padrão mantém bike meia e acessibilidade`() {
        val l = HomeLayout(bike = true, halfFare = true, access = true)
            .moved(HomeBlock.BIKE, -3).withVisible(HomeBlock.NOTICES, false)
        assertFalse(l.isDefaultOrder)
        val r = l.resetOrder()
        assertTrue(r.isDefaultOrder)
        assertTrue(r.bike == true && r.halfFare && r.access == true)
    }
}
