package app.seamate.data

import app.seamate.core.geo.*
import app.seamate.core.ship.*
import app.seamate.data.db.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import javax.inject.*

/** Remembers ships on the phone: for IMO searches, for names, and for a map without a connection. */
@Singleton
class ShipStore @Inject constructor(db: ShipDb) {
    private val ships = db.ships()
    private val waiting = HashMap<Int, Vessel>()
    /** What was written last for a ship, so that an unchanged report costs nothing. */
    private val written = HashMap<Int, Pair<StaticRow, Long>>()

    /** Stores everything from [heard], in one go every few seconds, until cancelled. */
    suspend fun keep(heard: Flow<List<Vessel>>) = coroutineScope {
        val now = System.currentTimeMillis()
        launch { ships.forgetPositions(now - 30 * DAY); ships.forgetTracks(now - 2 * DAY) }
        launch { heard.collect { list -> synchronized(waiting) { list.forEach { waiting[it.mmsi] = it } } } }
        // Once started, a flush is never broken off, or the ships in it would be lost.
        try { while (true) { delay(5_000); withContext(NonCancellable) { flush() } } } finally { withContext(NonCancellable) { flush() } }
    }

    suspend fun save(list: List<Vessel>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val changed = synchronized(written) { list.filter { v -> written.put(v.mmsi, v.facts(0) to v.posMs) != (v.facts(0) to v.posMs) }.also { if (written.size > 40_000) written.clear() } }
        // Short transactions, so that a search doesn't have to wait for thousands of ships.
        changed.chunked(500).forEach { part -> ships.save(part.map { it.facts(now) }, part.mapNotNull { v -> v.pos?.let { PositionRow(v.mmsi, it.lat, it.lon, v.posMs, v.sog, v.cog, v.heading, v.nav) } }) }
    }

    private suspend fun flush() { val list = synchronized(waiting) { waiting.values.toList().also { waiting.clear() } }; if (list.isNotEmpty()) save(list) }

    suspend fun known(mmsis: List<Int>): List<Vessel> = mmsis.chunked(900).flatMap { ships.ships(it) }.map(ShipRow::vessel)
    suspend fun byImo(imo: Int): Vessel? = ships.byImo(imo)?.vessel()
    suspend fun byName(text: String): List<Vessel> = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_").let { ships.byName("$it%", "% $it%") }.map(ShipRow::vessel)
    suspend fun inside(b: Box, limit: Int = 5_000): List<Vessel> = ships.inside(b.south, b.west, b.north, b.east, limit).map(ShipRow::vessel)

    suspend fun saveTrack(mmsi: Int, points: List<TrackPoint>) = ships.addTrack(points.map { TrackRow(mmsi, it.ms, it.pos.lat, it.pos.lon) })
    suspend fun track(mmsi: Int): List<TrackPoint> = ships.track(mmsi, System.currentTimeMillis() - DAY).map { TrackPoint(LatLon(it.lat, it.lon), it.ms) }

    private fun Vessel.facts(now: Long) = StaticRow(mmsi, name, imo, imoSure, callsign, type, length, beam, draught, destination, eta, now)

    private companion object { const val DAY = 86_400_000L }
}
