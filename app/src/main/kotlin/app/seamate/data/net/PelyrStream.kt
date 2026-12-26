package app.seamate.data.net

import app.seamate.core.geo.Box
import app.seamate.core.source.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import okhttp3.*
import java.util.concurrent.TimeUnit
import javax.inject.*

/** The second live stream, for users with a free Pelyr key. It carries positions only. */
@Singleton
class PelyrStream @Inject constructor(http: OkHttpClient) : VesselStream {
    override val name = "Pelyr"
    /** The stations' own credit lines, which the service sends with every connection. */
    val credits = MutableStateFlow<List<String>>(emptyList())
    private val sockets = http.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).build()

    override fun stream(boxes: Flow<Box>): Flow<FeedEvent> = callbackFlow {
        val socket = sockets.newWebSocket(Request.Builder().url("wss://stream.pelyr.com/v1/stream").build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                trySend(FeedEvent.Connected)
                // Only one change of area every 5 seconds is allowed. The newest one counts.
                launch { boxes.conflate().collect { webSocket.send(Pelyr.subscribe(Pelyr.fit(it))); kotlinx.coroutines.delay(5_200) } }
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                when (val f = runCatching { Pelyr.frame(text) }.getOrNull()) {
                    is Pelyr.Frame.Position -> trySend(FeedEvent.Heard(f.vessel))
                    is Pelyr.Frame.Credits -> credits.value = f.texts
                    is Pelyr.Frame.Refused -> close(FeedException(f.message, retryAfterMs = 30_000))
                    null -> {}
                }
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                // 4002 and 4011: the key no longer works. 4012: a restart, after which clients should come back spread over half a minute.
                close(FeedException("closed: $code $reason", if (code == 4002 || code == 4011) 401 else 0, if (code == 4012) (5_000L..30_000L).random() else null))
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { close(FeedException("connection lost", response?.code ?: 0, retryAfter(response?.header("Retry-After")), t)) }
        })
        awaitClose { socket.cancel() }
    }.buffer(4_000, BufferOverflow.DROP_OLDEST)
}
