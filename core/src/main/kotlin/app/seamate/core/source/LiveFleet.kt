package app.seamate.core.source

import app.seamate.core.geo.*
import app.seamate.core.ship.Vessel

/** All ships heard recently, by MMSI. Safe to use from several threads. */
class LiveFleet(private val limit: Int = 25_000) {
    private val ships = HashMap<Int, Vessel>()
    /** Grows with every change, so a reader can tell whether it has to look again. */
    @Volatile var version = 0L; private set
    val size get() = synchronized(ships) { ships.size }

    operator fun get(mmsi: Int): Vessel? = synchronized(ships) { ships[mmsi] }

    /** Adds what was heard. Returns the joined reports, for storing. */
    fun hear(reports: Collection<Vessel>): List<Vessel> = synchronized(ships) {
        if (reports.isEmpty()) return emptyList()
        val joined = reports.map { r -> (ships[r.mmsi]?.with(r) ?: r).also { ships[r.mmsi] = it } }
        if (ships.size > limit) ships.values.sortedBy { it.posMs }.take(ships.size - limit * 9 / 10).forEach { ships.remove(it.mmsi) }
        version++
        joined
    }

    /** Forgets ships that have been silent for longer than [STALE_MS]. */
    fun expire(nowMs: Long): Boolean = synchronized(ships) { ships.values.removeAll { it.posMs < nowMs - STALE_MS }.also { if (it) version++ } }

    fun inside(box: Box): List<Vessel> = synchronized(ships) { ships.values.filter { v -> v.pos?.let { it in box } == true } }

    companion object { const val STALE_MS = 30 * 60_000L }
}
