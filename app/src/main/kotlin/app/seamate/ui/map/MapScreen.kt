package app.seamate.ui.map

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seamate.core.ship.VesselCategory
import app.seamate.data.*
import app.seamate.ui.*
import app.seamate.ui.theme.*
import kotlinx.coroutines.delay

/** Everything that lies on top of the map. */
@Composable
fun MapScreen(vm: MapViewModel) {
    val c = LocalSea.current
    val seamarks by vm.settings.seamarks.now.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val locate = rememberLocationAccess(vm) { vm.locate() }
    LaunchedEffect(notice) { if (notice != null) { delay(6_000); vm.notice.value = null } }
    val feed by vm.feed.state.collectAsStateWithLifecycle(); val count by vm.count.collectAsStateWithLifecycle()
    val hidden by vm.settings.hidden.collectAsStateWithLifecycle(); var legend by rememberSaveable { mutableStateOf(false) }
    if (legend) Legend(hidden, vm.settings::toggle, { vm.settings.hide(emptySet()) }) { legend = false }
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            CategoryChips(hidden, vm.settings::toggle)
            FeedStatus(feed, count, hidden.size == VesselCategory.entries.size)
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.End) {
            RoundButton(Icons.Legend, "Explain the symbols") { legend = true }
            RoundButton(Icons.Buoy, if (seamarks) "Hide sea marks" else "Show sea marks", on = seamarks) { vm.settings.seamarks.set(!seamarks) }
            RoundButton(Icons.Locate, "My location", onClick = locate)
        }
        notice?.let { Surface(Modifier.align(Alignment.BottomStart).padding(16.dp).padding(end = 72.dp), RoundedCornerShape(16.dp), c.raised, c.text, shadowElevation = 4.dp) { Text(it, Modifier.padding(16.dp, 12.dp), style = Type.body) } }
    }
}

@Composable
fun RoundButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, on: Boolean = false, onClick: () -> Unit) {
    val c = LocalSea.current
    FloatingActionButton(onClick, modifier.size(52.dp), CircleShape, if (on) c.accent else c.surface, if (on) c.onAccent else c.text) { Icon(icon, label) }
}

/** One line that says what the map shows and whether it is current. */
@Composable
private fun FeedStatus(s: FeedState, count: Int?, nothingOn: Boolean, modifier: Modifier = Modifier) {
    val c = LocalSea.current
    val text = when {
        s.trouble == Trouble.BUSY -> "The ship service asks for a pause. Trying again soon"
        s.trouble == Trouble.UNREACHABLE -> "The ship service can't be reached. Trying again"
        nothingOn -> "All ship types are switched off"
        s.world -> "World view. Zoom in for live ships"
        s.loading -> "Loading ships"
        count == 0 -> "No ships heard here"
        count != null -> "%,d %s".format(java.util.Locale.ENGLISH, count, if (count == 1) "ship" else "ships") + if (s.connected) ", live" else ""
        else -> return
    }
    Surface(modifier, RoundedCornerShape(50), c.surface.copy(alpha = .94f), if (s.trouble != null) c.alert else c.text, shadowElevation = 3.dp) {
        Text(text, Modifier.padding(14.dp, 7.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.label)
    }
}
