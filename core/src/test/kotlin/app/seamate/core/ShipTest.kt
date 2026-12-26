package app.seamate.core

import app.seamate.core.geo.LatLon
import app.seamate.core.ship.*
import app.seamate.core.ship.VesselCategory.*
import java.time.Instant
import kotlin.test.*

class ShipTest {
    @Test fun `every type number has the agreed category`() {
        fun expected(t: Int) = when (t) {
            30 -> FISHING; 31, 32, in 50..59 -> TUG; 36, 37 -> PLEASURE; in 40..49 -> HIGH_SPEED
            in 60..69 -> PASSENGER; in 70..79 -> CARGO; in 80..89 -> TANKER; else -> OTHER
        }
        for (t in 0..255) assertEquals(expected(t), VesselCategory.of(t), "type $t")
        assertEquals(OTHER, VesselCategory.of(null)); assertEquals(OTHER, VesselCategory.of(-1))
        assertEquals("Dredger", VesselCategory.describe(33)); assertEquals("Cargo ship", VesselCategory.describe(74)); assertEquals("Type not known", VesselCategory.describe(null))
    }

    @Test fun `IMO numbers are checked by their last digit`() {
        for (n in listOf(9811000, 9074729, 9780665, 9327578, 9241061)) assertTrue(Imo.isValid(n), "$n")
        for (n in listOf(9811001, 9811010, 1234568, 0, -9811000, 981100, 98110000)) assertFalse(Imo.isValid(n), "$n")
        assertEquals(9811000, Imo.parse(" imo 9811000 ")); assertEquals(9811000, Imo.parse("IMO9811000"))
        assertNull(Imo.parse("9811001")); assertNull(Imo.parse("98110")); assertNull(Imo.parse("EVER GIVEN")); assertNull(Imo.parse("٩٨١١٠٠٠"))
    }

    @Test fun `exactly one last digit fits each number`() { for (six in 100_000..999_999 step 7919) assertEquals(1, (0..9).count { Imo.isValid(six * 10 + it) }) }

    @Test fun `the flag comes from the right three digits`() {
        val flags = mapOf(232063671 to "GB", 244733945 to "NL", 636026627 to "LR", 353136000 to "PA", 277586000 to "LT", 368168720 to "US", 338123456 to "US", 477123456 to "HK", 563012345 to "SG", 211234560 to "DE",
            2275120 to "FR" /* coast station */, 992356242 to "GB" /* buoy */, 982351234 to "GB" /* ship's boat */, 111232512 to "GB" /* rescue aircraft */, 823212345 to "GB" /* handheld */, 23212345 to "GB" /* group */)
        for ((mmsi, iso) in flags) assertEquals(iso, Mmsi.flag(mmsi), "$mmsi")
        for (none in listOf(970123456, 200123456, 123456789, 0, 999)) assertNull(Mmsi.flag(none), "$none")
        assertEquals("Liberia", Mmsi.countryName("LR")); assertEquals("🇱🇷", Mmsi.emoji("LR"))
    }

    @Test fun `every flag is a real country`() {
        val known = java.util.Locale.getISOCountries().toSet()
        for (mid in 201..775) Mmsi.flag(mid * 1_000_000 + 1)?.let { assertTrue(it in known, "$mid $it") }
    }

    @Test fun `only ships belong on the map`() {
        assertTrue(Mmsi.isVessel(636026627)); assertTrue(Mmsi.isVessel(982351234))
        for (no in listOf(2275120, 992356242, 970123456, 111232512, 0)) assertFalse(Mmsi.isVessel(no), "$no")
    }

    @Test fun `joining reports keeps what is known`() {
        val a = Vessel(1, LatLon(1.0, 1.0), 100, sog = 5.0, name = "ANNA", imo = 9811000, type = 70)
        val b = a.with(Vessel(1, LatLon(2.0, 2.0), 200, sog = 6.0, type = 0))
        assertEquals(LatLon(2.0, 2.0), b.pos); assertEquals(6.0, b.sog); assertEquals("ANNA", b.name); assertEquals(9811000, b.imo); assertEquals(70, b.type)
        assertEquals(b, b.with(Vessel(1, LatLon(9.0, 9.0), 150, sog = 1.0)), "an older position arriving late")
        val renamed = b.with(Vessel(1, name = "BERTA")); assertEquals("BERTA", renamed.name); assertEquals(b.pos, renamed.pos)
    }

    @Test fun `direction ignores the course of a ship at rest`() {
        assertEquals(90.0, Vessel(1, heading = 90, cog = 10.0, sog = 0.0).direction); assertEquals(10.0, Vessel(1, cog = 10.0, sog = 3.0).direction); assertNull(Vessel(1, cog = 10.0, sog = 0.1).direction)
    }

    @Test fun `arrival gets the year that fits best`() {
        val now = Instant.parse("2026-12-26T12:00:00Z").toEpochMilli()
        assertEquals(Instant.parse("2027-01-02T16:00:00Z"), Words.eta("01-02 16:00", now)); assertEquals(Instant.parse("2026-12-24T14:00:00Z"), Words.eta("12-24 14:00", now))
        for (bad in listOf(null, "", "00-00 24:60", "13-01 10:00", "02-30 10:00")) assertNull(Words.eta(bad, now))
        assertEquals("Moored", Words.nav(5)); assertNull(Words.nav(15)); assertNull(Words.nav(null))
    }
}
