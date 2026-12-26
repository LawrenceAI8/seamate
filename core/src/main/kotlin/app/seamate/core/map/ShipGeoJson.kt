package app.seamate.core.map

import app.seamate.core.ship.*
import java.util.Locale
import kotlin.math.roundToInt

/** Builds the map's ship data as text, away from the main thread. The map library reads text on its own thread, too. */
object ShipGeoJson {
    /** Name of the icon: the category's hull, or the round mark for ships whose direction isn't known. */
    fun icon(v: Vessel) = v.category.name + if (v.direction == null) "-still" else ""

    /** [logo] names the picture that stands above a ship, if there is one. */
    fun of(ships: Collection<Vessel>, logo: (Vessel) -> String? = { null }, stale: (Vessel) -> Boolean = { false }): String = buildString(ships.size * 170 + 64) {
        append("""{"type":"FeatureCollection","features":[""")
        var first = true
        for (v in ships) {
            val p = v.pos ?: continue
            if (first) first = false else append(',')
            append("""{"type":"Feature","geometry":{"type":"Point","coordinates":[""").append(coordinate(p.lon)).append(',').append(coordinate(p.lat))
            append("""]},"properties":{"m":""").append(v.mmsi).append(""","c":""").append(v.category.ordinal).append(""","i":"""").append(icon(v))
            append("""","r":""").append((v.direction ?: 0.0).roundToInt()).append(""","n":""")
            quote(v.name ?: "")
            logo(v)?.let { append(""","l":"""").append(it).append('"') }
            if (stale(v)) append(""","old":1""")
            append("}}")
        }
        append("]}")
    }

    private fun coordinate(d: Double) = String.format(Locale.ROOT, "%.5f", d)

    private fun StringBuilder.quote(s: String) {
        append('"')
        for (c in s) when { c == '"' || c == '\\' -> append('\\').append(c); c < ' ' -> append(' '); else -> append(c) }
        append('"')
    }
}
