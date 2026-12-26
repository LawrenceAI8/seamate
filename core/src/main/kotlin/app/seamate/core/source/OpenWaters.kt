package app.seamate.core.source

import app.seamate.core.geo.*
import app.seamate.core.ship.*
import kotlinx.serialization.*
import kotlinx.serialization.json.*
import java.time.Instant

/** The message formats of Open Waters AIS (https://openwaters.io/api/ais/). */
object OpenWaters {
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }

    @Serializable data class Collection(val features: List<Feature> = emptyList())
    @Serializable data class Feature(val geometry: Geometry? = null, val properties: Properties)
    @Serializable data class Geometry(val coordinates: JsonArray? = null)
    @Serializable data class Properties(
        val mmsi: Int, val kind: String? = null, val seen: String? = null, val name: String? = null, val imo: Int? = null, val callsign: String? = null, val type: Int? = null,
        val sog: Double? = null, val cog: Double? = null, val heading: Double? = null, @SerialName("nav_status") val nav: Int? = null,
        val length: Double? = null, val beam: Double? = null, val draught: Double? = null, val destination: String? = null, val eta: String? = null, val particulars: Facts? = null)
    @Serializable data class Facts(
        @SerialName("ship_type") val shipType: String? = null, val builder: String? = null, @SerialName("year_built") val yearBuilt: Int? = null, @SerialName("gross_tonnage") val grossTonnage: Double? = null,
        val deadweight: Double? = null, val owner: String? = null, val operator: String? = null, @SerialName("home_port") val homePort: String? = null, val wikipedia: String? = null, val image: String? = null)
    @Serializable data class Track(val geometry: Geometry? = null, val properties: TrackProperties = TrackProperties())
    @Serializable data class TrackProperties(val times: List<String> = emptyList())

    /** Null for buoys, stations and other things that are no ships. */
    fun vessel(f: Feature): Vessel? {
        val p = f.properties
        if (p.kind != null && p.kind != "vessel" || !Mmsi.isVessel(p.mmsi)) return null
        val at = f.geometry?.coordinates?.let(::point)
        return Vessel(p.mmsi, at, if (at != null) millis(p.seen) else 0, p.sog?.speed(), p.cog?.course(), p.heading?.toInt()?.bow(), p.nav, p.name.text(), p.imo?.takeIf(Imo::isValid), p.callsign.text(), p.type,
            p.length?.toInt()?.takeIf { it > 0 }, p.beam?.toInt()?.takeIf { it > 0 }, p.draught?.takeIf { it > 0 }, p.destination.text(), p.eta)
    }

    fun details(f: Feature): VesselDetails? = vessel(f)?.let { v ->
        VesselDetails(v, f.properties.particulars?.run {
            Particulars(shipType, builder, yearBuilt, grossTonnage?.toInt(), deadweight?.toInt(), owner, operator, homePort, wikipedia, image?.let(Commons::photo))
        })
    }

    fun track(t: Track): List<TrackPoint> {
        val c = t.geometry?.coordinates ?: return emptyList()
        val points = if (c.firstOrNull() is JsonArray) c.map { point(it.jsonArray) } else listOf(point(c))
        return points.zip(t.properties.times) { p, at -> p?.let { TrackPoint(it, millis(at)) } }.filterNotNull()
    }

    /** One frame of the live stream. Null for message types without use here, such as those of buoys and shore stations. */
    fun event(frame: String): Vessel? {
        val e = json.parseToJsonElement(frame).jsonObject
        if (e.str("type") != "event") return null
        val mmsi = e.num("mmsi")?.toInt()?.takeIf(Mmsi::isVessel) ?: return null
        val m = e["message"] as? JsonObject ?: return null
        val ms = millis(e.str("time"))
        fun moving() = Vessel(mmsi, at(m.num("Latitude"), m.num("Longitude")), ms, m.num("Sog")?.speed(), m.num("Cog")?.course(), m.num("TrueHeading")?.toInt()?.bow(), m.num("NavigationalStatus")?.toInt()?.takeIf { it != 15 })
        return when (e.str("msg_type")) {
            "PositionReport", "StandardClassBPositionReport" -> moving().takeIf { it.pos != null }
            // Its low-precision speeds and courses are whole numbers, with their own "not available" values.
            "LongRangeAisBroadcastMessage" -> moving().takeIf { it.pos != null }?.let { it.copy(sog = it.sog?.takeIf { s -> s < 63 }) }
            "ExtendedClassBPositionReport" -> moving().copy(name = m.str("Name").text(), type = m.num("Type")?.toInt()).sized(m)
            "ShipStaticData" -> Vessel(mmsi, name = m.str("Name").text(), imo = m.num("ImoNumber")?.toInt()?.takeIf(Imo::isValid), callsign = m.str("CallSign").text(), type = m.num("Type")?.toInt(),
                draught = m.num("MaximumStaticDraught")?.takeIf { it > 0 }, destination = m.str("Destination").text(), eta = (m["Eta"] as? JsonObject)?.let(::eta)).sized(m)
            "StaticDataReport" -> {
                val a = (m["ReportA"] as? JsonObject)?.takeIf { it.on("Valid") }; val b = (m["ReportB"] as? JsonObject)?.takeIf { it.on("Valid") }
                Vessel(mmsi, name = a?.str("Name").text(), callsign = b?.str("CallSign").text(), type = b?.num("ShipType")?.toInt()).let { if (b != null) it.sized(b) else it }
            }
            else -> null
        }
    }

    /** What the service says when it refuses a subscription. */
    fun error(frame: String): String? = json.parseToJsonElement(frame).jsonObject.takeIf { it.str("type") == "error" }?.let { it.str("message") ?: it.str("error") ?: "refused" }

    fun subscribe(boxes: List<Box>): String = buildJsonObject {
        put("type", "subscribe")
        putJsonArray("bbox") { boxes.forEach { b -> addJsonArray { add(b.south); add(b.west); add(b.north); add(b.east) } } }
    }.toString()

    private fun Vessel.sized(m: JsonObject): Vessel {
        val d = m["Dimension"] as? JsonObject ?: return this
        fun sum(a: String, b: String) = ((d.num(a) ?: 0.0) + (d.num(b) ?: 0.0)).toInt().takeIf { it > 0 }
        return copy(length = sum("A", "B"), beam = sum("C", "D"))
    }

    private fun eta(e: JsonObject): String? {
        val (mo, d, h, mi) = listOf("Month", "Day", "Hour", "Minute").map { e.num(it)?.toInt() ?: return null }
        return if (mo in 1..12 && d in 1..31 && h in 0..23 && mi in 0..59) "%02d-%02d %02d:%02d".format(java.util.Locale.ROOT, mo, d, h, mi) else null
    }

    // AIS marks a missing value with a number outside the possible range.
    private fun Double.speed() = takeIf { it in 0.0..102.2 }
    private fun Double.course() = takeIf { it >= 0 && it < 360 }
    private fun Int.bow() = takeIf { it in 0..359 }
    private fun at(lat: Double?, lon: Double?) = if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) LatLon(lat, lon) else null
    private fun point(c: JsonArray) = at((c.getOrNull(1) as? JsonPrimitive)?.doubleOrNull, (c.getOrNull(0) as? JsonPrimitive)?.doubleOrNull)
}

internal fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.num(key: String) = (this[key] as? JsonPrimitive)?.doubleOrNull
internal fun JsonObject.on(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull == true
internal fun millis(iso: String?): Long = iso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0

/** AIS fills unused letters with "@", and many crews leave only dots or zeros. */
internal fun String?.text(): String? = this?.substringBefore('@')?.trim()?.takeIf { t -> t.any(Char::isLetterOrDigit) && t.any { it != '0' } }
