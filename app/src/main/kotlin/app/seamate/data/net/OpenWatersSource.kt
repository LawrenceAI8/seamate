package app.seamate.data.net

import app.seamate.core.geo.Box
import app.seamate.core.ship.*
import app.seamate.core.source.*
import app.seamate.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import okhttp3.*
import retrofit2.http.*
import retrofit2.http.Query
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.*

interface OpenWatersApi {
    @GET("v1/vessels?max_age=30m") suspend fun area(@Query("bbox") bbox: String): retrofit2.Response<OpenWaters.Collection>
    @GET("v1/vessels") suspend fun search(@Query("q") text: String): retrofit2.Response<OpenWaters.Collection>
    @GET("v1/vessels/{mmsi}") suspend fun vessel(@Path("mmsi") mmsi: String): retrofit2.Response<OpenWaters.Feature>
    @GET("v1/vessels/{mmsi}/track") suspend fun track(@Path("mmsi") mmsi: String): retrofit2.Response<OpenWaters.Track>
}

/** Open Waters AIS: positions worldwide from shore receivers. Reading works without a token; a free one raises the limits. */
@Singleton
class OpenWatersSource @Inject constructor(private val api: OpenWatersApi, http: OkHttpClient, private val keys: KeyVault) : VesselDataSource {
    override val name = "Open Waters"
    private val sockets = http.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).pingInterval(20, TimeUnit.SECONDS).build()

    override fun capabilities() = Capabilities(if (keys.has(Service.OPEN_WATERS)) 400.0 else 100.0)

    override suspend fun snapshot(box: Box): List<Vessel> = coroutineScope {
        box.split().map { b -> async { ask { api.area("%.4f,%.4f,%.4f,%.4f".format(Locale.ROOT, b.south, b.west, b.north, b.east)) } } }.awaitAll()
            .flatMap { c -> withContext(Dispatchers.Default) { c?.features.orEmpty().mapNotNull(OpenWaters::vessel) } }
    }

    override fun stream(boxes: Flow<Box>): Flow<FeedEvent> = callbackFlow {
        val socket = sockets.newWebSocket(Request.Builder().url("$BASE/v1/stream").build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                trySend(FeedEvent.Connected)
                launch { boxes.collect { webSocket.send(OpenWaters.subscribe(it.split())) } }
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                // One odd message must not end the stream.
                val heard = runCatching { OpenWaters.event(text) ?: OpenWaters.error(text)?.let { close(FeedException(it)); null } }.getOrNull()
                if (heard != null) trySend(FeedEvent.Heard(heard))
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null); close(FeedException("closed: $code $reason")) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { close(FeedException("connection lost", response?.code ?: 0, retryAfter(response?.header("Retry-After")), t)) }
        })
        awaitClose { socket.cancel() }
    }.buffer(4_000, BufferOverflow.DROP_OLDEST)

    override suspend fun vessel(mmsi: Int) = ask { api.vessel(nine(mmsi)) }?.let(OpenWaters::details)
    override suspend fun track(mmsi: Int) = ask { api.track(nine(mmsi)) }?.let(OpenWaters::track).orEmpty()
    override suspend fun search(text: String) = ask { api.search(text) }?.features.orEmpty().mapNotNull(OpenWaters::vessel)

    private fun nine(mmsi: Int) = "%09d".format(Locale.ROOT, mmsi)

    companion object {
        const val BASE = "https://ais.openwaters.io"
        /** Ready-made map tiles of every ship heard in the last half hour. They have no area limit. */
        const val WORLD_TILES = "$BASE/v1/vessels/tiles.json?kind=vessel&max_age=30m"
    }
}
