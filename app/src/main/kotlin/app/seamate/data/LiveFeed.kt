package app.seamate.data

import android.util.Log
import app.seamate.core.geo.Box
import app.seamate.core.ship.Vessel
import app.seamate.core.source.*
import app.seamate.data.net.PelyrStream
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.*

enum class Trouble { UNREACHABLE, BUSY, /** The user's own key is refused. */ KEY }

/** What the second service adds. [asking]: there is no answer yet for the area on the map. */
data class SecondState(val asking: Boolean = true, val trouble: Trouble? = null)

/** [world]: the map shows ready-made tiles, because the area is too large for live data. [wide]: ships from the second service are added to them. */
data class FeedState(val world: Boolean = false, val wide: Boolean = false, val second: SecondState? = null, val loading: Boolean = true, /** Names of the streams that are open. */ val live: Set<String> = emptySet(), val trouble: Trouble? = null, val updatedMs: Long = 0)

/** Keeps [fleet] current for the part of the world on the map: a full answer for every new area, and a live stream in between. */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@Singleton
class LiveFeed @Inject constructor(source: VesselDataSource, second: AreaSource, private val pelyr: PelyrStream, private val online: Online, private val keys: KeyVault, private val store: ShipStore) {
    @Volatile var source: VesselDataSource = source
    @Volatile var second: AreaSource = second
    /** The ships that the second service knows. The main one may know them as well. */
    val fromSecond: MutableSet<Int> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    val fleet = LiveFleet()
    private val visible = MutableStateFlow<Box?>(null)
    val state = MutableStateFlow(FeedState())
    /** Joined reports, as they arrive, for whoever wants to store them. */
    val heard = MutableSharedFlow<List<Vessel>>(extraBufferCapacity = 64)

    private class Fetched(val box: Box, val atMs: Long, val ships: Int, /** What the map showed. */ val watch: Box? = null)
    @Volatile private var fetched: Fetched? = null
    @Volatile private var fetchedSecond: Fetched? = null
    /** Set once the second service has refused an area for its size. */
    @Volatile private var secondSmaller = false
    @Volatile private var nextRequestMs = 0L
    /** Until when a service asked to be left alone. It outlives every change of the map, because services lock out apps that ignore it. */
    private val quietUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private fun quietMs(what: String) = (quietUntil[what] ?: 0) - System.currentTimeMillis()
    private fun note(what: String, e: FeedException) { if (e.status == 429 || e.retryAfterMs != null) quietUntil[what] = System.currentTimeMillis() + (e.retryAfterMs ?: 60_000) }

    /** All ships in [box]. Every question for an area goes through here, so that the limits hold for all of them together. */
    suspend fun snapshot(box: Box): List<Vessel> {
        quietMs(AREAS).let { if (it > 0) throw FeedException("asked to wait", 429, it) }
        nextRequestMs = System.currentTimeMillis() + 3_600L * box.split().size // At most 20 a minute are allowed.
        return try { source.snapshot(box) } catch (e: FeedException) { note(AREAS, e); throw e }
    }

    fun look(box: Box) { visible.value = box }

    /** Works until cancelled. Meant to run only while the map can be seen. */
    suspend fun run() = withContext(Dispatchers.Default) {
        launch { store.keep(heard) }
        val plans = combine(visible.filterNotNull().debounce(500), keys.stored) { box, _ -> AreaPlanner.plan(box, source.capabilities().areaCap, if (second.usable) second.areaKm2 else 0.0) }.stateIn(this)
        val areas = plans.filterIsInstance<Plan.Live>().map { it.watch }
        launch { plans.map { (it !is Plan.Live) to (it is Plan.Wide) }.distinctUntilChanged().collect { (w, wide) -> state.update { it.copy(world = w, wide = wide, loading = !w && fetched == null, trouble = if (w) null else it.trouble) } } }
        launch { plans.collectLatest { if (it is Plan.Live) keepFetching(it) } }
        launch { combine(plans, keys.stored) { p, k -> (p is Plan.Live) to (Service.OPEN_WATERS in k) }.distinctUntilChanged().collectLatest { (on, _) -> if (on) keepListening(source, areas) } }
        // The second stream has other stations, and goes on when the first service is down. Positions of the same ship are joined, the newest wins.
        val wide = plans.mapNotNull { it.watch }
        launch { combine(plans, keys.stored) { p, k -> p.watch != null && Service.PELYR in k }.distinctUntilChanged().collectLatest { if (it) keepListening(pelyr, wide) } }
        // Its stream tells only of ships that send something new, so all others in the area are asked for.
        val all = this
        launch { combine(plans, keys.stored) { p, _ -> p.watch?.takeIf { second.usable } }.distinctUntilChanged().collectLatest { if (it != null) keepAsking(it, all) else state.update { s -> s.copy(second = null) } } }
        launch { while (true) { delay(30_000); if (online.now.value) fleet.expire(System.currentTimeMillis()) } }
    }

    private suspend fun keepFetching(plan: Plan.Live) {
        val backoff = Backoff(3_000)
        while (true) {
            online.wait()
            val now = System.currentTimeMillis()
            val have = fetched?.takeIf { plan.watch in it.box }
            val due = maxOf(have?.let { it.atMs + AreaPlanner.refreshMs(it.ships) } ?: 0, nextRequestMs)
            if (due > now) { delay(due - now); continue }
            if (have == null) state.update { it.copy(loading = true) }
            try {
                val ships = snapshot(plan.fetch)
                tell(fleet.hear(ships)); fetched = Fetched(plan.fetch, now, ships.size); backoff.reset()
                state.update { it.copy(loading = false, trouble = null, updatedMs = now) }
                Log.i(TAG, "area ${"%.1f".format(plan.fetch.area)} sq deg: ${ships.size} ships in ${System.currentTimeMillis() - now} ms")
            } catch (e: FeedException) {
                Log.w(TAG, "area failed: ${e.message}")
                state.update { it.copy(loading = false, trouble = when { e.status == 429 -> Trouble.BUSY; e.status == 401 && keys.has(Service.OPEN_WATERS) -> Trouble.KEY; else -> Trouble.UNREACHABLE }) }
                online.pause(backoff.next(e.retryAfterMs))
            }
        }
    }

    private suspend fun keepAsking(watch: Box, all: CoroutineScope) {
        val backoff = Backoff(60_000, 600_000)
        while (true) {
            online.wait()
            val have = fetchedSecond?.takeIf { watch in it.box || watch == it.watch }
            state.update { it.copy(second = SecondState(have == null, it.second?.trouble)) }
            val wait = maxOf(have?.let { it.atMs + SECOND_MS - System.currentTimeMillis() } ?: 0, quietMs(SECOND))
            if (wait > 0) { delay(wait); continue }
            second.ready()
            // Goes on when the map moves meanwhile: the question is already counted, and the ships are still welcome.
            val failure = all.async { try { askSecond(watch); null } catch (e: FeedException) { e } }.await()
            if (failure == null) { backoff.reset(); continue }
            Log.w(TAG, "${second.name}: area failed: ${failure.message}")
            if (failure.status in TOO_LARGE && !secondSmaller && Pelyr.km2(watch) > Pelyr.AREA_KM2) { secondSmaller = true; continue }
            // Two questions a minute are too few to repeat one for every change of the map.
            if (failure.status != 0) quietUntil[SECOND] = System.currentTimeMillis() + (failure.retryAfterMs ?: 60_000)
            state.update { it.copy(second = SecondState(false, when (failure.status) { 429 -> Trouble.BUSY; 401 -> Trouble.KEY; else -> Trouble.UNREACHABLE })) }
            online.pause(if (failure.status == 0) 15_000 else backoff.next(failure.retryAfterMs))
        }
    }

    private suspend fun askSecond(watch: Box) {
        // Some more than visible, so that a small move needs no new question.
        val whole = watch.scaled(kotlin.math.sqrt(second.areaKm2 / Pelyr.km2(watch)).coerceIn(1.0, 1.4)); val box = if (secondSmaller) Pelyr.fit(whole) else whole; val now = System.currentTimeMillis()
        val ships = box.split().flatMapIndexed { i, b -> if (i > 0) second.ready(); second.area(b) }
        val fresh = ships.filter { it.posMs > now - LiveFleet.STALE_MS }
        note(fresh); tell(fleet.hear(introduced(fresh))); fetchedSecond = Fetched(box, now, fresh.size, watch)
        state.update { it.copy(second = SecondState(false), updatedMs = now) }
        Log.i(TAG, "${second.name}: ${fresh.size} ships of ${ships.size} are recent, in ${System.currentTimeMillis() - now} ms")
    }

    private fun note(ships: List<Vessel>) { if (fromSecond.size > 50_000) fromSecond.clear(); ships.forEach { fromSecond += it.mmsi } }

    private suspend fun keepListening(from: VesselStream, boxes: Flow<Box>) = try {
        val backoff = Backoff()
        while (true) {
            online.wait()
            quietMs(from.name).let { if (it > 0) delay(it) }
            val batch = ArrayList<Vessel>()
            try {
                coroutineScope {
                    // Several reports a second are joined into one change of the map.
                    val flush = launch { while (true) { delay(500); val b = synchronized(batch) { batch.toList().also { batch.clear() } }; if (b.isNotEmpty()) { if (from === pelyr) note(b); tell(fleet.hear(introduced(b))); state.update { it.copy(updatedMs = System.currentTimeMillis()) } } } }
                    // A connection can die without a word. Even quiet areas have a report within a few minutes, or a new connection does no harm.
                    from.stream(boxes).timeout(kotlin.time.Duration.parse("4m")).collect { e ->
                        when (e) { FeedEvent.Connected -> { Log.i(TAG, "${from.name}: stream connected"); backoff.reset(); state.update { it.copy(live = it.live + from.name) } }; is FeedEvent.Heard -> synchronized(batch) { batch += e.vessel } }
                    }
                    flush.cancel()
                }
            } catch (e: TimeoutCancellationException) { Log.w(TAG, "${from.name}: stream silent")
            } catch (e: FeedException) { note(from.name, e); state.update { it.copy(live = it.live - from.name) }; Log.w(TAG, "${from.name}: stream ended: ${e.message}"); online.pause(if (e.status == 401 || e.status == 403) 600_000 else backoff.next(e.retryAfterMs)) }
            state.update { it.copy(live = it.live - from.name) }
        }
    } finally { state.update { it.copy(live = it.live - from.name) } }

    /** A position report has no name or type. For a ship that is new on the map, both may be known from another day. */
    private suspend fun introduced(reports: List<Vessel>): List<Vessel> {
        val new = reports.map { it.mmsi }.distinct().filter { fleet[it] == null }
        if (new.isEmpty()) return reports
        val known = store.known(new).associateBy { it.mmsi }
        return reports.map { r -> known[r.mmsi]?.takeIf { fleet[r.mmsi] == null }?.with(r) ?: r }
    }

    /** Takes in what another part of the app learned about a ship. Returns everything known about it. */
    fun learn(v: Vessel): Vessel {
        val joined = if (v.pos != null && v.posMs > System.currentTimeMillis() - LiveFleet.STALE_MS) fleet.hear(listOf(v)).single() else fleet[v.mmsi]?.with(v) ?: v
        tell(listOf(joined)); return joined
    }

    private fun tell(ships: List<Vessel>) { if (ships.isNotEmpty()) heard.tryEmit(ships) }

    private companion object { const val TAG = "SeaMateFeed"; const val AREAS = "areas"; const val SECOND = "second"; const val SECOND_MS = 60_000L; val TOO_LARGE = setOf(400, 403, 413, 422) }
}
