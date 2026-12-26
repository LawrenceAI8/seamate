package app.seamate.ui.map

import android.util.Log
import app.seamate.data.Online
import app.seamate.map.*
import app.seamate.ui.theme.*
import kotlinx.coroutines.*
import okhttp3.*
import org.maplibre.android.maps.*
import org.maplibre.android.style.layers.TransitionOptions

/**
 * Loads the map background and connects the app's layers to it. When the background can't be loaded, ships are still shown
 * on a plain one, and the real background follows as soon as it is reachable. [connect] returns what undoes it.
 */
class MapHost(private val scope: CoroutineScope, view: MapView, private val map: MapLibreMap, private val online: Online, private val http: OkHttpClient,
              private val failed: (Boolean) -> Unit, private val connect: (Style, SeaColors) -> () -> Unit) {
    private var disconnect: (() -> Unit)? = null
    private var night: Boolean? = null
    private var waiting = false
    private var retry: Job? = null

    init {
        view.addOnDidFailLoadingMapListener { why ->
            Log.w("SeaMateMap", "background failed: $why")
            // Changing the style inside this callback isn't allowed, so it is done right after.
            if (waiting) scope.launch { if (waiting) plain() }
        }
    }

    fun show(night: Boolean) { if (this.night != night) { this.night = night; load() } }
    fun close() { retry?.cancel(); drop() }

    private fun address() = "https://tiles.openfreemap.org/styles/" + if (night == true) "dark" else "positron"

    private fun load() {
        retry?.cancel(); drop(); waiting = true
        val wanted = night
        map.setStyle(Style.Builder().fromUri(address())) { if (wanted == night) { waiting = false; retry?.cancel(); failed(false); attach(it, tint = true) } }
        // Without a connection the map library waits silently instead of reporting a failure.
        retry = scope.launch { delay(if (online.now.value) 12_000 else 3_000); if (waiting) plain() }
    }

    private fun plain() {
        retry?.cancel(); waiting = false; drop(); failed(true)
        map.setStyle(Style.Builder().fromJson("""{"version":8,"glyphs":"https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf","sources":{},"layers":[{"id":"background","type":"background","paint":{"background-color":"${colours().ink.hex}"}}]}""")) { attach(it, tint = false) }
        retry = scope.launch {
            while (true) {
                online.pause(30_000)
                val there = withContext(Dispatchers.IO) { runCatching { http.newCall(Request.Builder().url(address()).build()).execute().use { it.isSuccessful } }.getOrDefault(false) }
                if (there) { load(); break }
            }
        }
    }

    private fun colours() = if (night == true) Night else Day
    private fun drop() { disconnect?.invoke(); disconnect = null }
    private fun attach(style: Style, tint: Boolean) {
        drop()
        // By default the map library fades symbols after every change, drawing dozens of frames each time a ship moves.
        style.transition = TransitionOptions(300, 0, false)
        if (tint) MapTint.apply(style, night == true)
        disconnect = connect(style, colours())
    }
}
