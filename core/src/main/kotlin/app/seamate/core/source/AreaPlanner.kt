package app.seamate.core.source

import app.seamate.core.geo.Box
import kotlin.math.sqrt

/** What to ask for when the map shows a certain area. */
sealed interface Plan {
    /** What the live streams follow. */
    val watch: Box?
    /** Too large for live data; the world tiles cover it. */
    data object World : Plan { override val watch = null }
    /** Too large for the main service, but not for the second one, whose ships are added to the world tiles. */
    data class Wide(override val watch: Box) : Plan
    /** [fetch] is somewhat larger, so that small moves need no new request. */
    data class Live(override val watch: Box, val fetch: Box) : Plan
}

object AreaPlanner {
    private const val MARGIN = 1.4

    /** [cap] is the largest area the main service allows, in square degrees, and [wideKm2] that of the second one, or 0 without it. */
    fun plan(seen: Box, cap: Double, wideKm2: Double = 0.0): Plan {
        val visible = seen.coarse()
        if (visible.area >= cap * .98) return if (Pelyr.km2(visible) <= wideKm2) Plan.Wide(visible) else Plan.World
        // Stays just below the limit, because rounding at the service could push it over.
        val room = sqrt(cap * .98 / visible.area.coerceAtLeast(1e-9))
        return Plan.Live(visible, visible.scaled(room.coerceAtMost(MARGIN)))
    }

    /** How long a fetched area stays good. Busy areas are large downloads and the stream covers most changes, so they are repeated less often. */
    fun refreshMs(ships: Int) = if (ships > 2_000) 180_000L else 60_000L
}
