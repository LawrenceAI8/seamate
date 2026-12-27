package app.seamate.ui.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seamate.BuildConfig
import app.seamate.core.ship.*
import app.seamate.core.source.Allowance
import app.seamate.data.*
import app.seamate.data.Settings
import app.seamate.data.net.*
import app.seamate.ui.Page
import app.seamate.ui.theme.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(val keys: KeyVault, val settings: Settings, val checker: KeyChecker, val pelyr: PelyrStream, val calls: Calls, val lists: Lists) : ViewModel()

/** What each service adds, and what a key of the user's own changes. */
internal val Service.gain get() = when (this) {
    Service.OPEN_WATERS -> "Gives the app its ships, also without a key. A free key makes the live area 4 times larger and the live updates faster."
    Service.PELYR -> "Adds ships from its own stations to the map, also in larger areas such as the whole Red Sea, and finds ships by IMO number."
    Service.VESSEL_API -> "Finds ships by IMO number when the others can't, 150 times a month."
}

/** Calls that are left at one service in the [span], such as "this minute". [note] tells of a pause. */
data class Left(val what: String, val left: Int, val of: Int, val span: String, val note: String? = null)

private fun Allowance.left(what: String) = Left(what, left(), total, "this minute", pausedMs().takeIf { it > 0 }?.let { ms -> "The service asked for a pause of ${(ms / 1_000 + 1).let { s -> if (s > 90) "${s / 60 + 1} min" else "$s s" }}" })

/** Everything the settings page shows. */
data class SettingsState(val stored: Set<Service> = emptySet(), val left: Map<Service, List<Left>> = emptyMap(), val theme: Theme = Theme.SYSTEM, val units: Units = Units.METRIC, val logos: Boolean = true,
                         val pelyrCredits: List<String> = emptyList(), val logoCredits: List<String> = emptyList())

@Composable
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit) {
    val stored by vm.keys.stored.collectAsStateWithLifecycle(); val credits by vm.pelyr.credits.collectAsStateWithLifecycle()
    val theme by vm.settings.theme.now.collectAsStateWithLifecycle(); val units by vm.settings.units.now.collectAsStateWithLifecycle(); val logos by vm.settings.logos.now.collectAsStateWithLifecycle()
    fun count() = mapOf(Service.OPEN_WATERS to listOf(vm.calls.areas.left("Map areas and name searches"), vm.calls.tracks.left("Tracks")), Service.PELYR to listOf(vm.calls.pelyr.left("Map areas and IMO searches")),
        Service.VESSEL_API to listOf(Left("IMO searches", vm.calls.vesselApiLeft, Settings.VESSEL_API_MONTHLY, "this month")))
    val left by produceState(count(), stored) { while (true) { value = count(); delay(1_000) } }
    var editing by remember { mutableStateOf<Service?>(null) }
    editing?.let { s -> KeyDialog(s, s in stored, { vm.checker.check(s, it) }, { vm.keys.save(s, it); vm.calls.renewed(s) }, { vm.keys.clear(s) }) { editing = null } }
    SettingsContent(SettingsState(stored, left, theme, units, logos, credits, vm.lists.logoCredits), onBack, vm.settings.theme::set, vm.settings.units::set, vm.settings.logos::set) { editing = it }
}

@Composable
fun SettingsContent(s: SettingsState, onBack: () -> Unit, onTheme: (Theme) -> Unit, onUnits: (Units) -> Unit, onLogos: (Boolean) -> Unit, onEdit: (Service) -> Unit) {
    val c = LocalSea.current; val links = LocalUriHandler.current
    @Composable fun link(text: String, page: String) = TextButton({ runCatching { links.openUri(page) } }, contentPadding = PaddingValues(0.dp)) { Text(text, style = Type.body) }
    Page("Settings", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).wrapContentWidth().widthIn(max = 640.dp), Arrangement.spacedBy(12.dp)) {
            Head("Display")
            Choices("Theme", Theme.entries, s.theme, { it.label }, onPick = onTheme)
            Choices("Units", Units.entries, s.units, { it.label }, s.units.what, onUnits)
            Row(Modifier.fillMaxWidth().toggleable(s.logos, role = Role.Switch, onValueChange = onLogos).heightIn(min = 56.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Company logos", style = Type.body); Text("Above ships once you zoom in, and on ship cards, where the company is known", style = Type.label, color = c.muted) }
                Switch(s.logos, null)
            }

            Head("Services, keys and calls left")
            Text("The app works without any key. Keys are stored encrypted on this phone and sent only to the service they belong to.", style = Type.body, color = c.muted)
            Service.entries.forEach { one ->
                val on = one in s.stored
                Surface(shape = RoundedCornerShape(16.dp), color = c.surface, contentColor = c.text, border = BorderStroke(1.dp, if (on) c.accent else c.line)) {
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
                        Text(one.label, Modifier.semantics { heading() }, style = Type.value); Text(one.gain, style = Type.body, color = c.muted)
                        // Without a key, only Open Waters is ever called.
                        if (on || one == Service.OPEN_WATERS) s.left[one].orEmpty().forEach { Meter(it) }
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text(if (on) "Key stored" else if (one == Service.OPEN_WATERS) "In use without a key" else "Not in use, no key", style = Type.label, color = c.muted)
                            TextButton({ onEdit(one) }, Modifier.semantics { contentDescription = (if (on) "Change the key for " else "Add a key for ") + one.label }) { Text(if (on) "Change" else "Add key") }
                        }
                    }
                }
            }
            Text("Wikidata, Wikimedia Commons and the map services set no fixed number of calls. The counts are made on this phone, and VesselAPI's is corrected by the service's own number.", style = Type.label, color = c.muted)

            Head("Where the data comes from")
            Surface(shape = RoundedCornerShape(16.dp), color = c.raised, contentColor = c.text) { Text("Not for navigation. Ships can be missing, late or in the wrong place, and ships far from the coast often are.", Modifier.padding(16.dp, 12.dp).fillMaxWidth(), style = Type.body) }
            Credit("Ship positions", "Open Waters AIS, a free network of volunteer shore receivers (ODbL), with data from AISHub contributors, from the Norwegian Coastal Administration (NLOD 2.0), and from Fintraffic / digitraffic.fi, license CC 4.0 BY.")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { link("Open Waters", "https://openwaters.io/ais/"); link("AISHub", "https://www.aishub.net"); link("Digitraffic", "https://www.digitraffic.fi/en/") }
            if (Service.PELYR in s.stored) Credit("More ship positions", listOf("AIS data from Pelyr (pelyr.com), Pelyr Data Licence 2.0, for non-commercial use.").plus(s.pelyrCredits).joinToString(" "))
            Credit("Ship facts and photos", "Wikidata (CC0) and Wikimedia Commons. Each photo names its photographer and licence." + if (Service.VESSEL_API in s.stored) " VesselAPI answers searches by IMO number." else "")
            Credit("Port names", "UN/LOCODE, published by the United Nations Economic Commission for Europe.")
            Credit("Company logos", "Trademarks of the companies, shown only to tell ships apart. Files from Wikimedia Commons, made smaller. Which ship belongs to whom comes from Wikidata and can be out of date.")
            var all by remember { mutableStateOf(false) }
            if (s.logoCredits.isNotEmpty()) TextButton({ all = !all }, contentPadding = PaddingValues(0.dp)) { Text(if (all) "Hide the authors of the logo files" else "Show the authors of the logo files", style = Type.body) }
            if (all) Text(s.logoCredits.joinToString("\n"), style = Type.label, color = c.muted)
            Credit("Maps", "OpenFreeMap, OpenMapTiles, data from OpenStreetMap contributors. Sea marks from OpenSeaMap.")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { link("OpenStreetMap", "https://www.openstreetmap.org/copyright"); link("OpenFreeMap", "https://openfreemap.org"); link("OpenSeaMap", "https://www.openseamap.org") }
            Credit("Software", "MapLibre Native (BSD). AndroidX, Kotlin, Dagger Hilt, OkHttp, Retrofit and Coil (Apache 2.0).")

            Head("Privacy")
            Text("The map area you look at and your searches go to these services. Your exact position stays on this phone, but centring the map on you shows them the area you are in.", style = Type.body, color = c.muted)

            Head("About")
            Text("© 2026 LawrenceAI. All rights reserved.", style = Type.body)
            Text("SeaMate ${BuildConfig.VERSION_NAME} is made and owned by LawrenceAI. It is an independent app for personal, non-commercial use. Map, data, photos and company logos belong to the sources and companies named above.", style = Type.label, color = c.muted)
        }
    }
}

@Composable private fun Head(text: String) = Text(text, Modifier.padding(top = 12.dp).semantics { heading() }, style = Type.value, color = LocalSea.current.accent)
@Composable private fun Credit(what: String, who: String) = Column { Text(what, style = Type.body); Text(who, style = Type.body, color = LocalSea.current.muted) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(title: String, all: List<T>, now: T, label: (T) -> String, note: String? = null, onPick: (T) -> Unit) = Column {
    val c = LocalSea.current
    Text(title, style = Type.body)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { one -> FilterChip(one == now, { onPick(one) }, { Text(label(one), style = Type.body) }, Modifier.semantics { role = Role.RadioButton }, shape = RoundedCornerShape(50),
            colors = FilterChipDefaults.filterChipColors(labelColor = c.text, selectedContainerColor = c.accent, selectedLabelColor = c.onAccent)) }
    }
    note?.let { Text(it, style = Type.label, color = c.muted) }
}

@Composable
private fun Meter(l: Left) = Column(Modifier.fillMaxWidth().padding(top = 10.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(4.dp)) {
    val c = LocalSea.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { Text(l.what, Modifier.weight(1f), style = Type.label); Text("${l.left} of ${l.of} left ${l.span}", style = Type.label, color = if (l.left == 0) c.alert else c.text) }
    LinearProgressIndicator({ if (l.of > 0) l.left / l.of.toFloat() else 0f }, Modifier.fillMaxWidth().clearAndSetSemantics {}, color = if (l.left == 0) c.alert else c.accent, trackColor = c.raised, drawStopIndicator = {})
    l.note?.let { Text(it, style = Type.label, color = c.alert) }
}
