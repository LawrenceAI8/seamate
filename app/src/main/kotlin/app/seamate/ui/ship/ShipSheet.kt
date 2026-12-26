package app.seamate.ui.ship

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seamate.core.ship.*
import app.seamate.ui.*
import app.seamate.ui.map.*
import app.seamate.ui.theme.*

/** The chosen ship in short, below the map. Swipe it down to close it, or up for all details. */
@Composable
fun ShipSheet(vm: MapViewModel, onDetails: (Int) -> Unit) {
    val chosen by vm.chosen.collectAsStateWithLifecycle(); val trackOn by vm.trackOn.collectAsStateWithLifecycle()
    // Still needed while the sheet slides out.
    var last by remember { mutableStateOf(chosen) }; chosen?.let { last = it }
    BackHandler(chosen != null) { vm.choose(null) }
    AnimatedVisibility(chosen != null, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        last?.let { ShipCard(it, trackOn, { vm.trackOn.value = !trackOn }, { onDetails(it.mmsi) }) { vm.choose(null) } }
    }
}

@Composable
fun ShipCard(v: Vessel, trackOn: Boolean, onTrack: () -> Unit, onDetails: () -> Unit, onClose: () -> Unit) {
    val c = LocalSea.current; val now = rememberNow(); val far = with(LocalDensity.current) { 48.dp.toPx() }
    var pulled by remember { mutableFloatStateOf(0f) }
    val drag = Modifier.draggable(rememberDraggableState { pulled += it }, Orientation.Vertical, onDragStarted = { pulled = 0f }, onDragStopped = { if (pulled > far) onClose() else if (pulled < -far) onDetails(); pulled = 0f })
    Surface(drag.widthIn(max = 560.dp).fillMaxWidth(), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), c.surface, c.text, shadowElevation = 8.dp) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShipSymbol(v.category, 32.dp)
                Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(listOfNotNull(v.flag?.let(Mmsi::emoji), v.title).joinToString(" "), Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.title)
                    Text(listOfNotNull(VesselCategory.describe(v.type), Words.nav(v.nav)?.replaceFirstChar(Char::lowercase)).joinToString(", "), style = Type.label, color = c.muted)
                }
                IconButton(onClose) { Icon(Icons.Close, "Close", tint = c.muted) }
            }
            if (v.pos != null) Row(Modifier.fillMaxWidth().padding(end = 12.dp), Arrangement.spacedBy(12.dp)) {
                Fact("Speed", Measure.knots(v.sog) ?: "Not sent", Modifier.weight(1f)); Fact("Course", Measure.degrees(v.cog) ?: "Not sent", Modifier.weight(1f)); Fact("Position from", Ago.of(v.posMs, now), Modifier.weight(1.2f))
            }
            v.destination?.let { Fact("Destination, as entered by the crew", it) }
            Row(Modifier.fillMaxWidth().padding(end = 12.dp), Arrangement.spacedBy(12.dp)) {
                Button(onDetails, Modifier.weight(1f)) { Text("Details") }
                OutlinedButton(onTrack, Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = c.text)) { Text(if (trackOn) "Hide track" else "Show track") }
            }
        }
    }
}

@Composable
fun Fact(label: String, value: String, modifier: Modifier = Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(label, style = Type.label, color = LocalSea.current.muted); Text(value, style = Type.value)
}
