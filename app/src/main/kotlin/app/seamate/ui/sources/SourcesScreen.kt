package app.seamate.ui.sources

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import app.seamate.data.*
import app.seamate.data.net.*
import app.seamate.ui.Page
import app.seamate.ui.theme.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SourcesViewModel @Inject constructor(val keys: KeyVault, val settings: Settings, val checker: KeyChecker, val pelyr: PelyrStream) : ViewModel()

/** What each service adds, and what a key of the user's own changes. */
internal val Service.gain get() = when (this) {
    Service.OPEN_WATERS -> "Gives the app its ships, also without a key. A free key makes the live area 4 times larger and the live updates faster."
    Service.PELYR -> "Finds ships by IMO number, 2 searches a minute, and adds a second live stream with its own stations."
    Service.VESSEL_API -> "Finds ships by IMO number when the others can't, 150 times a month."
}

@Composable
fun SourcesScreen(vm: SourcesViewModel, onBack: () -> Unit) {
    val stored by vm.keys.stored.collectAsStateWithLifecycle(); val left by vm.settings.vesselApiLeft.collectAsStateWithLifecycle(); val credits by vm.pelyr.credits.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Service?>(null) }
    editing?.let { s -> KeyDialog(s, s in stored, { vm.checker.check(s, it) }, { vm.keys.save(s, it) }, { vm.keys.clear(s) }) { editing = null } }
    SourcesContent(stored, left, credits, onBack) { editing = it }
}

@Composable
fun SourcesContent(stored: Set<Service>, vesselApiLeft: Int, pelyrCredits: List<String>, onBack: () -> Unit, onEdit: (Service) -> Unit) {
    val c = LocalSea.current; val links = LocalUriHandler.current
    @Composable fun link(text: String, page: String) = TextButton({ runCatching { links.openUri(page) } }, contentPadding = PaddingValues(0.dp)) { Text(text, style = Type.body) }
    Page("Data and keys", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).wrapContentWidth().widthIn(max = 640.dp), Arrangement.spacedBy(12.dp)) {
            Surface(shape = RoundedCornerShape(16.dp), color = c.raised, contentColor = c.text) { Text("Not for navigation. Ships can be missing, late or in the wrong place, and ships far from the coast often are.", Modifier.padding(16.dp, 12.dp).fillMaxWidth(), style = Type.body) }
            Head("Your free keys")
            Text("The app works without any key. Keys are stored encrypted on this phone and sent only to the service they belong to.", style = Type.body, color = c.muted)
            Service.entries.forEach { s ->
                val on = s in stored
                Surface(shape = RoundedCornerShape(16.dp), color = c.surface, contentColor = c.text, border = BorderStroke(1.dp, if (on) c.accent else c.line)) {
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
                        Text(s.label, Modifier.semantics { heading() }, style = Type.value); Text(s.gain, style = Type.body, color = c.muted)
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text(if (!on) "No key" else if (s == Service.VESSEL_API && vesselApiLeft >= 0) "Key stored, $vesselApiLeft searches left" else "Key stored", style = Type.label, color = c.muted)
                            TextButton({ onEdit(s) }, Modifier.semantics { contentDescription = (if (on) "Change the key for " else "Add a key for ") + s.label }) { Text(if (on) "Change" else "Add key") }
                        }
                    }
                }
            }
            Head("Where the data comes from")
            Credit("Ship positions", "Open Waters AIS, a free network of volunteer shore receivers (ODbL), with data from AISHub contributors, from the Norwegian Coastal Administration (NLOD 2.0), and from Fintraffic / digitraffic.fi, license CC 4.0 BY.")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { link("Open Waters", "https://openwaters.io/ais/"); link("AISHub", "https://www.aishub.net"); link("Digitraffic", "https://www.digitraffic.fi/en/") }
            if (Service.PELYR in stored) Credit("Second live stream", listOf("Pelyr, for non-commercial use.").plus(pelyrCredits).joinToString(" "))
            Credit("Ship facts and photos", "Wikidata (CC0) and Wikimedia Commons. Each photo names its photographer and licence." + if (Service.VESSEL_API in stored) " VesselAPI answers searches by IMO number." else "")
            Credit("Maps", "OpenFreeMap, OpenMapTiles, data from OpenStreetMap contributors. Sea marks from OpenSeaMap.")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { link("OpenStreetMap", "https://www.openstreetmap.org/copyright"); link("OpenFreeMap", "https://openfreemap.org"); link("OpenSeaMap", "https://www.openseamap.org") }
            Head("Privacy")
            Text("The map area you look at and your searches go to these services. Your exact position stays on this phone, but centring the map on you shows them the area you are in.", style = Type.body, color = c.muted)
            Text("SeaMate ${BuildConfig.VERSION_NAME}, for personal, non-commercial use", style = Type.label, color = c.muted)
        }
    }
}

@Composable private fun Head(text: String) = Text(text, Modifier.padding(top = 12.dp).semantics { heading() }, style = Type.value, color = LocalSea.current.accent)
@Composable private fun Credit(what: String, who: String) = Column { Text(what, style = Type.body); Text(who, style = Type.body, color = LocalSea.current.muted) }
