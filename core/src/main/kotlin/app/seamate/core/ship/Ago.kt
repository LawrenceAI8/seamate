package app.seamate.core.ship

import java.util.Locale

/** Ages, distances and measures in words. */
object Ago {
    fun of(ms: Long, nowMs: Long): String {
        val s = (nowMs - ms) / 1_000
        return when { s < 60 -> "just now"; s < 3_600 -> "${s / 60} min ago"; s < 86_400 -> "${s / 3_600} h ago"; s < 172_800 -> "1 day ago"; else -> "${s / 86_400} days ago" }
    }
}

/** How distances, speeds and sizes are shown. */
enum class Units(val label: String, val what: String) {
    METRIC("Metric", "Kilometres, km/h and metres"), NAUTICAL("Nautical", "Nautical miles, knots and metres"), IMPERIAL("Imperial", "Miles, mph and feet")
}

object Measure {
    fun speed(knots: Double?, u: Units) = knots?.let { when (u) { Units.METRIC -> "%.1f km/h".format(Locale.ROOT, it * 1.852); Units.NAUTICAL -> "%.1f kn".format(Locale.ROOT, it); Units.IMPERIAL -> "%.1f mph".format(Locale.ROOT, it * 1.150779) } }
    fun degrees(v: Double?) = v?.let { "%03d°".format(Locale.ROOT, Math.round(it).toInt() % 360) }
    /** Lengths, widths and draughts, which AIS sends in metres. */
    fun length(metres: Double?, u: Units) = metres?.let { m -> if (u == Units.IMPERIAL) (m * 3.28084).let { "%,.0f ft".format(Locale.ENGLISH, it) } else (if (m == Math.floor(m)) "%.0f m" else "%.1f m").format(Locale.ROOT, m) }
    fun distance(nm: Double, u: Units): String { val (d, unit) = when (u) { Units.METRIC -> nm * 1.852 to "km"; Units.NAUTICAL -> nm to "NM"; Units.IMPERIAL -> nm * 1.150779 to "mi" }; return (if (d < 9.95) "%.1f $unit" else "%,.0f $unit").format(Locale.ENGLISH, d) }
    /** Degrees and minutes, as on a sea chart. */
    fun position(p: app.seamate.core.geo.LatLon): String {
        fun part(v: Double, digits: Int, plus: String, minus: String): String { val m = Math.round(Math.abs(v) * 60_000) / 1_000.0; return "%0${digits}d° %06.3f' %s".format(Locale.ROOT, (m / 60).toInt(), m % 60, if (v < 0) minus else plus) }
        return part(p.lat, 2, "N", "S") + ", " + part(p.lon, 3, "E", "W")
    }
    fun count(n: Int) = "%,d".format(Locale.ENGLISH, n)
}
