package app.seamate.core.geo

/** A part of the world. When [west] is larger than [east], it crosses the date line. */
data class Box(val south: Double, val west: Double, val north: Double, val east: Double) {
    val width get() = if (east >= west) east - west else east - west + 360
    val height get() = north - south
    /** In square degrees, which is how the data services count. */
    val area get() = width * height
    val centre get() = LatLon((south + north) / 2, Geo.wrapLon(west + width / 2))

    operator fun contains(p: LatLon) = p.lat in south..north && (if (west <= east) p.lon in west..east else p.lon >= west || p.lon <= east)
    operator fun contains(b: Box) = b.south >= south && b.north <= north && b.width <= width && (width >= 360 || LatLon(b.south, b.west) in this && LatLon(b.south, b.east) in this)

    /** The same place with every side multiplied by [by]. */
    fun scaled(by: Double): Box {
        val h = height * by / 2; val w = (width * by).coerceAtMost(360.0); val c = centre
        val s = (c.lat - h).coerceAtLeast(-90.0); val n = (c.lat + h).coerceAtMost(90.0)
        return if (w >= 360) Box(s, -180.0, n, 180.0) else Box(s, Geo.wrapLon(c.lon - w / 2), n, Geo.wrapLon(c.lon + w / 2))
    }

    /** Rounded outwards to tenths of a degree. The middle of a precise box around the user would give away where they are. */
    fun coarse(): Box {
        fun down(v: Double) = Math.floor(v * 10 + 1e-6) / 10
        fun up(v: Double) = Math.ceil(v * 10 - 1e-6) / 10 + 0.0 // Turns -0.0 into 0.0.
        return if (width >= 359.8) Box(down(south), -180.0, up(north), 180.0) else Box(down(south), down(west), up(north), up(east))
    }

    /** Services don't understand a box across the date line, so it becomes two. */
    fun split() = if (west <= east) listOf(this) else listOf(copy(east = 180.0), copy(west = -180.0))

    companion object { val WORLD = Box(-90.0, -180.0, 90.0, 180.0) }
}
