package app.seamate.core

import app.seamate.core.geo.*
import app.seamate.core.map.Nearby
import app.seamate.core.ship.Vessel
import kotlin.test.*

class NearbyTest {
    @Test fun `the box holds the whole circle, everywhere`() {
        for (at in listOf(LatLon(0.0, 0.0), LatLon(52.0, 4.0), LatLon(-70.0, 179.9), LatLon(78.0, -179.9))) for (d in 0..355 step 5) { val p = Geo.move(at, d.toDouble(), 24.9); assertTrue(p in Nearby.box(at, 25.0), "$at $d $p") }
        assertEquals(360.0, Nearby.box(LatLon(89.9, 0.0), 25.0).width)
    }

    @Test fun `what is asked for doesn't give away where the user is`() {
        val a = LatLon(51.98123, 4.10456); val asked = Nearby.box(a, 25.0).coarse(); assertTrue(Nearby.box(a, 25.0) in asked)
        assertEquals(asked, Nearby.box(LatLon(51.96, 4.09), 25.0).coarse(), "people a mile apart ask the same"); assertEquals(Box(50.0, 1.1, 52.0, 3.0), Box(50.0, 1.1, 52.0, 3.0).coarse())
        assertEquals(Box(-90.0, 179.9, 0.0, -179.9), Box(-90.0, 179.95, -.01, -179.95).coarse()); assertEquals(Box(-90.0, -180.0, 90.0, 180.0), Box.WORLD.coarse())
        val live = app.seamate.core.source.AreaPlanner.plan(Box(51.98, 4.1, 51.99, 4.11), 100.0) as app.seamate.core.source.Plan.Live; assertEquals(Box(51.9, 4.1, 52.0, 4.2), live.watch)
    }

    @Test fun `the nearest first, also across the date line`() {
        val me = LatLon(0.0, 179.99); val ships = listOf(Vessel(3, LatLon(1.0, 179.0)), Vessel(1, LatLon(0.0, -179.99)), Vessel(2, LatLon(0.1, 179.9)), Vessel(4))
        val near = Nearby.list(me, ships, 25.0); assertEquals(listOf(1, 2), near.map { it.vessel.mmsi }); assertEquals(1.2, near[0].nm, .01); assertEquals(90.0, near[0].bearing, .1); assertEquals(1, Nearby.list(me, ships, 25.0, 1).size)
    }
}
