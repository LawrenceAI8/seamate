package app.seamate

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seamate.core.geo.*
import app.seamate.core.ship.*
import app.seamate.core.source.*
import app.seamate.data.*
import app.seamate.data.db.ShipDb
import app.seamate.data.net.PelyrStream
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.*

@RunWith(AndroidJUnit4::class) @Config(application = Application::class)
class LiveFeedTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val db = Room.inMemoryDatabaseBuilder(app, ShipDb::class.java).build(); private val store = ShipStore(db)
    @AfterTest fun close() = db.close()

    private class Service(val limit: FeedException? = null, val sent: List<Vessel> = emptyList()) : VesselDataSource {
        val areas = ArrayList<Box>(); val streams = java.util.concurrent.atomic.AtomicInteger()
        override val name = "test"; override fun capabilities() = Capabilities(100.0)
        override suspend fun snapshot(box: Box): List<Vessel> { synchronized(areas) { areas += box }; limit?.let { throw it }; return sent }
        override fun stream(boxes: Flow<Box>) = flow<FeedEvent> { streams.incrementAndGet(); limit?.let { throw it }; emit(FeedEvent.Connected); awaitCancellation() }
        override suspend fun vessel(mmsi: Int) = null; override suspend fun track(mmsi: Int) = emptyList<TrackPoint>(); override suspend fun search(text: String) = emptyList<Vessel>()
    }
    private fun feed(s: VesselDataSource) = LiveFeed(s, PelyrStream(okhttp3.OkHttpClient()), Online(app), KeyVault(app), store)

    @Test fun `a request to wait is obeyed, even when the map moves`() = runBlocking {
        val s = Service(FeedException("slow down", 429, 60_000)); val f = feed(s); val work = launch { f.run() }
        for (lat in listOf(10.0, 20.0, 30.0)) { f.look(Box(lat, 0.0, lat + 2, 2.0)); delay(900) }
        // Out to the world view and back, which would open a new connection.
        f.look(Box.WORLD); delay(700); f.look(Box(10.0, 0.0, 12.0, 2.0)); delay(3_500)
        assertEquals(1, s.areas.size); assertEquals(1, s.streams.get()); assertEquals(Trouble.BUSY, f.state.value.trouble)
        assertEquals(429, assertFailsWith<FeedException> { f.snapshot(Box(0.0, 0.0, 1.0, 1.0)) }.status); assertEquals(1, s.areas.size, "ships near me obey it as well")
        work.cancelAndJoin()
    }

    @Test fun `ships arrive on the map and in the memory, and a small move asks nothing new`() = runBlocking {
        val s = Service(sent = listOf(Vessel(244000001, LatLon(11.0, 1.0), System.currentTimeMillis(), name = "ALFA", imo = 9811000))); val f = feed(s); val work = launch { f.run() }
        f.look(Box(10.0, 0.0, 12.0, 2.0)); withTimeout(5_000) { f.state.first { !it.loading && "test" in it.live } }
        f.look(Box(10.1, .1, 12.1, 2.1)); delay(4_500)
        assertEquals(1, s.areas.size); assertEquals("ALFA", f.fleet[244000001]?.name)
        work.cancelAndJoin(); assertEquals(244000001, store.byImo(9811000)?.mmsi, "stored at the latest when the map is left")
    }
}
