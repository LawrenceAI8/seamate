package app.seamate.core.source

import app.seamate.core.geo.*
import app.seamate.core.ship.*
import kotlinx.serialization.json.*

private fun parse(body: String) = Json.parseToJsonElement(body).jsonObject
private fun JsonObject.obj(key: String) = this[key] as? JsonObject
private fun JsonObject.int(key: String) = num(key)?.toInt()

/** The free database behind Wikipedia. It knows about 97,000 ships, mostly without an MMSI. */
object Wikidata {
    fun query(imo: Int) = "SELECT ?mmsi ?image ?shipLabel WHERE { ?ship wdt:P458 \"$imo\" . OPTIONAL { ?ship wdt:P587 ?mmsi } OPTIONAL { ?ship wdt:P18 ?image } SERVICE wikibase:label { bd:serviceParam wikibase:language \"en,mul\" } } LIMIT 20"

    data class Entry(val name: String?, /** All that the ship ever had, in no order. */ val mmsis: List<Int>, val photo: Photo?)

    fun entry(body: String): Entry? {
        val rows = parse(body).obj("results")?.get("bindings")?.jsonArray?.map { it.jsonObject }.orEmpty()
        fun all(key: String) = rows.mapNotNull { it.obj(key)?.str("value") }.distinct()
        if (rows.isEmpty()) return null
        // Without an English name, the label is the number of the entry.
        return Entry(all("shipLabel").firstOrNull { !it.matches(Regex("Q\\d+")) }, all("mmsi").mapNotNull(String::toIntOrNull).filter(Mmsi::isVessel), all("image").firstNotNullOfOrNull(Commons::photo))
    }
}

/** https://vesselapi.com/docs/vessels */
object VesselApi {
    fun vessel(body: String): Vessel? {
        val v = parse(body).obj("vessel") ?: return null
        return Vessel(v.int("mmsi")?.takeIf(Mmsi::isVessel) ?: return null, name = (v.str("name") ?: v.str("name_ais")).text(), imo = v.int("imo")?.takeIf(Imo::isValid), callsign = v.str("call_sign").text())
    }
}

/** https://dashboard.pelyr.com/en/docs/stream/protocol */
object Pelyr {
    /** A free account may watch 3.5 million km² in total. This leaves some room. */
    const val AREA_KM2 = 3_300_000.0

    /** The largest area asked for at once. The service names no limit for this, but gives 1,000 ships at most, which would be spread too thin over more. */
    const val WIDE_KM2 = 12_000_000.0

    /** [box], cut down around its middle until the free account allows it. */
    fun fit(box: Box): Box = km2(box).let { if (it <= AREA_KM2) box else box.scaled(Math.sqrt(AREA_KM2 / it) * .97) }

    /** The service's own way to count. */
    fun km2(b: Box): Double = 6371.0088 * 6371.0088 * Math.toRadians(b.width) * (Math.sin(Math.toRadians(b.north)) - Math.sin(Math.toRadians(b.south)))

    /** Sent again with the same id, it replaces the area at once. */
    fun subscribe(box: Box): String = buildJsonObject {
        put("type", "subscribe"); put("id", "map"); put("fields", "position")
        putJsonArray("bbox") { addJsonObject { put("west", box.west); put("south", box.south); put("east", box.east); put("north", box.north) } }
    }.toString()

    sealed interface Frame { data class Position(val vessel: Vessel) : Frame; data class Credits(val texts: List<String>) : Frame; data class Refused(val message: String) : Frame }

    /** Null for frames that need no answer. */
    fun frame(text: String): Frame? {
        val f = parse(text)
        return when (f.str("type")) {
            "position" -> f.obj("data")?.let { d -> position(d.int("mmsi"), d, "rx_ts") }?.takeIf { it.pos != null }?.let { Frame.Position(it) }
            "welcome" -> Frame.Credits(f["sources"]?.jsonArray?.mapNotNull { it.jsonObject.str("attribution")?.trim()?.ifEmpty { null } }.orEmpty().distinct())
            "error" -> Frame.Refused(f.str("message") ?: f.str("code") ?: "refused")
            else -> null
        }
    }

    /** The exact matches of a search, the most recently heard first. */
    fun found(body: String): List<Vessel> = parse(body)["results"]?.jsonArray.orEmpty().map { it.jsonObject }.filter { it.obj("match")?.str("kind") == "exact" }.mapNotNull { r ->
        val mmsi = r.int("mmsi")?.takeIf(Mmsi::isVessel) ?: return@mapNotNull null
        val seen = maxOf(millis(r.obj("registry")?.str("last_seen")), millis(r.obj("static")?.str("ts")), millis(r.obj("position")?.str("ts")))
        listOfNotNull(r.obj("registry")?.let { facts(mmsi, it) }, r.obj("static")?.let { facts(mmsi, it) }, r.obj("position")?.let { position(mmsi, it, "ts") }).fold(Vessel(mmsi), Vessel::with) to seen
    }.sortedByDescending { it.second }.map { it.first }

    /** All ships of an area, from https://dashboard.pelyr.com/en/docs/api */
    fun area(body: String): List<Vessel> = parse(body)["vessels"]?.jsonArray.orEmpty().map { it.jsonObject }.mapNotNull { v ->
        val mmsi = v.int("mmsi") ?: return@mapNotNull null
        val at = v.obj("position")?.let { position(mmsi, it, "ts") }?.takeIf { it.pos != null } ?: return@mapNotNull null
        v.obj("static")?.let { facts(mmsi, it).with(at) } ?: at
    }

    private fun position(mmsi: Int?, d: JsonObject, time: String): Vessel? {
        if (mmsi == null || !Mmsi.isVessel(mmsi)) return null
        val lat = d.num("lat"); val lon = d.num("lon")
        val at = if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) LatLon(lat, lon) else null
        return Vessel(mmsi, at, if (at != null) millis(d.str(time)) else 0, d.num("sog")?.takeIf { it in 0.0..102.2 }, d.num("cog")?.takeIf { it >= 0 && it < 360 }, d.int("heading")?.takeIf { it in 0..359 }, d.int("nav_status")?.takeIf { it in 0..14 })
    }

    private fun facts(mmsi: Int, d: JsonObject) = Vessel(mmsi, name = d.str("name").text(), imo = (d.str("imo")?.toIntOrNull())?.takeIf(Imo::isValid), callsign = d.str("callsign").text(), type = d.int("type"),
        length = d.int("length")?.takeIf { it > 0 }, beam = d.int("beam")?.takeIf { it > 0 }, draught = d.num("draught")?.takeIf { it > 0 }, destination = d.str("dest").text(), eta = d.str("eta")?.replace('T', ' ')?.takeIf { it.length == 11 })
}
