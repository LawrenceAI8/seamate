package app.seamate.ui.ship

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seamate.core.ship.*
import app.seamate.ui.*
import app.seamate.ui.map.*
import app.seamate.ui.theme.*
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.*

enum class Pull { CLOSED, /** The ship in short. */ PEEK, /** All details. */ FULL }

/** How far the ship card is pulled up. */
@Stable
class CardState {
    val drag = AnchoredDraggableState(Pull.CLOSED)
    var peek by mutableIntStateOf(0)
    var full by mutableIntStateOf(0)
    /** Height of the card on the screen. */
    val visible get() = drag.offset.let { if (it.isNaN()) 0f else (full - it).coerceAtLeast(0f) }
    /** True as soon as the details come into view. */
    val pulled by derivedStateOf { visible > peek + 1 }

    fun place() { if (peek > 0 && full > 0) drag.updateAnchors(DraggableAnchors { Pull.CLOSED at full.toFloat(); Pull.PEEK at (full - peek).toFloat(); Pull.FULL at 0f }, drag.targetValue) }

    /** Where a movement with [speed] ends, in pixels a second. */
    fun end(speed: Float, fast: Float): Pull {
        val at = drag.requireOffset(); val stops = listOf(Pull.FULL to 0f, Pull.PEEK to (full - peek).toFloat(), Pull.CLOSED to full.toFloat())
        return (if (speed < -fast) stops.last { it.second <= at + 1 } else if (speed > fast) stops.first { it.second >= at - 1 } else stops.minBy { abs(it.second - at) }).first
    }
}

/** The chosen ship. The card shows it in short; pulled up it shows everything, and pulled down it closes. */
@Composable
fun ShipSheet(vm: MapViewModel, sheet: CardState, modifier: Modifier = Modifier) {
    val chosen by vm.chosen.collectAsStateWithLifecycle(); val note by vm.trackNote.collectAsStateWithLifecycle(); val details by vm.details.collectAsStateWithLifecycle(); val open = chosen != null
    // Still needed while the card slides out.
    var last by remember { mutableStateOf(chosen) }; chosen?.let { last = it }
    LaunchedEffect(open, sheet.peek > 0 && sheet.full > 0) { if (sheet.peek > 0 && sheet.full > 0) { if (!open) { sheet.drag.animateTo(Pull.CLOSED); last = null } else if (sheet.drag.targetValue == Pull.CLOSED) sheet.drag.animateTo(Pull.PEEK) } }
    LaunchedEffect(sheet) { snapshotFlow { sheet.drag.settledValue }.drop(1).collect { if (it == Pull.CLOSED) vm.choose(null) } }
    LaunchedEffect(chosen?.mmsi, sheet.pulled) { if (chosen != null && sheet.pulled) vm.loadDetails() }
    val scope = rememberCoroutineScope()
    BackHandler(open) { if (sheet.drag.targetValue == Pull.FULL) scope.launch { sheet.drag.animateTo(Pull.PEEK) } else vm.choose(null) }
    last?.let { v -> ShipCard(v, (details ?: DetailsState(v)).copy(vessel = v), note, sheet, vm::loadDetails, { vm.choose(null) }, modifier) }
}

@Composable
fun ShipCard(v: Vessel, s: DetailsState, trackNote: String?, sheet: CardState, onRetry: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalSea.current; val now = rememberNow(); val density = LocalDensity.current; val scope = rememberCoroutineScope(); val scroll = rememberScrollState(); val units = LocalUnits.current
    val bar = WindowInsets.safeDrawing.getBottom(density); var top by remember { mutableIntStateOf(0) }; var short by remember { mutableIntStateOf(0) }
    fun go(to: Pull) { scope.launch { sheet.drag.animateTo(to) } }
    BoxWithConstraints(modifier.fillMaxSize(), Alignment.TopCenter) {
        val full = constraints.maxHeight
        // With very large text the short form is taller than the screen allows; the rest of it is reached by pulling.
        LaunchedEffect(full, top, short, bar) { if (top > 0 && short > 0) { sheet.full = full; sheet.peek = min(top + short + bar, (full * .7f).toInt()); sheet.place() } }
        // The next time it is pulled up, the details start at the beginning.
        LaunchedEffect(sheet.drag.settledValue, v.mmsi) { if (sheet.drag.settledValue != Pull.FULL) scroll.scrollTo(0) }
        val fast = with(density) { 400.dp.toPx() }
        val nested = remember(sheet) { object : NestedScrollConnection {
            private fun move(y: Float) = Offset(0f, sheet.drag.dispatchRawDelta(y))
            // Upwards the card moves first, then its content. Downwards it is the other way round.
            override fun onPreScroll(available: Offset, source: NestedScrollSource) = if (available.y < 0 && source == NestedScrollSource.UserInput) move(available.y) else Offset.Zero
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = if (available.y > 0 && source == NestedScrollSource.UserInput) move(available.y) else Offset.Zero
            override suspend fun onPreFling(available: Velocity): Velocity {
                val between = sheet.drag.requireOffset() > 0f
                // Also when the finger brought the card all the way, because only this tells the card that it arrived.
                if (between || sheet.drag.settledValue != Pull.FULL) sheet.drag.animateTo(sheet.end(available.y, fast))
                return if (between) available else Velocity.Zero
            }
        } }
        Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth().offset { IntOffset(0, sheet.drag.offset.let { if (it.isNaN()) full else it.roundToInt() }) }.fillMaxHeight()
            .nestedScroll(nested).anchoredDraggable(sheet.drag, Orientation.Vertical), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), c.surface, c.text, shadowElevation = 8.dp) {
            Column {
                Column(Modifier.onSizeChanged { top = it.height }) {
                    val up = sheet.drag.targetValue != Pull.FULL
                    Box(Modifier.fillMaxWidth().height(28.dp).clickable(onClickLabel = if (up) "Show all details" else "Show less", role = Role.Button) { go(if (up) Pull.FULL else Pull.PEEK) }.semantics { contentDescription = if (up) "Show all details" else "Show less" }, Alignment.Center) {
                        Box(Modifier.size(40.dp, 5.dp).clip(CircleShape).background(c.muted))
                    }
                    Row(Modifier.padding(start = 20.dp, end = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        ShipSymbol(v.category, 32.dp)
                        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                            Text(listOfNotNull(v.flag?.let(Mmsi::emoji), v.title).joinToString(" "), Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.title)
                            Text(listOfNotNull(VesselCategory.describe(v.type), Words.nav(v.nav)?.replaceFirstChar(Char::lowercase)).joinToString(", "), style = Type.label, color = c.muted)
                        }
                        IconButton(onClose) { Icon(Icons.Close, "Close", tint = c.muted) }
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(scroll)) {
                    Column(Modifier.onSizeChanged { short = it.height }.padding(20.dp, 12.dp, 20.dp, 12.dp), Arrangement.spacedBy(12.dp)) {
                        CompanyLine(v)
                        if (v.pos != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                            Fact("Speed", Measure.speed(v.sog, units) ?: "Not sent", Modifier.weight(1f)); Fact("Course", Measure.degrees(v.cog) ?: "Not sent", Modifier.weight(1f)); Fact("Position from", Ago.of(v.posMs, now), Modifier.weight(1.2f))
                        }
                        destinationOf(v)?.let { Fact("Destination, as entered by the crew", it) }
                        Text(listOfNotNull(trackNote, if (sheet.pulled) null else "Pull up for more").joinToString(". "), style = Type.label, color = c.muted)
                    }
                    // Not there until needed, so that screen readers don't read what can't be seen.
                    if (sheet.pulled) ShipFacts(s, onRetry, Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp + with(density) { bar.toDp() }))
                }
            }
        }
    }
}

@Composable
fun Fact(label: String, value: String, modifier: Modifier = Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(label, style = Type.label, color = LocalSea.current.muted); Text(value, style = Type.value)
}
