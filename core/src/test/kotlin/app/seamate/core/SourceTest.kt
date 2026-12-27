package app.seamate.core

import app.seamate.core.geo.*
import app.seamate.core.ship.Vessel
import app.seamate.core.source.*
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.*

class SourceTest {
    private fun near(a: Double, b: Double, d: Double = 1e-6) = assertTrue(abs(a - b) < d, "$a is not $b")

    @Test fun `distances and directions`() {
        near(Geo.distanceNm(LatLon(0.0, 0.0), LatLon(1.0, 0.0)), 60.04, .01); near(Geo.distanceNm(LatLon(0.0, 179.5), LatLon(0.0, -179.5)), 60.04, .01)
        val to = Geo.move(LatLon(50.0, 0.0), 90.0, 10.0); near(Geo.distanceNm(LatLon(50.0, 0.0), to), 10.0, 1e-6); assertEquals("E", Geo.compass(Geo.bearing(LatLon(50.0, 0.0), to)))
    }

    @Test fun `boxes across the date line`() {
        val b = Box(-10.0, 175.0, 10.0, -175.0)
        near(b.width, 10.0); near(b.area, 200.0); near(abs(b.centre.lon), 180.0)
        assertTrue(LatLon(0.0, 179.0) in b); assertTrue(LatLon(0.0, -179.0) in b); assertFalse(LatLon(0.0, 0.0) in b)
        assertEquals(listOf(Box(-10.0, 175.0, 10.0, 180.0), Box(-10.0, -180.0, 10.0, -175.0)), b.split())
        val wide = b.scaled(1.5); near(wide.width, 15.0); assertTrue(b in wide); assertFalse(wide in b)
        assertEquals(1, Box(0.0, 0.0, 1.0, 1.0).split().size); assertTrue(b in Box.WORLD)
    }

    @Test fun `small areas are live and large ones are not`() {
        val small = Box(51.0, 2.0, 53.0, 4.0)
        val live = assertIs<Plan.Live>(AreaPlanner.plan(small, 100.0)); assertEquals(small, live.watch); assertTrue(small in live.fetch); near(live.fetch.area, 4 * 1.4 * 1.4, 1e-6)
        val edge = assertIs<Plan.Live>(AreaPlanner.plan(Box(40.0, 0.0, 49.0, 10.0), 100.0)); assertTrue(edge.fetch.area < 100)
        assertEquals(Plan.World, AreaPlanner.plan(Box(40.0, 0.0, 50.0, 10.0), 100.0)); assertIs<Plan.Live>(AreaPlanner.plan(Box(40.0, 0.0, 50.0, 10.0), 400.0))
        assertEquals(Plan.World, AreaPlanner.plan(Box.WORLD, 400.0))
    }

    @Test fun `the second service covers more than the first`() {
        val redSea = Box(12.0, 32.0, 30.0, 44.0)
        assertEquals(Plan.World, AreaPlanner.plan(redSea, 100.0)); assertEquals(Plan.Wide(redSea), AreaPlanner.plan(redSea, 100.0, Pelyr.AREA_KM2)); assertEquals(redSea, Pelyr.fit(redSea), "its stream may follow all of it")
        assertIs<Plan.Live>(AreaPlanner.plan(Box(18.0, 36.0, 24.0, 40.0), 100.0, Pelyr.AREA_KM2)); assertEquals(Plan.World, AreaPlanner.plan(Box(-35.0, -20.0, 37.0, 52.0), 100.0, Pelyr.WIDE_KM2))
        val phone = Box(5.0, 31.0, 33.0, 45.0); assertEquals(Plan.Wide(phone), AreaPlanner.plan(phone, 100.0, Pelyr.WIDE_KM2), "the Red Sea as a phone shows it")
    }

    @Test fun `a turn comes when the allowance does`() = kotlinx.coroutines.runBlocking {
        val a = Allowance(300) { 1 }; a.turn(); a.used(); val from = System.nanoTime(); a.turn()
        assertTrue((System.nanoTime() - from) / 1_000_000 >= 250); assertEquals(0, a.waitMs())
    }

    @Test fun `waits grow, vary and obey the service`() {
        val b = Backoff(1_000, 60_000, Random(1)); val waits = List(12) { b.next() }
        waits.forEachIndexed { i, w -> val full = minOf(60_000L, 1_000L shl i); assertTrue(w in full / 2..full, "$i: $w") }
        assertEquals(300_000, b.next(300_000)); b.reset(); assertTrue(b.next() <= 1_000)
    }

    @Test fun `silent ships disappear after half an hour`() {
        val f = LiveFleet(); val now = 10_000_000L; val p = LatLon(1.0, 1.0)
        f.hear(listOf(Vessel(1, p, now), Vessel(2, p, now - LiveFleet.STALE_MS - 1), Vessel(3, p, now - LiveFleet.STALE_MS + 1)))
        assertTrue(f.expire(now)); assertEquals(setOf(1, 3), f.inside(Box.WORLD).map { it.mmsi }.toSet()); val v = f.version; assertFalse(f.expire(now)); assertEquals(v, f.version)
    }

    @Test fun `a name heard before the position is kept`() {
        val f = LiveFleet(); f.hear(listOf(Vessel(1, name = "ANNA"))); assertTrue(f.inside(Box.WORLD).isEmpty())
        assertEquals("ANNA", f.hear(listOf(Vessel(1, LatLon(1.0, 1.0), 5))).single().name)
    }

    @Test fun `the fleet never grows without limit`() {
        val f = LiveFleet(100); f.hear((1..150).map { Vessel(it, LatLon(1.0, 1.0), it.toLong()) }); assertEquals(90, f.size); assertNotNull(f[150]); assertNull(f[1])
    }
}
