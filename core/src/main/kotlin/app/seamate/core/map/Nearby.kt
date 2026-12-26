package app.seamate.core.map

import app.seamate.core.geo.*
import app.seamate.core.ship.Vessel
import kotlin.math.*

data class NearShip(val vessel: Vessel, val nm: Double, val bearing: Double)

object Nearby {
    /** The area that holds everything within [nm] sea miles. One sea mile is a sixtieth of a degree of latitude. */
    fun box(at: LatLon, nm: Double): Box {
        val h = nm / 60; val s = (at.lat - h).coerceAtLeast(-90.0); val n = (at.lat + h).coerceAtMost(90.0)
        val w = h / cos(Math.toRadians(maxOf(abs(s), abs(n)))).coerceAtLeast(1e-6) // Degrees of longitude shrink towards the poles.
        return if (w >= 180) Box(s, -180.0, n, 180.0) else Box(s, Geo.wrapLon(at.lon - w), n, Geo.wrapLon(at.lon + w))
    }

    /** The nearest first. */
    fun list(at: LatLon, ships: Collection<Vessel>, nm: Double, limit: Int = 100): List<NearShip> =
        ships.mapNotNull { v -> v.pos?.let { NearShip(v, Geo.distanceNm(at, it), Geo.bearing(at, it)) } }.filter { it.nm <= nm }.sortedBy { it.nm }.take(limit)
}
