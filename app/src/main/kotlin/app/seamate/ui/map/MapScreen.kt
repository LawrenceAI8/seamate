package app.seamate.ui.map

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seamate.core.ship.*
import app.seamate.data.*
import app.seamate.ui.*
import app.seamate.ui.ship.*
import app.seamate.ui.theme.*
import kotlinx.coroutines.delay

/** Everything that lies on top of the map. */
@Composable
fun MapScreen(vm: MapViewModel, onSearch: () -> Unit, onSettings: () -> Unit, onNear: () -> Unit) {
    val c = LocalSea.current
    val seamarks by vm.settings.seamarks.now.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val locate = rememberLocationAccess(vm) { vm.locate() }
    LaunchedEffect(notice) { if (notice != null) { delay(6_000); vm.notice.value = null } }
    val feed by vm.feed.state.collectAsStateWithLifecycle(); val count by vm.count.collectAsStateWithLifecycle()
    val hidden by vm.settings.hidden.collectAsStateWithLifecycle(); var types by rememberSaveable { mutableStateOf(false) }
    val sheet = remember { CardState() }; val bar = WindowInsets.safeDrawing
    if (types) ShipTypes(hidden, vm.settings::toggle, vm.settings::hide) { types = false }
    // The ship sheet reaches down to the edge of the screen and keeps its own distance from the system bar.
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            SearchBar(onSearch, onSettings)
            val memory by vm.fromMemory.collectAsStateWithLifecycle(); val here by vm.online.now.collectAsStateWithLifecycle(); val newest by vm.newestMs.collectAsStateWithLifecycle(); val noMap by vm.mapFailed.collectAsStateWithLifecycle()
            if (memory) MemoryBanner(!here, count, newest) else FeedStatus(feed, count, hidden.size)
            if (noMap && here) Pill("The map background can't be loaded. Trying again", true)
        }
        // The buttons rise with the ship card, but not further than its short form.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().offset { IntOffset(0, -maxOf(bar.getBottom(this), sheet.visible.coerceAtMost(sheet.peek.toFloat()).toInt())) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
                Box(Modifier.weight(1f)) { notice?.let { Surface(shape = RoundedCornerShape(16.dp), color = c.raised, contentColor = c.text, shadowElevation = 4.dp) { Text(it, Modifier.padding(16.dp, 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.body) } } }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundButton(Icons.Near, "Ships near me", onClick = onNear)
                    RoundButton(Icons.Types, if (hidden.isEmpty()) "Ship types and symbols" else "Ship types and symbols, ${hidden.size} hidden", on = hidden.isNotEmpty()) { types = true }
                    RoundButton(Icons.Buoy, if (seamarks) "Hide sea marks" else "Show sea marks", on = seamarks) { vm.settings.seamarks.set(!seamarks) }
                    RoundButton(Icons.Locate, "My location", onClick = locate)
                }
            }
        }
        ShipSheet(vm, sheet)
    }
}

@Composable
private fun SearchBar(onSearch: () -> Unit, onSettings: () -> Unit) {
    val c = LocalSea.current
    Surface(Modifier.padding(horizontal = 12.dp).widthIn(max = 560.dp).fillMaxWidth(), RoundedCornerShape(50), c.surface, c.text, shadowElevation = 4.dp) {
        Row(Modifier.height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "Search", onClick = onSearch).padding(start = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(Icons.Search, null, tint = c.muted); Text("Ship name, IMO or MMSI", style = Type.body, color = c.muted)
            }
            IconButton(onSettings, Modifier.padding(end = 4.dp)) { Icon(Icons.Settings, "Settings") }
        }
    }
}

@Composable
fun RoundButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, on: Boolean = false, onClick: () -> Unit) {
    val c = LocalSea.current
    FloatingActionButton(onClick, modifier.size(52.dp), CircleShape, if (on) c.accent else c.surface, if (on) c.onAccent else c.text) { Icon(icon, label) }
}

/** One line that says what the map shows and whether it is current. */
@Composable
internal fun FeedStatus(s: FeedState, count: Int?, hidden: Int) {
    val text = when {
        s.trouble == Trouble.BUSY -> "The ship service asks for a pause. Trying again soon"
        s.trouble == Trouble.KEY -> "Your Open Waters key is refused. Check it in the settings"
        s.trouble == Trouble.UNREACHABLE && "Pelyr" in s.live && (count ?: 0) > 0 -> "Open Waters can't be reached. Ships come from Pelyr"
        s.trouble == Trouble.UNREACHABLE -> "The ship service can't be reached. Trying again"
        hidden == VesselCategory.entries.size -> "All ship types are switched off"
        (s.wide || !s.world) && s.second?.trouble == Trouble.KEY -> "Your Pelyr key is refused. Check it in the settings"
        s.wide && s.second?.trouble != null -> "World view. Pelyr doesn't answer right now"
        s.wide && s.second?.asking != false -> "World view. Asking Pelyr for more ships"
        s.wide && count == 0 -> "World view. Pelyr hears no ships here"
        s.wide && count != null -> "World view with ${Measure.count(count)} ${if (count == 1) "ship" else "ships"} from Pelyr"
        s.world -> "World view. Zoom in for live ships"
        s.loading -> "Loading ships"
        count == 0 -> "No ships heard here"
        count != null -> "%,d %s".format(java.util.Locale.ENGLISH, count, if (count == 1) "ship" else "ships") + (if (s.live.isNotEmpty()) ", live" else "") + if (hidden > 0) ", $hidden ${if (hidden == 1) "type" else "types"} hidden" else ""
        else -> return
    }
    Pill(text, s.trouble != null)
}

/** Says that the ships are old, and how old. */
@Composable
fun MemoryBanner(offline: Boolean, count: Int?, newestMs: Long) {
    val c = LocalSea.current; val now = rememberNow()
    Surface(Modifier.padding(horizontal = 12.dp).widthIn(max = 560.dp).fillMaxWidth(), RoundedCornerShape(16.dp), c.surface, c.text, shadowElevation = 3.dp, border = BorderStroke(1.dp, c.alert)) {
        Column(Modifier.padding(16.dp, 10.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(if (offline) "Offline" else "The ship service can't be reached", style = Type.value, color = c.alert)
            Text(if (count == null || count == 0) "Your phone remembers no ships here." else "${Measure.count(count)} ${if (count == 1) "ship" else "ships"} from this phone's memory, the newest from ${Ago.of(newestMs, now)}. Faded ones are older than 30 minutes.", style = Type.label, color = c.muted)
        }
    }
}

@Composable
private fun Pill(text: String, alert: Boolean) {
    val c = LocalSea.current
    Surface(Modifier.padding(horizontal = 12.dp), RoundedCornerShape(50), c.surface.copy(alpha = .94f), if (alert) c.alert else c.text, shadowElevation = 3.dp) {
        Text(text, Modifier.padding(14.dp, 7.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.label)
    }
}
