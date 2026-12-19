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
    fun `bicicletar e bike própria se escondem cada um por si`() {
        val semBike = HomeLayout(bike = false)
        assertTrue(semBike.shows(HomeBlock.BIKE) && !semBike.bikeRule)
        val semBicicletar = HomeLayout().withVisible(HomeBlock.BIKE, false)
        assertTrue(semBicicletar.bikeRule && !semBicicletar.shows(HomeBlock.BIKE))
    }

    @Test
    fun `quem tinha desligado levo bike continua sem o bicicletar`() {
        assertTrue(HomeBlock.BIKE in HomeLayout.splitBike(false, emptySet()))
        assertFalse(HomeBlock.BIKE in HomeLayout.splitBike(true, emptySet()))
        assertFalse(HomeBlock.BIKE in HomeLayout.splitBike(null, HomeLayout.DEFAULT_HIDDEN))
    }

    @Test
    fun `padrão mostra bike e bicicletar, sem casa, rotinas e elevador`() {
        val l = HomeLayout()
        assertTrue(l.bikeRule)
        assertFalse(l.access || l.halfFare || l.commute || l.shows(HomeBlock.ROUTINES))
        assertTrue(l.isDefaultOrder)
        assertTrue(l.shows(HomeBlock.BIKE))
        assertFalse(HomeLayout(bike = false).bikeRule)
    }

    @Test
    fun `quem já tem casa ou rotina salva continua vendo`() {
        assertEquals(setOf(HomeBlock.ROUTINES), HomeLayout.defaultHidden(hasPlaces = true, hasRoutines = false))
        assertEquals(setOf(HomeBlock.PLACES), HomeLayout.defaultHidden(hasPlaces = false, hasRoutines = true))
        assertEquals(HomeLayout.DEFAULT_HIDDEN, HomeLayout.defaultHidden(hasPlaces = false, hasRoutines = false))
    }

    @Test
    fun `voltar ao padrão não esconde casa de quem usa`() {
        val l = HomeLayout().withVisible(HomeBlock.PLACES, true).withVisible(HomeBlock.NOTICES, false)
        val r = l.resetOrder()
        assertTrue(r.commute && r.shows(HomeBlock.NOTICES) && r.isDefaultOrder)
    }

    @Test
    fun `voltar ao padrão mantém bike meia e acessibilidade`() {
        val l = HomeLayout(bike = true, halfFare = true, access = true)
            .moved(HomeBlock.BIKE, -3).withVisible(HomeBlock.NOTICES, false)
        assertFalse(l.isDefaultOrder)
        val r = l.resetOrder()
        assertTrue(r.isDefaultOrder)
        assertTrue(r.bike == true && r.halfFare && r.access)
    }
}
