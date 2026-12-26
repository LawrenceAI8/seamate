package app.seamate.ui.ship

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.toRoute
import app.seamate.Details
import app.seamate.core.geo.Geo
import app.seamate.core.ship.*
import app.seamate.core.source.FeedException
import app.seamate.data.*
import app.seamate.ui.*
import app.seamate.ui.map.ShipSymbol
import app.seamate.ui.theme.*
import coil3.compose.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/** [failed]: the service didn't answer, so only what the phone remembers is shown. */
data class DetailsState(val vessel: Vessel, val facts: Particulars? = null, val photo: Photo? = null, val loading: Boolean = true, val failed: Boolean = false)

@HiltViewModel
class DetailsViewModel @Inject constructor(private val ships: Ships, saved: SavedStateHandle) : ViewModel() {
    private val mmsi = saved.toRoute<Details>().mmsi
    val state = MutableStateFlow(DetailsState(Vessel(mmsi)))

    init {
        viewModelScope.launch { ships.news(mmsi).collect { v -> state.update { it.copy(vessel = it.vessel.with(v)) } } }
        load()
    }

    fun load() {
        state.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            ships.known(mmsi)?.let { v -> state.update { it.copy(vessel = v.with(it.vessel)) } }
            val d = try { ships.details(mmsi).also { d -> state.update { it.copy(vessel = d?.vessel?.with(it.vessel) ?: it.vessel, facts = d?.particulars, loading = false) } } }
                catch (e: FeedException) { state.update { it.copy(loading = false, failed = true) }; null }
            val photo = ships.photo(d ?: VesselDetails(state.value.vessel)); state.update { it.copy(photo = photo) }
        }
    }
}

@Composable
fun DetailsScreen(vm: DetailsViewModel, onBack: () -> Unit, onMap: (Vessel, track: Boolean) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    ShipDetails(s, onBack, vm::load, onMap)
}

@Composable
fun ShipDetails(s: DetailsState, onBack: () -> Unit, onRetry: () -> Unit, onMap: (Vessel, track: Boolean) -> Unit) {
    val c = LocalSea.current; val v = s.vessel; val now = rememberNow(); val links = LocalUriHandler.current
    Page(v.title, onBack) {
        if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Loading details" }, trackColor = c.ink)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).wrapContentWidth().widthIn(max = 640.dp)) {
            Picture(s) { runCatching { links.openUri(it) } }
            Row(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                ShipSymbol(v.category, 32.dp)
                Column { Text(VesselCategory.describe(v.type), style = Type.value); Text(v.flag?.let { "${Mmsi.emoji(it)} ${Mmsi.countryName(it)}" } ?: "Flag not known", style = Type.body, color = c.muted) }
            }
            if (s.failed) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("The ship service can't be reached. This is what your phone remembers.", Modifier.weight(1f), style = Type.body, color = c.alert); TextButton(onRetry) { Text("Try again") }
            }
            if (v.pos != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Button({ onMap(v, false) }, Modifier.weight(1f)) { Text("Show on map") }
                OutlinedButton({ onMap(v, true) }, Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = c.text)) { Text("Show track") }
            }
            SelectionContainer {
                Column {
                    Section("Now")
                    if (v.pos == null) Text(if (s.loading) "Looking for its last position." else "No position is known for this ship. No receiver has heard it lately.", style = Type.body, color = c.muted)
                    else {
                        Line("Last update", Ago.of(v.posMs, now)); Line("Speed", Measure.knots(v.sog)); Line("Course", v.cog?.let { "${Measure.degrees(it)} ${Geo.compass(it)}" }); Line("Heading", v.heading?.let { "${Measure.degrees(it.toDouble())} ${Geo.compass(it.toDouble())}" })
                        Line("Status", Words.nav(v.nav)); Line("Position", Measure.position(v.pos!!))
                    }
                    Section("Voyage, as entered by the crew")
                    Line("Destination", v.destination); Line("Arrival", Words.eta(v.eta, now)?.atOffset(ZoneOffset.UTC)?.format(ARRIVAL)); Line("Draught", Measure.metres(v.draught))
                    Section("Ship")
                    Line("IMO", v.imo?.let { if (v.imoSure) "$it" else "$it, unconfirmed" }); Line("MMSI", "%09d".format(Locale.ROOT, v.mmsi)); Line("Call sign", v.callsign); Line("Type", v.type?.takeIf { it > 0 }?.let { "${VesselCategory.describe(it)} (AIS $it)" })
                    Line("Size", v.length?.let { l -> v.beam?.let { "$l m long, $it m wide" } ?: "$l m long" })
                    s.facts?.let { f ->
                        Section("From the registers")
                        Line("Kind", f.kind?.replaceFirstChar(Char::uppercase), true); Line("Built", listOfNotNull(f.built?.toString(), f.builder).joinToString(", ").ifEmpty { null }, true); Line("Owner", f.owner, true); Line("Operator", f.operator, true)
                        Line("Home port", f.homePort, true); Line("Gross tonnage", f.grossTonnage?.let(Measure::count), true); Line("Deadweight", f.deadweight?.let { "${Measure.count(it)} t" }, true)
                    }
                }
            }
            s.facts?.wikipedia?.let { TextButton({ runCatching { links.openUri(it) } }, contentPadding = PaddingValues(0.dp)) { Text("Read about it on Wikipedia") } }
            Text("Received over AIS and not checked. Not for navigation." + if (s.facts != null) " Register facts from Wikidata." else "", Modifier.padding(top = 16.dp), style = Type.label, color = c.muted)
        }
    }
}

private val ARRIVAL = DateTimeFormatter.ofPattern("d MMM, HH:mm 'UTC'", Locale.ENGLISH)

/** The photo with its credit, which its licence asks for, or the ship's symbol. */
@Composable
private fun Picture(s: DetailsState, onOpen: (String) -> Unit) {
    val c = LocalSea.current; var broken by remember(s.photo) { mutableStateOf(false) }
    val frame = Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(20.dp)).background(c.raised)
    val p = s.photo?.takeIf { !broken }
    if (p == null) Box(frame, Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { ShipSymbol(s.vessel.category, 72.dp); if (!s.loading) Text("No free photo known", style = Type.label, color = c.muted) }
    } else {
        AsyncImage(p.url, "Photo of ${s.vessel.title}", frame, contentScale = ContentScale.Crop, onError = { broken = true })
        TextButton({ onOpen(p.page) }, contentPadding = PaddingValues(0.dp)) { Text("Photo: ${p.credit}, Wikimedia Commons", style = Type.label, color = c.muted) }
    }
}

@Composable private fun Section(title: String) = Text(title, Modifier.padding(top = 22.dp, bottom = 4.dp).semantics { heading() }, style = Type.value, color = LocalSea.current.accent)

/** [optional] lines are left out when there is no value. The others say so. */
@Composable
private fun Line(label: String, value: String?, optional: Boolean = false) {
    if (value == null && optional) return
    val c = LocalSea.current
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(16.dp)) {
        Text(label, Modifier.width(112.dp), style = Type.body, color = c.muted); Text(value ?: "Not sent", Modifier.weight(1f), if (value == null) c.muted else c.text, textAlign = TextAlign.Start, style = Type.body)
    }
}
