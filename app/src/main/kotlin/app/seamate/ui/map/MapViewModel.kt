package app.seamate.ui.map

import androidx.lifecycle.*
import app.seamate.core.geo.*
import app.seamate.core.ship.*
import app.seamate.core.source.FeedException
import app.seamate.data.*
import app.seamate.ui.ship.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import okhttp3.OkHttpClient
import javax.inject.Inject

/** Where the map should move. Without [zoom] it keeps at least a close view. */
data class Move(val pos: LatLon, val zoom: Double? = null)

@HiltViewModel
class MapViewModel @Inject constructor(val settings: Settings, val online: Online, val http: OkHttpClient, val feed: LiveFeed, val lists: Lists, private val ships: Ships, private val locator: Locator) : ViewModel() {
    val me = MutableStateFlow<Me?>(null)
    val notice = MutableStateFlow<String?>(null)
    /** True while the map background is missing and only the app's own layers are drawn. */
    val mapFailed = MutableStateFlow(false)
    val goTo = Channel<Move>(Channel.CONFLATED)
    /** The part of the world on the map. */
    val view = MutableStateFlow<Box?>(null)
    /** Number of ships in view. With the world tiles, which can't be counted, only those from the second service, or null. */
    val count = MutableStateFlow<Int?>(null)
    val chosen = MutableStateFlow<Vessel?>(null)
    /** True while no service answers and the map shows the ships this phone remembers, of any age. */
    val fromMemory: StateFlow<Boolean> = combine(online.now, feed.state) { on, s -> !on || s.trouble == Trouble.UNREACHABLE && s.live.isEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, !online.now.value)
    /** When the newest of those ships was heard. */
    val newestMs = MutableStateFlow(0L)
    suspend fun remembered(box: Box): List<Vessel> = ships.rememberedAround(box)
    /** Everything about the chosen ship, once its card was pulled up. */
    val details = MutableStateFlow<DetailsState?>(null)
    private var loading: Job? = null
    /** What became of the chosen ship's track. */
    val trackNote = MutableStateFlow<String?>(null)
    /** Where the chosen ship was during the last 24 hours. */
    val track = MutableStateFlow<List<TrackPoint>>(emptyList())
    private var locating: Job? = null
    private var centreNext = false

    init {
        viewModelScope.launch { chosen.map { it?.mmsi }.distinctUntilChanged().collectLatest { if (it != null) ships.news(it).collect { new -> chosen.update { c -> if (c?.mmsi == new.mmsi) c.with(new) else c } } } }
        viewModelScope.launch { chosen.map { it?.mmsi }.distinctUntilChanged().collectLatest { track.value = emptyList(); trackNote.value = null; if (it != null) follow(it) } }
    }

    private suspend fun follow(mmsi: Int) = coroutineScope {
        launch { chosen.collect { v -> if (v?.mmsi == mmsi) v.pos?.let { p -> if (track.value.isNotEmpty() && v.posMs > track.value.last().ms) { track.update { it + TrackPoint(p, v.posMs) }; ships.saveTrack(mmsi, TrackPoint(p, v.posMs)) } } } }
        trackNote.value = "Loading its track"
        val points = try { ships.track(mmsi) } catch (e: FeedException) { trackNote.value = "Its track can't be loaded right now"; return@coroutineScope }
        // The track may end before the last known position.
        val now = chosen.value?.takeIf { it.mmsi == mmsi && it.pos != null && it.posMs > (points.lastOrNull()?.ms ?: 0) }?.let { TrackPoint(it.pos!!, it.posMs) }
        track.value = points + listOfNotNull(now)
        trackNote.value = if (track.value.size < 2) "No track is known for the last 24 hours" else "The line is its track of the last 24 hours"
    }

    fun look(box: Box) { view.value = box; feed.look(box) }
    fun choose(mmsi: Int?) {
        chosen.value = mmsi?.let { feed.fleet[it] ?: Vessel(it) }
        if (mmsi == null) return
        viewModelScope.launch {
            ships.known(mmsi)?.let(::add)
            // The world tiles and the position reports leave out much of what the service knows.
            if (chosen.value?.let { it.mmsi == mmsi && (it.pos == null || it.name == null) } == true) try { ships.details(mmsi)?.let { add(it.vessel) } } catch (e: FeedException) { /* The sheet shows what is known. */ }
        }
    }
    /** Asks for each ship once, when its card is pulled up, or again after a failure. */
    fun loadDetails() {
        val v = chosen.value ?: return
        details.value.let { if (it?.vessel?.mmsi == v.mmsi && !it.failed) return }
        loading?.cancel(); details.value = DetailsState(v)
        loading = viewModelScope.launch {
            // What the services know better also belongs on the short card.
            launch { details.filterNotNull().map { it.vessel }.distinctUntilChanged().collect(::add) }.let { ships.load(v.mmsi, details); it.cancel() }
        }
    }
    private fun add(v: Vessel) = chosen.update { c -> if (c?.mmsi == v.mmsi) v.with(c) else c }

    /** Chooses a ship and brings it into view. */
    fun show(v: Vessel) { choose(v.mmsi); add(v); v.pos?.let { goTo.trySend(Move(it, 12.0)) } }

    val locationAllowed get() = locator.allowed

    /** Starts showing the user's position and moves the map there once it is known. */
    fun locate() {
        if (!locator.switchedOn) { notice.value = "Location is switched off on this phone. Switch it on in the quick settings, then try again."; return }
        me.value?.let { goTo.trySend(Move(it.pos)) } ?: run { centreNext = true }
        watch()
        viewModelScope.launch { delay(15_000); if (centreNext && me.value == null) { centreNext = false; notice.value = "Your position isn't known yet. It works best with a clear view of the sky." } }
    }

    /** Follows the position while the map is in view, if the user already allowed it. */
    fun watch() {
        if (locating?.isActive == true || !locator.allowed) return
        locating = viewModelScope.launch { locator.follow().collect { me.value = it; if (centreNext) { centreNext = false; goTo.trySend(Move(it.pos)) } } }
    }
    fun rest() { locating?.cancel(); locating = null }
}
