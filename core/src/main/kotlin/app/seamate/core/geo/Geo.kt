package app.seamate.core.geo

import kotlin.math.*

data class LatLon(val lat: Double, val lon: Double)

object Geo {
    private const val EARTH_NM = 3440.065

    fun distanceNm(a: LatLon, b: LatLon): Double {
        val p1 = Math.toRadians(a.lat); val p2 = Math.toRadians(b.lat)
        val dp = p2 - p1; val dl = Math.toRadians(b.lon - a.lon)
        val h = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
        return 2 * EARTH_NM * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** The point [nm] sea miles from [from] in the direction [bearing]. */
    fun move(from: LatLon, bearing: Double, nm: Double): LatLon {
        val d = nm / EARTH_NM; val t = Math.toRadians(bearing); val p = Math.toRadians(from.lat)
        val p2 = asin((sin(p) * cos(d) + cos(p) * sin(d) * cos(t)).coerceIn(-1.0, 1.0))
        val dl = atan2(sin(t) * sin(d) * cos(p), cos(d) - sin(p) * sin(p2))
        return LatLon(Math.toDegrees(p2), wrapLon(from.lon + Math.toDegrees(dl)))
    }

    /** Initial direction from [a] to [b], 0 to 360 degrees. */
    fun bearing(a: LatLon, b: LatLon): Double {
        val p1 = Math.toRadians(a.lat); val p2 = Math.toRadians(b.lat); val dl = Math.toRadians(b.lon - a.lon)
        return (Math.toDegrees(atan2(sin(dl) * cos(p2), cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl))) + 360) % 360
    }

    /** A direction as compass letters, such as "NE". */
    fun compass(deg: Double) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(deg.mod(360.0) / 45).roundToInt() % 8]

    fun wrapLon(lon: Double): Double = (lon + 180.0).mod(360.0) - 180.0
}
