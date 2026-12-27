package app.seamate.core.source

import app.seamate.core.geo.Box
import app.seamate.core.ship.*
import kotlinx.coroutines.flow.Flow

/** What a provider allows. [areaCap] is in square degrees; 0 means that it has no live areas. */
data class Capabilities(val areaCap: Double)

sealed interface FeedEvent {
    data object Connected : FeedEvent
    data class Heard(val vessel: Vessel) : FeedEvent
}

/** [retryAfterMs] is set when the provider says how long to wait. */
class FeedException(message: String, val status: Int = 0, val retryAfterMs: Long? = null, cause: Throwable? = null) : Exception(message, cause)

/** A live stream of ship reports. */
interface VesselStream {
    val name: String
    /** Follows the newest of [boxes] over one connection. Fails with [FeedException] when the connection ends; the caller decides about another try. */
    fun stream(boxes: Flow<Box>): Flow<FeedEvent>
}

/** A further service that gives all ships of an area at once, also for areas that are too large for the main one. */
interface AreaSource {
    val name: String
    /** False when it needs a key that isn't there. */
    val usable: Boolean
    /** The largest area worth asking for, in square kilometres. */
    val areaKm2: Double
    /** Waits until the service allows another question. */
    suspend fun ready()
    /** All ships the service hears in [box], which must not cross the date line. */
    suspend fun area(box: Box): List<Vessel>
}

/** One provider of ship positions. Everything the app shows comes through this, so providers can be exchanged or joined. */
interface VesselDataSource : VesselStream {
    fun capabilities(): Capabilities

    /** All ships last heard in [box] within the last 30 minutes. */
    suspend fun snapshot(box: Box): List<Vessel>

    suspend fun vessel(mmsi: Int): VesselDetails?
    suspend fun track(mmsi: Int): List<TrackPoint>
    /** By name or by MMSI. */
    suspend fun search(text: String): List<Vessel>
}
