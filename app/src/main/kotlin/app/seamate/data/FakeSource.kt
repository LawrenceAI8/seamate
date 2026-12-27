package app.seamate.data

import app.seamate.core.geo.*
import app.seamate.core.ship.*
import app.seamate.core.source.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlin.random.Random

/** Stands in for the second service, so that its part of the map can be looked at without a key. Used only by debug builds. */
class FakeArea(private val count: Int) : AreaSource {
    override val name = "Simulation"; override val usable = true; override val areaKm2 = Pelyr.WIDE_KM2
    override suspend fun ready() = delay(1_500)
    override suspend fun area(box: Box): List<Vessel> = Random(3).let { r -> List(count) { Vessel(212_000_000 + it, LatLon(r.nextDouble(box.south, box.north), Geo.wrapLon(box.west + r.nextDouble() * box.width)), System.currentTimeMillis(), 9.0, r.nextDouble(360.0), name = "SECOND $it", type = listOf(70, 80, 60)[it % 3]) } }
}

/** Made-up ships for tests and for measuring the map with many of them. Used only by debug builds. */
class FakeSource(private val count: Int) : VesselDataSource {
    override val name = "Simulation"
    private val types = listOf(30, 52, 36, 40, 60, 70, 74, 80, 0)
    override fun capabilities() = Capabilities(400.0)

    override suspend fun snapshot(box: Box): List<Vessel> = Random(7).let { r -> List(count) { ship(it, LatLon(r.nextDouble(box.south, box.north), Geo.wrapLon(box.west + r.nextDouble() * box.width)), r) } }

    override fun stream(boxes: Flow<Box>): Flow<FeedEvent> = channelFlow {
        send(FeedEvent.Connected)
        boxes.collectLatest { b -> while (true) { repeat(20) { send(FeedEvent.Heard(ship(Random.nextInt(count), LatLon(Random.nextDouble(b.south, b.north), Geo.wrapLon(b.west + Random.nextDouble() * b.width)), Random))) }; delay(1_000) } }
    }

    private fun ship(i: Int, at: LatLon, r: Random) = Vessel(211_000_000 + i, at, System.currentTimeMillis(), r.nextDouble(20.0), r.nextDouble(360.0), r.nextInt(360), 0, "TEST $i", type = types[i % types.size], length = 100)

    override suspend fun vessel(mmsi: Int) = VesselDetails(Vessel(mmsi, name = "TEST"))
    override suspend fun track(mmsi: Int) = emptyList<TrackPoint>()
    override suspend fun search(text: String) = emptyList<Vessel>()
}
