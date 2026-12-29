package com.armsx2.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckNavTest {
    // Two full rows of four and a last row of two.
    private val shape = DeckShape(columns = 4, games = 10, rail = 6, actions = 3, header = 2)

    private fun shelf(game: Int) = DeckFocus(game = game)
    private fun grid(game: Int) = DeckFocus(library = true, zone = DeckZone.Grid, game = game)

    @Test
    fun movesAlongTheShelf() {
        assertEquals(shelf(1), shelf(0).moved(1, 0, shape))
        assertEquals(shelf(8), shelf(9).moved(-1, 0, shape))
        assertEquals(shelf(9), shelf(9).moved(1, 0, shape))
    }

    @Test
    fun upFromTheShelfIsPlay() {
        val play = shelf(3).copy(action = 2).moved(0, -1, shape)
        assertEquals(DeckZone.Actions, play.zone)
        assertEquals(0, play.action)
        assertEquals(2, play.moved(1, 0, shape).moved(1, 0, shape).moved(1, 0, shape).action)
        assertEquals(DeckZone.Rail, play.moved(-1, 0, shape).zone)
        assertEquals(shelf(3), play.moved(0, 1, shape))
    }

    @Test
    fun downOpensAllGamesOnTheSameGame() {
        assertEquals(grid(6), shelf(6).moved(0, 1, shape))
    }

    @Test
    fun movesInsideTheGrid() {
        assertEquals(grid(1), grid(0).moved(1, 0, shape))
        assertEquals(grid(4), grid(0).moved(0, 1, shape))
        assertEquals(grid(1), grid(5).moved(0, -1, shape))
        assertEquals(grid(3), grid(3).moved(1, 0, shape))
    }

    @Test
    fun shortLastRowIsReachedFromAnyColumn() {
        assertEquals(grid(9), grid(7).moved(0, 1, shape))
        assertEquals(grid(9), grid(9).moved(0, 1, shape))
    }

    @Test
    fun upOutOfTheGridGoesThroughTheHeaderToHome() {
        val header = grid(2).moved(0, -1, shape)
        assertEquals(DeckZone.Header, header.zone)
        assertEquals(1, header.moved(1, 0, shape).moved(1, 0, shape).header)
        assertEquals(grid(2), header.moved(0, 1, shape))
        assertEquals(shelf(2), header.moved(0, -1, shape))
    }

    @Test
    fun railStartsOnTheOpenViewAndLeadsBackToIt() {
        val home = shelf(0).moved(-1, 0, shape)
        assertEquals(DeckZone.Rail, home.zone)
        assertEquals(0, home.rail)
        assertEquals(shelf(0), home.moved(1, 0, shape))
        val all = grid(4).moved(-1, 0, shape)
        assertEquals(1, all.rail)
        assertEquals(DeckZone.Grid, all.moved(1, 0, shape).zone)
        assertEquals(4, all.moved(1, 0, shape).game)
        assertEquals(5, all.copy(rail = 5).moved(0, 1, shape).rail)
    }

    @Test
    fun emptyLibraryNeverTraps() {
        val empty = shape.copy(games = 0, actions = 0)
        assertEquals(DeckZone.Rail, shelf(0).moved(-1, 0, empty).zone)
        assertEquals(shelf(0), shelf(0).moved(1, 0, empty))
        assertEquals(shelf(0), shelf(0).moved(0, 1, empty))
        assertEquals(shelf(0), shelf(0).moved(0, -1, empty))
        assertEquals(DeckZone.Header, grid(0).moved(0, -1, empty).zone)
        // The last game went away while the selector was on its buttons.
        assertEquals(DeckZone.Shelf, DeckFocus(zone = DeckZone.Actions).moved(1, 0, empty).zone)
    }

    @Test
    fun everyPlaceIsOneOfTheOpenViews() {
        for (start in listOf(shelf(0), grid(0))) {
            var seen = setOf(start)
            // Every place that can be reached, by any presses.
            while (true) {
                val next = seen + seen.flatMap { at ->
                    listOf(at.moved(1, 0, shape), at.moved(-1, 0, shape), at.moved(0, 1, shape), at.moved(0, -1, shape))
                }
                if (next.size == seen.size) break
                seen = next
            }
            for (at in seen) {
                assertTrue(at.game in 0 until shape.games)
                assertTrue(at.rail in 0 until shape.rail)
                if (at.zone == DeckZone.Grid || at.zone == DeckZone.Header) assertTrue(at.library)
                if (at.zone == DeckZone.Shelf || at.zone == DeckZone.Actions) assertFalse(at.library)
            }
            assertEquals(shape.games, seen.filter { it.zone == DeckZone.Shelf }.map { it.game }.toSet().size)
            assertEquals(shape.games, seen.filter { it.zone == DeckZone.Grid }.map { it.game }.toSet().size)
        }
    }

    private fun picture(vararg parts: Pair<Int, Int>) = parts.flatMap { (colour, count) -> List(count) { colour } }.toIntArray()

    @Test
    fun tintIsTheStrongestColourNotTheAverage() {
        val sunset = deckTint(picture(0xFFE07A30.toInt() to 60, 0xFF203050.toInt() to 100, 0xFF101010.toInt() to 200))
        assertNotNull(sunset)
        assertTrue("orange, was ${sunset!!.first}", sunset.first in 10f..45f)
        val sea = deckTint(picture(0xFF2A80C0.toInt() to 200, 0xFFFFFFFF.toInt() to 100))
        assertTrue("blue, was ${sea!!.first}", sea.first in 190f..220f)
    }

    @Test
    fun redIsNotSplitAcrossTheEndsOfTheWheel() {
        val red = deckTint(picture(0xFFD02028.toInt() to 50, 0xFFD02820.toInt() to 50, 0xFF30A030.toInt() to 60))
        assertTrue("red, was ${red!!.first}", red.first < 15f || red.first > 345f)
    }

    @Test
    fun greyPicturesHaveNoTint() {
        assertNull(deckTint(picture(0xFF808080.toInt() to 100, 0xFF000000.toInt() to 100, 0xFFFFFFFF.toInt() to 100)))
        assertNull(deckTint(IntArray(0)))
    }
}
