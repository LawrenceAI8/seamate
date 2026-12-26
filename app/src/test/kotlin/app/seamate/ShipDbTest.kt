package app.seamate

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seamate.core.geo.*
import app.seamate.core.ship.*
import app.seamate.data.ShipStore
import app.seamate.data.db.ShipDb
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.*

@RunWith(AndroidJUnit4::class) @Config(application = android.app.Application::class)
class ShipDbTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ShipDb::class.java).build()
    private val store = ShipStore(db); private val now = System.currentTimeMillis()
    @AfterTest fun close() = db.close()

    @Test fun `a missing value never replaces a known one`() = runBlocking {
        store.save(listOf(Vessel(244000001, LatLon(52.0, 4.0), now - 60_000, 10.0, nav = 0, name = "ALFA", imo = 9811000, type = 70, length = 100)))
        store.save(listOf(Vessel(244000001, LatLon(52.1, 4.1), now, 11.0, type = 0, destination = "NLRTM")))
        val v = store.known(listOf(244000001)).single()
        assertEquals("ALFA", v.name); assertEquals(9811000, v.imo); assertEquals(70, v.type); assertEquals(100, v.length); assertEquals("NLRTM", v.destination); assertEquals(LatLon(52.1, 4.1), v.pos); assertEquals(11.0, v.sog); assertEquals(0, v.nav)
        store.save(listOf(Vessel(244000001, LatLon(1.0, 1.0), now - 90_000))); assertEquals(LatLon(52.1, 4.1), store.known(listOf(244000001)).single().pos, "an older position must not win")
    }

    @Test fun `search by IMO number`() = runBlocking {
        store.save(listOf(Vessel(353136000, LatLon(1.0, 1.0), now - 9_000_000, name = "EVER GIVEN", imo = 9811000), Vessel(636026627, LatLon(2.0, 2.0), now, name = "EVER GIVEN", imo = 9811000), Vessel(244000002, imo = 9074729, imoSure = false)))
        assertEquals(636026627, store.byImo(9811000)!!.mmsi); assertNull(store.byImo(9241061)); assertFalse(store.byImo(9074729)!!.imoSure)
        store.save(listOf(Vessel(244000002, imo = 9241061))); assertEquals(9241061, store.known(listOf(244000002)).single().imo, "what the ship sends replaces a guess")
        store.save(listOf(Vessel(244000002, imo = 9074729, imoSure = false))); assertEquals(9241061, store.known(listOf(244000002)).single().imo, "a guess doesn't replace what the ship sends")
    }

    @Test fun `search by name`() = runBlocking {
        store.save(listOf("MAERSK KARUN", "Ever Maersk", "MAERSKLIKE", "OTHER", "50% OFF", "50 OFF").mapIndexed { i, n -> Vessel(244000100 + i, name = n) })
        assertEquals(listOf("MAERSK KARUN", "MAERSKLIKE", "Ever Maersk"), store.byName("maersk").map { it.name }); assertEquals(listOf("50% OFF"), store.byName("50%").map { it.name })
    }

    @Test fun `ships of an area, also across the date line`() = runBlocking {
        store.save(listOf(170.0, 179.0, -179.0, 0.0).mapIndexed { i, lon -> Vessel(244000200 + i, LatLon(10.0, lon), now - i) })
        assertEquals(setOf(179.0, -179.0), store.inside(Box(0.0, 175.0, 20.0, -175.0)).map { it.pos!!.lon }.toSet()); assertEquals(1, store.inside(Box(0.0, -1.0, 20.0, 1.0)).size); assertEquals(2, store.inside(Box.WORLD, 2).size)
    }

    @Test fun track() = runBlocking {
        val t = listOf(now - 200_000_000, now - 2_000, now - 1_000).map { TrackPoint(LatLon(1.0, 2.0), it) }
        store.saveTrack(244000001, t); store.saveTrack(244000001, t); assertEquals(t.drop(1), store.track(244000001))
    }
}
