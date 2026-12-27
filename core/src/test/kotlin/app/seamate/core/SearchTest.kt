package app.seamate.core

import app.seamate.core.geo.*
import app.seamate.core.map.ShipGeoJson
import app.seamate.core.ship.*
import app.seamate.core.source.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

class SearchTest {
    @Test fun `what was typed`() {
        assertEquals(Query.ByImo(9811000), Query.of(" imo 9811000")); assertEquals(Query.ByImo(9811000), Query.of("IMO: 9811000")); assertEquals(Query.ByMmsi(636026627), Query.of("636 026 627"))
        assertEquals(Query.ByName("ever given"), Query.of(" ever  given ")); assertEquals(Query.ByName("7 SEAS"), Query.of("7 SEAS")); assertEquals(Query.Empty, Query.of("  "))
        assertTrue((Query.of("9811001") as Query.Unusable).why.contains("last digit")); assertTrue((Query.of("12345") as Query.Unusable).why.contains("has 5"))
        assertIs<Query.Unusable>(Query.of("992351234")); assertIs<Query.Unusable>(Query.of("a")); assertEquals(Query.ByName("IMO"), Query.of("IMO"))
    }

    @Test fun ages() {
        val now = 1_000_000_000_000
        assertEquals(listOf("just now", "5 min ago", "3 h ago", "1 day ago", "4 days ago"), listOf(30, 300, 10_900, 100_000, 350_000).map { Ago.of(now - it * 1_000L, now) }); assertEquals("just now", Ago.of(now + 5_000, now))
        assertEquals("005°", Measure.degrees(4.6)); assertEquals("000°", Measure.degrees(359.7)); assertEquals("16 m", Measure.length(16.0, Units.METRIC)); assertEquals("15.8 m", Measure.length(15.8, Units.METRIC))
        assertEquals("22° 06.491' N, 017° 33.301' W", Measure.position(LatLon(22.108178, -17.555016))); assertEquals("51° 00.000' S, 003° 00.000' E", Measure.position(LatLon(-50.9999999, 2.9999999)))
    }

    // Recorded on 26 December 2026.
    @Test fun wikidata() {
        fun row(mmsi: String) = """{"mmsi":{"type":"literal","value":"$mmsi"},"image":{"type":"uri","value":"http://commons.wikimedia.org/wiki/Special:FilePath/EVER%20GIVEN%20%2849643352087%29%20%28cropped%29.jpg"},"shipLabel":{"xml:lang":"en","type":"literal","value":"Ever Given"}}"""
        val e = Wikidata.entry("""{"head":{"vars":[]},"results":{"bindings":[${row("353136000")},${row("636026627")}]}}""")!!
        assertEquals("Ever Given", e.name); assertEquals(listOf(353136000, 636026627), e.mmsis); assertEquals("File:EVER_GIVEN_(49643352087)_(cropped).jpg", Commons.title(e.photo!!))
        assertNull(Wikidata.entry("""{"results":{"bindings":[]}}""")); assertNull(Wikidata.entry("""{"results":{"bindings":[{"shipLabel":{"value":"Q123"}}]}}""")!!.name)
    }

    @Test fun `photo credit`() = assertEquals("kees torn, CC BY-SA 2.0", Commons.credit("""{"query":{"pages":{"89201766":{"imageinfo":[{"extmetadata":{"Artist":{"value":"<a rel=\"nofollow\" href=\"https://www.flickr.com/people/68359921@N08\">kees torn</a>"},"LicenseShortName":{"value":"CC BY-SA 2.0"}}}]}}}}"""))

    // Written from the documentation, because these two services answer only with a key.
    @Test fun `pelyr search`() {
        val body = """{"generated_at":"2026-12-26T12:00:00Z","count":3,"truncated":false,"results":[
            {"mmsi":353136000,"flag_country":"PA","match":{"kind":"exact","field":"imo","matched_name":"EVER GIVEN","score":1},"registry":{"name":"EVER GIVEN","imo":9811000,"last_seen":"2026-06-01T00:00:00Z"}},
            {"mmsi":636026627,"flag_country":"LR","match":{"kind":"exact","field":"imo","matched_name":"EVER GIVEN","score":1},"registry":{"name":"EVER GIVEN","imo":9811000,"callsign":"A8AB9","type":71,"length":400,"beam":59,"last_seen":"2026-12-26T11:00:00Z"},
             "static":{"name":"EVER GIVEN","dest":"BEANR","eta":"01-02T16:00","draught":15.8,"ts":"2026-12-26T11:00:00Z"},"position":{"live":true,"lat":22.1,"lon":-17.5,"sog":18,"cog":20,"heading":23,"nav_status":0,"ts":"2026-12-26T11:59:00Z"}},
            {"mmsi":211234560,"flag_country":"DE","match":{"kind":"similar","field":"name","matched_name":"EVER GIVE","score":0.8}}]}"""
        val (now, old) = Pelyr.found(body); assertEquals(2, Pelyr.found(body).size); assertEquals(353136000, old.mmsi)
        assertEquals(636026627, now.mmsi); assertEquals(9811000, now.imo); assertEquals("BEANR", now.destination); assertEquals("01-02 16:00", now.eta); assertEquals(LatLon(22.1, -17.5), now.pos); assertEquals(15.8, now.draught)
        assertEquals(emptyList(), Pelyr.found("""{"results":[]}"""))
    }

    @Test fun `pelyr stream`() {
        val p = Pelyr.frame("""{"type":"position","id":"9","license":"100","data":{"mmsi":230123456,"msg_type":1,"lat":60.1,"lon":24.9,"sog":12.3,"cog":45.6,"heading":null,"rx_ts":"2026-12-26T16:45:10Z"}}""") as Pelyr.Frame.Position
        assertEquals(LatLon(60.1, 24.9), p.vessel.pos); assertNull(p.vessel.heading); assertEquals(1798303510000, p.vessel.posMs)
        assertEquals(Pelyr.Frame.Refused("too big"), Pelyr.frame("""{"type":"error","code":"bbox_limit_reached","message":"too big","id":"map","fatal":false}"""))
        assertEquals(Pelyr.Frame.Credits(listOf("A")), Pelyr.frame("""{"type":"welcome","sources":[{"id":"0","license":"NOASSERTION","source":"","attribution":""},{"id":"100","license":"x","source":"a","attribution":"A"}]}"""))
        assertNull(Pelyr.frame("""{"type":"heartbeat","sent":4}"""))
        val sent = Json.parseToJsonElement(Pelyr.subscribe(Box(59.0, 18.0, 66.0, 26.0))).jsonObject; assertEquals("""[{"west":18.0,"south":59.0,"east":26.0,"north":66.0}]""", sent["bbox"].toString())
    }

    @Test fun `all ships of an area`() {
        val body = """{"generated_at":"2026-12-27T16:45:30Z","count":4,"truncated":false,"vessels":[
            {"mmsi":353136000,"position":{"lat":20.5,"lon":38.25,"sog":14.2,"cog":330.1,"heading":331,"nav_status":0,"rot":null,"msg_type":1,"ts":"2026-12-27T16:45:10Z","license":"100","flags":[]},"static":{"name":"EVER GIVEN","type":71,"imo":"9811000","callsign":"H3RC","dest":"SGSIN","draught":15.8,"length":400,"beam":59,"ts":"2026-12-27T16:40:00Z","license":"1"}},
            {"mmsi":636026627,"position":{"lat":21.0,"lon":38.0,"sog":null,"cog":null,"heading":null,"nav_status":null,"ts":"2026-12-27T15:00:00Z","license":"1"}},
            {"mmsi":2320717,"position":{"lat":21.0,"lon":38.0,"ts":"2026-12-27T16:45:00Z"}}, {"mmsi":636026628,"position":null}]}"""
        val (a, b) = Pelyr.area(body).also { assertEquals(2, it.size, "no shore station, and nothing without a place") }
        assertEquals("EVER GIVEN", a.name); assertEquals(9811000, a.imo); assertEquals(71, a.type); assertEquals(LatLon(20.5, 38.25), a.pos); assertEquals(1798389910000, a.posMs); assertEquals(14.2, a.sog)
        assertNull(b.name); assertTrue(b.posMs < a.posMs); assertEquals(emptyList(), Pelyr.area("""{"vessels":[]}"""))
    }

    @Test fun `pelyr area`() {
        assertEquals(12_364.0, Pelyr.km2(Box(-.5, 0.0, .5, 1.0)), 5.0)
        val big = Pelyr.fit(Box(-15.0, 170.0, 15.0, -160.0)); assertTrue(Pelyr.km2(big) <= Pelyr.AREA_KM2); assertTrue(Pelyr.km2(big) > 2_000_000); assertTrue(LatLon(0.0, -175.0) in big)
        Box(50.0, 0.0, 52.0, 3.0).let { assertEquals(it, Pelyr.fit(it)) }
    }

    @Test fun vesselApi() {
        assertEquals(Vessel(636026627, name = "EVER GIVEN", imo = 9811000, callsign = "A8AB9"), VesselApi.vessel("""{"vessel":{"mmsi":636026627,"imo":9811000,"name":"EVER GIVEN","call_sign":"A8AB9","teu":20124}}"""))
        assertNull(VesselApi.vessel("""{"vessel":{"imo":9811000,"name":"EVER GIVEN"}}"""))
    }

    private val asked = ArrayList<String>()
    private fun register(name: String, vararg mmsi: Int, usable: Boolean = true, fails: Boolean = false) = object : ImoRegister {
        override val label = name; override val usable = usable
        override suspend fun find(imo: Int): List<Vessel> { asked += name; if (fails) throw FeedException("busy", 429); return mmsi.map { Vessel(it, name = "FROM $name") } }
    }
    private fun resolver(vararg r: ImoRegister, seen: Vessel? = null, sent: Map<Int, Int?> = emptyMap()) = ImoResolver({ seen }, r.toList()) { m -> if (m in sent) Vessel(m, imo = sent[m]) else null }
    private val A = 353136000; private val B = 636026627; private val imo = 9811000

    @Test fun `a ship seen before costs no question`() = runTest {
        assertEquals(ImoAnswer.Found(Vessel(B, imo = imo), true, "ships seen before"), resolver(register("W", A), seen = Vessel(B, imo = imo)).find(imo)); assertEquals(emptyList(), asked)
    }

    @Test fun `the ship itself decides between an old and a new MMSI`() = runTest {
        val f = resolver(register("W", A, B), register("P", B), sent = mapOf(A to null, B to imo)).find(imo) as ImoAnswer.Found
        assertEquals(B, f.vessel.mmsi); assertTrue(f.confirmed); assertEquals(listOf("W"), asked)
    }

    @Test fun `an MMSI that now belongs to another ship is refused`() = runTest {
        val r = resolver(register("W", A), register("P", A), sent = mapOf(A to 9074729)).find(imo)
        assertEquals(ImoAnswer.Nothing(emptyList(), emptyList()), r)
    }

    @Test fun `two registers confirm each other, one alone doesn't`() = runTest {
        val two = resolver(register("W", A), register("P", A)).find(imo) as ImoAnswer.Found; assertTrue(two.confirmed); assertEquals("W and P", two.by); assertTrue(two.vessel.imoSure)
        val one = resolver(register("W", A), register("P")).find(imo) as ImoAnswer.Found; assertFalse(one.confirmed); assertEquals(imo, one.vessel.imo); assertFalse(one.vessel.imoSure)
    }

    @Test fun `failures and missing keys are told`() = runTest {
        val n = resolver(register("W", fails = true), register("P", A, usable = false), register("V")).find(imo) as ImoAnswer.Nothing
        assertEquals(listOf("W"), n.failed.map { it.first }); assertEquals(listOf("P"), n.unused); assertEquals(listOf("W", "V"), asked)
    }

    @Test fun `an unconfirmed number never replaces a sent one`() {
        val sent = Vessel(A, imo = imo); val guess = Vessel(A, imo = 9074729, imoSure = false)
        assertEquals(imo, sent.with(guess).imo); assertEquals(imo, guess.with(sent).imo); assertTrue(guess.with(sent).imoSure); assertFalse(Vessel(A).with(guess).imoSure); assertTrue(sent.with(Vessel(A)).imoSure)
    }

    @Test fun `ships as map features`() {
        val f = Json.parseToJsonElement(ShipGeoJson.of(listOf(Vessel(A, LatLon(1.5, -2.5), 1, heading = 90, name = "A \"B\" \\ C", type = 80), Vessel(B)))).jsonObject["features"]!!.jsonArray
        val p = f.single().jsonObject["properties"]!!.jsonObject; assertEquals("A \"B\" \\ C", p["n"]!!.jsonPrimitive.content); assertEquals(A, p["m"]!!.jsonPrimitive.int); assertEquals(90, p["r"]!!.jsonPrimitive.int)
        assertEquals(listOf(-2.5, 1.5), f.single().jsonObject["geometry"]!!.jsonObject["coordinates"]!!.jsonArray.map { it.jsonPrimitive.double })
    }
}
