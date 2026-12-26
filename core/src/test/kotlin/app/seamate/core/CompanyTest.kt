package app.seamate.core

import app.seamate.core.map.ShipGeoJson
import app.seamate.core.geo.LatLon
import app.seamate.core.ship.*
import app.seamate.core.source.Allowance
import java.io.File
import kotlin.test.*

class CompanyTest {
    private val assets = File("../app/src/main/assets")
    private val ports = File(assets, "ports.txt").useLines { Ports(it) }
    private val fleet = File(assets, "logos/fleet.txt").useLines { Companies(it) }

    @Test fun `port codes get their name`() {
        val expected = mapOf("NLRTM" to "NLRTM, Rotterdam", "NL RTM" to "NLRTM, Rotterdam", "NL-IJM" to "NLIJM, IJmuiden/Velsen", "be anr" to "BEANR, Antwerpen", "CNSHA" to "CNSHA, Shanghai",
            "DEHAM>NLRTM" to "DEHAM, Hamburg > NLRTM, Rotterdam", "SG SIN => NL RTM" to "SGSIN, Singapore > NLRTM, Rotterdam", "GBFXT->BEANR" to "GBFXT, Felixstowe > BEANR, Antwerpen", "HOME/NLRTM" to "HOME > NLRTM, Rotterdam", ">NLRTM" to "NLRTM, Rotterdam", "NLRTM@@@@H" to "NLRTM, Rotterdam")
        for ((sent, read) in expected) assertEquals(read, ports.readable(sent), sent)
    }

    @Test fun `everything else stays as the crew entered it`() {
        for (t in listOf("ROTTERDAM", "ROTTERDAM NLRTM", "FISHING GROUNDS", "MALTA", "GENOA", "DELFT", "BRAKE", "KALLO", "HOORN", "VEERE", "THUIS", "US^0XXX", "ANCHOR/WAIT", "?")) assertEquals(t, ports.readable(t))
        assertNull(Ports.tidy("@@@@@@B")); assertNull(Ports.tidy("  \" ")); assertEquals("GOES", Ports.tidy("GOES@@@A"))
    }

    @Test fun `the company comes from the IMO number`() {
        assertEquals("Evergreen Marine", fleet.of(Vessel(1, name = "EVER GIVEN", imo = 9811000, type = 70))?.name)
        assertNull(fleet.of(Vessel(1, name = "EVER GIVEN", imo = 9811000, imoSure = false, type = 70)), "an unconfirmed number is no proof"); assertNull(fleet.of(Vessel(1, name = "ANNA"))); assertNull(fleet.of(Vessel(1)))
    }

    @Test fun `a fleet's own way of naming ships is newer than the list`() {
        assertEquals("Q1023867", fleet.of(Vessel(1, name = "CMA CGM NEW", imo = 9811000, type = 70))?.id); assertEquals("Q446750", fleet.of(Vessel(1, name = "GUDRUN MAERSK", type = 71))?.id)
        assertEquals("Q30642747", fleet.of(Vessel(1, name = "ONE STORK", type = 70, length = 364))?.id)
        for (no in listOf(Vessel(1, name = "ONE LOVE", type = 37, length = 12), Vessel(1, name = "ONE MORE", type = 70, length = 80), Vessel(1, name = "MSC", type = 70), Vessel(1, name = "MSC DAISY", type = 37))) assertNull(fleet.of(no), no.name)
    }

    @Test fun `every company has a picture and valid ships`() {
        val lines = File(assets, "logos/fleet.txt").readLines().map { it.split('\t') }; assertTrue(lines.size > 150)
        for ((id, name, ships) in lines) { assertTrue(File(assets, "logos/$id.webp").length() > 100, name); assertTrue(name.isNotBlank() && !name.matches(Regex("Q\\d+")), id); assertTrue(ships.split(' ').all { it.length == 7 }, name) }
    }

    @Test fun `the map is told which logo to draw`() {
        val at = LatLon(1.0, 2.0); val text = ShipGeoJson.of(listOf(Vessel(1, at, name = "A"), Vessel(2, at, name = "B")), { if (it.mmsi == 2) "logo-Q1" else null })
        assertEquals(1, Regex("\"l\":\"logo-Q1\"").findAll(text).count()); kotlinx.serialization.json.Json.parseToJsonElement(text)
    }

    @Test fun `units`() {
        assertEquals(listOf("33.3 km/h", "18.0 kn", "20.7 mph"), Units.entries.map { Measure.speed(18.0, it) }); assertEquals(listOf("400 m", "400 m", "1,312 ft"), Units.entries.map { Measure.length(400.0, it) })
        assertEquals(listOf("50 km", "27 NM", "31 mi"), Units.entries.map { Measure.distance(27.0, it) }); assertEquals(listOf("200 km", "1.9 km", "10 km"), listOf(108.0, 1.0, 5.39).map { Measure.distance(it, Units.METRIC) })
        assertNull(Measure.speed(null, Units.METRIC)); assertNull(Measure.length(null, Units.IMPERIAL))
    }

    @Test fun `calls are counted for a minute, and a pause counts more`() {
        var now = 1_000L; var limit = 3; val a = Allowance(60_000, { now }) { limit }
        assertEquals(3, a.left()); assertEquals(0, a.waitMs()); a.used(); now += 10_000; a.used(); a.used()
        assertEquals(0, a.left()); assertEquals(50_000, a.waitMs()); now += 50_000; assertEquals(1, a.left()); assertEquals(0, a.waitMs())
        a.pause(120_000); assertEquals(0, a.left()); assertEquals(120_000, a.waitMs()); now += 120_000; assertEquals(3, a.left()); limit = 60; assertEquals(60, a.left())
    }
}
