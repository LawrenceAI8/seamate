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
    private class Second(override val usable: Boolean = true, val failure: FeedException? = null, val sent: List<Vessel> = emptyList(), val limitKm2: Double = 1e9) : AreaSource {
        val asked = java.util.concurrent.CopyOnWriteArrayList<Box>()
        override val name = "second"; override val areaKm2 = Pelyr.WIDE_KM2; override suspend fun ready() {}
        override suspend fun area(box: Box): List<Vessel> { asked += box; if (Pelyr.km2(box) > limitKm2) throw FeedException("too large", 400); failure?.let { throw it }; return sent }
    }
    private fun feed(s: VesselDataSource, second: AreaSource = Second(false)) = LiveFeed(s, second, PelyrStream(okhttp3.OkHttpClient()), Online(app), KeyVault(app), store)

    @Test fun `a request to wait is obeyed, even when the map moves`() = runBlocking {
        val s = Service(FeedException("slow down", 429, 60_000)); val f = feed(s); val work = launch { f.run() }
        for (lat in listOf(10.0, 20.0, 30.0)) { f.look(Box(lat, 0.0, lat + 2, 2.0)); delay(900) }
        // Out to the world view and back, which would open a new connection.
        f.look(Box.WORLD); delay(700); f.look(Box(10.0, 0.0, 12.0, 2.0)); delay(3_500)
        assertEquals(1, s.areas.size); assertEquals(1, s.streams.get()); assertEquals(Trouble.BUSY, f.state.value.trouble)
        assertEquals(429, assertFailsWith<FeedException> { f.snapshot(Box(0.0, 0.0, 1.0, 1.0)) }.status); assertEquals(1, s.areas.size, "ships near me obey it as well")
        work.cancelAndJoin()
    }

    private val redSea = Box(12.0, 32.0, 30.0, 44.0)
    private fun heard(mmsi: Int, minutesAgo: Int) = Vessel(mmsi, LatLon(20.0, 38.0), System.currentTimeMillis() - minutesAgo * 60_000L)

    @Test fun `the second service fills an area that is too large for the first`() = runBlocking {
        val s = Service(); val more = Second(sent = listOf(heard(244000001, 5), heard(244000002, 45))); val f = feed(s, more); val work = launch { f.run() }
        f.look(redSea); withTimeout(5_000) { f.state.first { it.wide && it.second?.asking == false } }
        assertTrue(f.state.value.world, "the world tiles stay"); assertEquals(setOf(244000001), f.fromSecond.toSet(), "nothing older than half an hour"); assertNotNull(f.fleet[244000001]); assertNull(f.fleet[244000002])
        assertTrue(redSea in more.asked.single()); assertEquals(0, s.areas.size)
        // Closer, the first service answers as well, and the second needs no new question.
        f.look(Box(18.0, 36.0, 22.0, 40.0)); withTimeout(5_000) { f.state.first { !it.world && !it.loading } }; delay(300); assertEquals(1, s.areas.size); assertEquals(1, more.asked.size)
        f.look(Box.WORLD); withTimeout(5_000) { f.state.first { it.world && !it.wide && it.second == null } }; assertEquals(1, more.asked.size)
        work.cancelAndJoin()
    }

    @Test fun `an area refused for its size is asked again smaller, once`() = runBlocking {
        val more = Second(sent = listOf(heard(244000001, 5)), limitKm2 = 3_500_000.0); val f = feed(Service(), more); val work = launch { f.run() }
        f.look(Box(5.0, 31.0, 33.0, 45.0)); withTimeout(5_000) { f.state.first { it.second?.asking == false } }; delay(800)
        assertEquals(2, more.asked.size); assertTrue(Pelyr.km2(more.asked[1]) <= Pelyr.AREA_KM2); assertNull(f.state.value.second?.trouble); assertNotNull(f.fleet[244000001]); work.cancelAndJoin()
    }

    @Test fun `across the date line it is asked twice`() = runBlocking {
        val more = Second(); val f = feed(Service(), more); val work = launch { f.run() }
        f.look(Box(-10.0, 172.0, 8.0, -176.0)); withTimeout(5_000) { f.state.first { it.second?.asking == false } }
        assertEquals(2, more.asked.size); assertTrue(more.asked.all { it.west < it.east }); work.cancelAndJoin()
    }

    @Test fun `a refusal by the second service is told and not repeated for every move`() = runBlocking {
        val more = Second(failure = FeedException("bad key", 401)); val f = feed(Service(), more); val work = launch { f.run() }
        f.look(redSea); withTimeout(5_000) { f.state.first { it.second?.trouble == Trouble.KEY } }
        f.look(Box(-10.0, 60.0, 8.0, 72.0)); delay(1_200); assertEquals(1, more.asked.size); assertEquals(Trouble.KEY, f.state.value.second?.trouble); assertNull(f.state.value.trouble, "the first service is fine")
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
