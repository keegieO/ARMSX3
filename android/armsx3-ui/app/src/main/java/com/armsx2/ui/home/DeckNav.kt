package com.armsx2.ui.home

/** The parts of the Deck home screen a controller can be on. Home has the buttons and the shelf,
 *  the All games view has the header and the grid, and the rail is beside both. */
internal enum class DeckZone { Rail, Actions, Shelf, Header, Grid }

/** Where the selector is, and which of the two views is open. */
internal data class DeckFocus(
    val library: Boolean = false,
    val zone: DeckZone = DeckZone.Shelf,
    val rail: Int = 0,
    val action: Int = 0,
    val header: Int = 0,
    val game: Int = 0,
) {
    /** The view that is open, with the selector back on its games. */
    fun onGames(): DeckFocus = copy(zone = if (library) DeckZone.Grid else DeckZone.Shelf)

    /** One of the two views, on its games. */
    fun opened(library: Boolean): DeckFocus = copy(library = library).onGames()

    val isOnGames: Boolean get() = zone == DeckZone.Shelf || zone == DeckZone.Grid
}

/** What is on screen to move through. */
internal data class DeckShape(
    val columns: Int = 1,
    val games: Int = 0,
    val rail: Int = 0,
    val actions: Int = 0,
    val header: Int = 0,
)

/**
 * The selector after one press. On Home: the buttons over the shelf, and All games under it. In All
 * games: the header over the grid, and Home over that. The rail is left of everything.
 *
 * No Compose or Android in here, so the unit tests can run it.
 */
internal fun DeckFocus.moved(dx: Int, dy: Int, shape: DeckShape): DeckFocus {
    val columns = shape.columns.coerceAtLeast(1)
    val last = (shape.games - 1).coerceAtLeast(0)
    val at = game.coerceIn(0, last)
    fun step(from: Int, by: Int, count: Int) = (from + by).coerceIn(0, (count - 1).coerceAtLeast(0))
    fun toRail() = copy(zone = DeckZone.Rail, rail = if (library) 1 else 0, game = at)

    return when (zone) {
        DeckZone.Rail -> when {
            dy != 0 -> copy(rail = step(rail, dy, shape.rail))
            dx > 0 -> onGames()
            else -> this
        }

        DeckZone.Actions -> when {
            dy > 0 || shape.actions == 0 -> onGames()
            dx < 0 && action == 0 -> toRail()
            dx != 0 -> copy(action = step(action, dx, shape.actions))
            else -> this
        }

        DeckZone.Shelf -> when {
            dx < 0 -> if (at == 0) toRail() else copy(game = at - 1)
            dx > 0 -> copy(game = step(at, 1, shape.games))
            // Up always lands on Play, whichever button was used last.
            dy < 0 -> if (shape.actions > 0) copy(zone = DeckZone.Actions, action = 0, game = at) else this
            dy > 0 -> if (shape.games > 0) copy(game = at).opened(library = true) else this
            else -> this
        }

        DeckZone.Header -> when {
            dy > 0 -> onGames()
            dy < 0 -> opened(library = false)
            dx < 0 && header == 0 -> toRail()
            dx != 0 -> copy(header = step(header, dx, shape.header))
            else -> this
        }

        DeckZone.Grid -> when {
            dx < 0 -> if (at % columns == 0) toRail() else copy(game = at - 1)
            dx > 0 -> if (at % columns < columns - 1 && at < last) copy(game = at + 1) else copy(game = at)
            dy < 0 -> if (at < columns) copy(zone = DeckZone.Header, game = at) else copy(game = at - columns)
            // A short last row is still reached from any column of the row above it.
            dy > 0 -> if (at / columns < last / columns) copy(game = (at + columns).coerceAtMost(last)) else copy(game = at)
            else -> this
        }
    }
}

/**
 * The colour a picture is best known by, as hue (0 to 360) and saturation (0 to 1), or null for one
 * with next to no colour in it. [pixels] are ARGB, from a small copy of the picture.
 *
 * Every pixel votes for its hue, the vivid and bright ones loudest, and the strongest run of
 * neighbouring hues wins. A plain average would turn a blue sky over orange sand into grey.
 */
internal fun deckTint(pixels: IntArray): Pair<Float, Float>? {
    if (pixels.isEmpty()) return null
    val votes = FloatArray(TintSteps)
    val saturations = FloatArray(TintSteps)
    for (pixel in pixels) {
        val r = (pixel shr 16 and 0xFF) / 255f
        val g = (pixel shr 8 and 0xFF) / 255f
        val b = (pixel and 0xFF) / 255f
        val high = maxOf(r, g, b)
        val range = high - minOf(r, g, b)
        if (high < 0.18f || range / high < 0.18f) continue
        val sector = when (high) {
            r -> (g - b) / range
            g -> (b - r) / range + 2f
            else -> (r - g) / range + 4f
        }
        val step = (((sector + 6f) % 6f) / 6f * TintSteps).toInt().coerceIn(0, TintSteps - 1)
        val saturation = range / high
        val vote = saturation * saturation * high
        votes[step] += vote
        saturations[step] += vote * saturation
    }
    fun around(step: Int, of: FloatArray) =
        of[(step + TintSteps - 1) % TintSteps] + of[step] + of[(step + 1) % TintSteps]

    val best = votes.indices.maxByOrNull { around(it, votes) } ?: return null
    val won = around(best, votes)
    if (won / pixels.size < 0.012f) return null
    return (best + 0.5f) * 360f / TintSteps to around(best, saturations) / won
}

private const val TintSteps = 36
