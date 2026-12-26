package app.seamate.data

import app.seamate.core.geo.*
import app.seamate.core.ship.*
import app.seamate.core.source.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlin.random.Random

/** Made-up ships for tests and for measuring the map with many of them. Used only by debug builds. */
class FakeSource(private val count: Int) : VesselDataSource {
    override val name = "Simulation"
    private val types = listOf(30, 52, 36, 40, 60, 70, 74, 80, 0)
    override fun capabilities() = Capabilities(400.0)

    override suspend fun snapshot(box: Box): List<Vessel> = Random(7).let { r -> List(count) { ship(it, LatLon(r.nextDouble(box.south, box.north), Geo.wrapLon(box.west + r.nextDouble() * box.width)), r) } }

    override fun stream(boxes: Flow<Box>): Flow<FeedEvent> = flow {
        emit(FeedEvent.Connected)
        boxes.collectLatest { b -> while (true) { emitAll(flow { repeat(20) { emit(FeedEvent.Heard(ship(Random.nextInt(count), LatLon(Random.nextDouble(b.south, b.north), Geo.wrapLon(b.west + Random.nextDouble() * b.width)), Random))) } }); delay(1_000) } }
    }

    private fun ship(i: Int, at: LatLon, r: Random) = Vessel(211_000_000 + i, at, System.currentTimeMillis(), r.nextDouble(20.0), r.nextDouble(360.0), r.nextInt(360), 0, "TEST $i", type = types[i % types.size], length = 100)

    override suspend fun vessel(mmsi: Int) = VesselDetails(Vessel(mmsi, name = "TEST"))
    override suspend fun track(mmsi: Int) = emptyList<TrackPoint>()
    override suspend fun search(text: String) = emptyList<Vessel>()
}
