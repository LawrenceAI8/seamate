package app.seamate.ui.near

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.compose.*
import app.seamate.core.geo.*
import app.seamate.core.map.*
import app.seamate.core.ship.*
import app.seamate.core.source.FeedException
import app.seamate.data.*
import app.seamate.ui.*
import app.seamate.ui.map.*
import app.seamate.ui.theme.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import javax.inject.Inject

/** [ships] is null until there is an answer. [remembered]: the service didn't answer, so these are from the phone's memory. */
data class NearState(val ships: List<NearShip>? = null, val radius: Int = CLOSE, val remembered: Boolean = false, val offline: Boolean = false)
/** Sea miles: 50 and 200 kilometres. */
private const val CLOSE = 27
private const val WIDE = 108

@HiltViewModel
class NearViewModel @Inject constructor(private val ships: Ships, private val online: Online) : ViewModel() {
    val state = MutableStateFlow(NearState())

    /** Asks again every minute, and after [me] moved by a good part of a mile. Runs until cancelled. */
    suspend fun follow(me: Flow<Me>) = me.map { it.pos }.distinctUntilChanged { a, b -> Geo.distanceNm(a, b) < .3 }.collectLatest { at ->
        while (true) {
            state.value = try {
                val close = Nearby.list(at, ships.around(Nearby.box(at, CLOSE.toDouble())), CLOSE.toDouble())
                if (close.size >= 5) NearState(close) else NearState(Nearby.list(at, ships.around(Nearby.box(at, WIDE.toDouble())), WIDE.toDouble()), WIDE)
            } catch (e: FeedException) { NearState(Nearby.list(at, ships.rememberedAround(Nearby.box(at, WIDE.toDouble())), WIDE.toDouble()), WIDE, true, !online.now.value) }
            delay(60_000)
        }
    }
}

@Composable
fun NearScreen(map: MapViewModel, vm: NearViewModel, onBack: () -> Unit, onShip: (Vessel) -> Unit) {
    val me by map.me.collectAsStateWithLifecycle(); val s by vm.state.collectAsStateWithLifecycle(); val notice by map.notice.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(map.locationAllowed) }
    val ask = rememberLocationAccess(map) { allowed = true }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(allowed) { if (allowed) owner.repeatOnLifecycle(Lifecycle.State.STARTED) { map.watch(); vm.follow(map.me.filterNotNull()) } }
    LifecycleResumeEffect(Unit) { allowed = map.locationAllowed; onPauseOrDispose {} } // The user may come back from the phone's settings.
    NearContent(allowed, me != null, s, notice, onBack, ask, onShip)
}

@Composable
fun NearContent(allowed: Boolean, located: Boolean, s: NearState, notice: String?, onBack: () -> Unit, onAllow: () -> Unit, onShip: (Vessel) -> Unit) {
    val c = LocalSea.current; val now = rememberNow(); val ships = s.ships; val units = LocalUnits.current; val radius = Measure.distance(s.radius.toDouble(), units)
    Page("Ships near me", onBack) {
        when {
            !allowed -> Say("SeaMate needs your location for this list", notice ?: "It compares your position with the ships on this phone. Without it, you can still find ships on the map and by search.") { Button(onAllow, Modifier.padding(top = 6.dp)) { Text("Use my location") } }
            !located -> Say("Looking for your position", "It works best with a clear view of the sky. If nothing happens, check that location is switched on.") { LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp), trackColor = c.ink) }
            ships == null -> Say("Loading ships", null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp), trackColor = c.ink) }
            ships.isEmpty() -> Say("No ships within $radius", if (s.remembered) "The ship service can't be reached, and your phone remembers none here." else "No receiver has heard a ship here in the last 30 minutes. Receivers stand on the shore, so inland and far out at sea there are often none.")
            else -> LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Text(if (s.remembered) (if (s.offline) "Offline. " else "The ship service can't be reached. ") + "Your phone remembers these ships, and they may have moved." else "The nearest ${if (ships.size == 100) "100 ships" else "ships"} within $radius",
                        Modifier.padding(20.dp, 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.body, color = if (s.remembered) c.alert else c.muted)
                }
                items(ships, key = { it.vessel.mmsi }) { n -> ShipRow(n.vessel, "${Measure.distance(n.nm, units)} ${Geo.compass(n.bearing)}\n${Ago.of(n.vessel.posMs, now)}", Modifier.clickable { onShip(n.vessel) }) }
            }
        }
    }
}

@Composable
private fun Say(title: String, text: String?, more: @Composable () -> Unit = {}) = Column(Modifier.padding(20.dp, 12.dp).widthIn(max = 560.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(6.dp)) {
    Text(title, style = Type.value); text?.let { Text(it, style = Type.body, color = LocalSea.current.muted) }; more()
}
