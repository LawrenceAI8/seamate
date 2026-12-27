package app.seamate

import app.seamate.core.geo.*
import app.seamate.core.source.*
import app.seamate.data.net.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import mockwebserver3.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlin.test.*

/** The app's own requests against a local server that answers like the real ones. */
class NetTest {
    private val server = MockWebServer().apply { start() }
    @AfterTest fun stop() = server.close()
    // Sends every request to the local server, whatever its address.
    private val http = OkHttpClient.Builder().addInterceptor { c -> c.proceed(c.request().newBuilder().url(c.request().url.newBuilder().scheme("http").host(server.hostName).port(server.port).build()).header("X-Host", c.request().url.host).build()) }.build()
    private val retrofit = Retrofit.Builder().baseUrl("https://ais.openwaters.io/").client(http).addConverterFactory(OpenWaters.json.asConverterFactory("application/json".toMediaType())).build()
    private val api = retrofit.create(OpenWatersApi::class.java)
    private fun answer(code: Int = 200, body: String = "", vararg headers: Pair<String, String>) = server.enqueue(MockResponse.Builder().code(code).body(body).apply { headers.forEach { (k, v) -> setHeader(k, v) } }.build())
    private fun ship(mmsi: Int, name: String, imo: Int) = """{"type":"Feature","geometry":{"type":"Point","coordinates":[4.1,51.9]},"properties":{"mmsi":$mmsi,"kind":"vessel","name":"$name","imo":$imo,"seen":"2026-12-26T14:34:34Z"}}"""

    @Test fun `limits and refusals are told apart`() = runBlocking {
        answer(429, "slow down", "Retry-After" to "7"); answer(404); answer(500); answer(200, "<html>")
        assertFailsWith<FeedException> { ask { api.vessel("1") } }.let { assertEquals(429, it.status); assertEquals(7_000, it.retryAfterMs) }
        assertNull(ask { api.vessel("1") }); assertEquals(500, assertFailsWith<FeedException> { ask { api.vessel("1") } }.status); assertFailsWith<FeedException> { ask { api.vessel("1") } }
        server.close(); assertEquals(0, assertFailsWith<FeedException> { ask { api.vessel("1") } }.status)
    }

    private fun wikidata(vararg found: app.seamate.core.ship.Vessel) = WikidataRegister(retrofit.create(RegistersApi::class.java), object : VesselDataSource {
        override val name = "test"; override fun capabilities() = Capabilities(100.0); override suspend fun snapshot(box: Box) = emptyList<app.seamate.core.ship.Vessel>(); override fun stream(boxes: Flow<Box>) = emptyFlow<FeedEvent>()
        override suspend fun vessel(mmsi: Int) = null; override suspend fun track(mmsi: Int) = emptyList<app.seamate.core.ship.TrackPoint>(); override suspend fun search(text: String) = found.toList()
    })

    @Test fun `a register without an MMSI still leads to the ship by its name`() = runBlocking {
        answer(200, """{"results":{"bindings":[{"shipLabel":{"value":"Vox Amalia"}}]}}""")
        val found = wikidata(app.seamate.core.ship.Vessel(244050240, name = "VOX AMALIA", imo = 9768588), app.seamate.core.ship.Vessel(1, name = "VOX AMALIA", imo = 9074729)).run { find(9768588).also { assertEquals(it, find(9768588)) } }
        assertEquals(listOf(244050240), found.map { it.mmsi }); assertEquals(1, server.requestCount, "the second search must not ask again")
        val r = server.takeRequest(); assertEquals("query.wikidata.org", r.headers["X-Host"]); assertTrue(r.url.queryParameter("query")!!.contains("\"9768588\""))
    }

    @Test fun `the question for an area`() = runBlocking {
        answer(200, """{"vessels":[]}"""); retrofit.create(RegistersApi::class.java).pelyrArea("32.0000,12.0000,44.0000,30.0000")
        val r = server.takeRequest(); assertEquals("api.pelyr.com", r.headers["X-Host"]); assertEquals("/v1/vessels", r.url.encodedPath); assertEquals("32.0000,12.0000,44.0000,30.0000", r.url.queryParameter("bbox")); assertEquals("1000", r.url.queryParameter("max"))
    }

    @Test fun `an unreadable answer is a failure of the service`() { runBlocking { answer(200, "<html>"); assertFailsWith<FeedException> { wikidata().find(9768588) } } }

    @Test fun `a key is refused, accepted or can't be checked`() = runBlocking {
        val c = KeyChecker(retrofit.create(RegistersApi::class.java)); answer(401); answer(404); answer(503)
        assertEquals(listOf(KeyCheck.REFUSED, KeyCheck.WORKS, KeyCheck.UNKNOWN), List(3) { c.check(app.seamate.data.Service.VESSEL_API, "test") })
        server.takeRequest().let { assertEquals("Bearer test", it.headers["Authorization"]); assertFalse(it.url.toString().contains("test"), "a key must never be part of an address") }
    }

    @Test fun `the second stream`() = runBlocking {
        val sent = kotlinx.coroutines.CompletableDeferred<String>()
        server.enqueue(MockResponse.Builder().webSocketUpgrade(object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send("""{"type":"welcome","sources":[{"id":"100","license":"x","source":"a","attribution":"Station A"}]}""") }
            override fun onMessage(webSocket: WebSocket, text: String) { sent.complete(text); webSocket.send("not json"); webSocket.send("""{"type":"position","id":"9","license":"100","data":{"mmsi":230123456,"msg_type":1,"lat":60.1,"lon":24.9,"sog":12.3,"cog":45.6,"heading":47,"rx_ts":"2026-12-26T16:45:10Z"}}"""); webSocket.close(4011, "key_revoked") }
        }).build())
        val heard = ArrayList<FeedEvent>(); val s = PelyrStream(http)
        val end = assertFailsWith<FeedException> { s.stream(flowOf(Box(59.0, 18.0, 61.0, 26.0))).collect { heard += it } }
        assertEquals(401, end.status); assertEquals(2, heard.size); assertEquals(230123456, (heard[1] as FeedEvent.Heard).vessel.mmsi); assertTrue(sent.await().contains("\"west\":18.0")); assertEquals(listOf("Station A"), s.credits.value)
    }
}
