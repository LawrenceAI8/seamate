package app.seamate.core.ship

import java.util.Locale

/** Ages, distances and measures in words. */
object Ago {
    fun of(ms: Long, nowMs: Long): String {
        val s = (nowMs - ms) / 1_000
        return when { s < 60 -> "just now"; s < 3_600 -> "${s / 60} min ago"; s < 86_400 -> "${s / 3_600} h ago"; s < 172_800 -> "1 day ago"; else -> "${s / 86_400} days ago" }
    }
}

object Measure {
    fun knots(v: Double?) = v?.let { "%.1f kn".format(Locale.ROOT, it) }
    fun degrees(v: Double?) = v?.let { "%03d°".format(Locale.ROOT, Math.round(it).toInt() % 360) }
    fun metres(v: Double?) = v?.let { (if (it == Math.floor(it)) "%.0f m" else "%.1f m").format(Locale.ROOT, it) }
    fun miles(nm: Double) = (if (nm < 10) "%.1f NM" else "%,.0f NM").format(Locale.ENGLISH, nm)
    /** Degrees and minutes, as on a sea chart. */
    fun position(p: app.seamate.core.geo.LatLon): String {
        fun part(v: Double, digits: Int, plus: String, minus: String): String { val m = Math.round(Math.abs(v) * 60_000) / 1_000.0; return "%0${digits}d° %06.3f' %s".format(Locale.ROOT, (m / 60).toInt(), m % 60, if (v < 0) minus else plus) }
        return part(p.lat, 2, "N", "S") + ", " + part(p.lon, 3, "E", "W")
    }
    fun count(n: Int) = "%,d".format(Locale.ENGLISH, n)
}
