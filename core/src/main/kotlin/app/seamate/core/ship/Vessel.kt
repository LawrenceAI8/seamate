package app.seamate.core.ship

import app.seamate.core.geo.LatLon

/**
 * What is known about a ship. Every part except the MMSI can be missing: positions and names arrive in separate messages.
 * Speeds are in knots, directions in degrees, lengths in metres.
 */
data class Vessel(
    val mmsi: Int,
    val pos: LatLon? = null, /** When [pos] was sent. */ val posMs: Long = 0,
    val sog: Double? = null, val cog: Double? = null, val heading: Int? = null, val nav: Int? = null,
    val name: String? = null, val imo: Int? = null, val callsign: String? = null, val type: Int? = null,
    val length: Int? = null, val beam: Int? = null, val draught: Double? = null,
    val destination: String? = null, /** As sent: month, day and time in UTC, like "12-26 16:30". */ val eta: String? = null,
    /** False when a register names this IMO number but the ship itself doesn't confirm it. */ val imoSure: Boolean = true,
) {
    val category get() = VesselCategory.of(type)
    val flag get() = Mmsi.flag(mmsi)
    val title get() = name ?: "MMSI ${"%09d".format(java.util.Locale.ROOT, mmsi)}"
    val underWay get() = (sog ?: 0.0) >= 0.5
    /** Where the bow points. The course is only a stand-in while the ship moves; at rest it is noise. */
    val direction: Double? get() = heading?.toDouble() ?: cog?.takeIf { underWay }

    /** Joins two reports of the same ship. The newer position wins; a missing detail never replaces a known one. */
    fun with(new: Vessel): Vessel {
        val newer = new.pos != null && new.posMs >= posMs
        val takeImo = new.imo != null && (new.imoSure || !imoSure || imo == null)
        return Vessel(mmsi, if (newer) new.pos else pos, if (newer) new.posMs else posMs,
            if (newer) new.sog else sog, if (newer) new.cog else cog, if (newer) new.heading else heading, if (newer) new.nav ?: nav else nav,
            new.name ?: name, if (takeImo) new.imo else imo, new.callsign ?: callsign, new.type?.takeIf { it != 0 } ?: type ?: new.type,
            new.length ?: length, new.beam ?: beam, new.draught ?: draught, new.destination ?: destination, new.eta ?: eta, if (takeImo) new.imoSure else imoSure)
    }
}

data class TrackPoint(val pos: LatLon, val ms: Long)

/** A photo that may be shown together with its [credit]. [page] has the full licence. */
data class Photo(val url: String, val page: String, val credit: String? = null)

/** The registered facts some ships have beyond AIS. */
data class Particulars(val kind: String? = null, val builder: String? = null, val built: Int? = null, val grossTonnage: Int? = null, val deadweight: Int? = null,
                       val owner: String? = null, val operator: String? = null, val homePort: String? = null, val wikipedia: String? = null, val photo: Photo? = null)

data class VesselDetails(val vessel: Vessel, val particulars: Particulars? = null)
