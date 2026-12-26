package app.seamate.ui.search

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seamate.core.ship.*
import app.seamate.core.source.*
import app.seamate.data.*
import app.seamate.ui.*
import app.seamate.ui.theme.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class SearchState(
    val ships: List<Vessel> = emptyList(), val busy: Boolean = false, val title: String? = null, val text: String? = null,
    /** Offers the page with the keys, because a key would help. */ val keyHelps: Boolean = false)

@HiltViewModel
class SearchViewModel @Inject constructor(private val ships: Ships, private val online: Online) : ViewModel() {
    val typed = MutableStateFlow("")
    private val again = MutableStateFlow(0)
    val state: StateFlow<SearchState> = combine(typed, again) { t, _ -> t }.transformLatest { search(Query.of(it)) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchState())

    fun retry() = again.update { it + 1 }

    private suspend fun FlowCollector<SearchState>.search(q: Query) = when (q) {
        Query.Empty -> emit(SearchState(text = "Find a ship by its name, by its IMO number (7 digits) or by its MMSI (9 digits)."))
        is Query.Unusable -> { delay(400); emit(SearchState(text = q.why)) }
        is Query.ByName -> byName(q.name)
        is Query.ByMmsi -> byMmsi(q.mmsi)
        is Query.ByImo -> byImo(q.imo)
    }

    private suspend fun FlowCollector<SearchState>.byName(name: String) {
        delay(300)
        val here = ships.rememberedNames(name); emit(SearchState(here, busy = true))
        try {
            // Both lists know things the other doesn't. The newest position wins.
            val all = (here + ships.searchNames(name)).groupBy { it.mmsi }.map { it.value.reduce(Vessel::with) }.sortedWith(compareBy({ it.name?.startsWith(name, true) != true }, { it.name }))
            emit(if (all.isEmpty()) SearchState(title = "No ship found", text = "No ship with \"$name\" in its name has been heard. Check the spelling, or try the IMO number or MMSI.") else SearchState(all))
        } catch (e: FeedException) { emit(SearchState(here, title = if (here.isEmpty()) "The search didn't work" else null, text = unreachable(e, here.isNotEmpty()))) }
    }

    private suspend fun FlowCollector<SearchState>.byMmsi(mmsi: Int) {
        val here = ships.known(mmsi); emit(SearchState(listOfNotNull(here), busy = true))
        try {
            val v = ships.details(mmsi)?.vessel ?: here
            emit(if (v == null) SearchState(title = "No data yet for MMSI $mmsi", text = "No receiver has reported this ship. The app remembers every ship that appears on your map, so it may be found later.") else SearchState(listOf(v)))
        } catch (e: FeedException) { emit(SearchState(listOfNotNull(here), title = if (here == null) "The search didn't work" else null, text = unreachable(e, here != null))) }
    }

    private suspend fun FlowCollector<SearchState>.byImo(imo: Int) {
        ships.byImoRemembered(imo)?.takeIf { it.imoSure }?.let { v -> emit(SearchState(listOf(v))); return }
        emit(SearchState(busy = true, text = "Asking the ship registers."))
        delay(900) // The first 7 digits of an MMSI can look like an IMO number, and some registers allow only a few questions.
        when (val a = ships.byImo(imo)) {
            is ImoAnswer.Found -> emit(SearchState(listOf(a.vessel), text = if (a.confirmed) null else "Only ${a.by} links this ship to IMO $imo, and the ship itself doesn't confirm it. It could be out of date."))
            is ImoAnswer.Nothing -> {
                val failed = a.failed.joinToString(" ") { (name, e) -> if (e.status == 429) "$name is at its limit" + (e.retryAfterMs?.let { ". Try again in ${it / 1_000 + 1} s." } ?: " for now.") else if (e.status == 401 || e.status == 403) "$name refused your key." else "$name can't be reached." }
                emit(SearchState(title = "No data yet for IMO $imo", keyHelps = a.unused.isNotEmpty(), text = listOf(if (!online.now.value) "Your phone is offline, and it hasn't seen this ship before." else failed.ifEmpty { "None of the registers in use knows this ship." },
                    if (a.unused.isNotEmpty() && online.now.value) "A free key for ${a.unused.joinToString(" or ")} lets the app look further." else "The app remembers every ship that appears on your map, so it may be found later.").joinToString(" ")))
            }
        }
    }

    private fun unreachable(e: FeedException, some: Boolean) = (if (!online.now.value) "Your phone is offline." else if (e.status == 429) "The ship service asks for a short pause." else "The ship service can't be reached.") + if (some) " These are ships your phone remembers." else " Try again in a moment."
}

@Composable
fun SearchScreen(vm: SearchViewModel, onBack: () -> Unit, onKeys: () -> Unit, onShip: (Vessel) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle(); val typed by vm.typed.collectAsStateWithLifecycle()
    SearchContent(typed, s, { vm.typed.value = it }, vm::retry, onBack, onKeys, onShip)
}

@Composable
fun SearchContent(typed: String, s: SearchState, onType: (String) -> Unit, onSearch: () -> Unit, onBack: () -> Unit, onKeys: () -> Unit, onShip: (Vessel) -> Unit) {
    val c = LocalSea.current; val focus = remember { FocusRequester() }; val now = rememberNow(); val hands = LocalFocusManager.current
    LaunchedEffect(Unit) { if (typed.isEmpty()) focus.requestFocus() }
    Surface(Modifier.fillMaxSize(), color = c.ink, contentColor = c.text) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp, 8.dp, 12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.Back, "Back") }
                TextField(typed, onType, Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Ship name, IMO or MMSI" }, placeholder = { Text("Ship name, IMO or MMSI", style = Type.body) }, singleLine = true, textStyle = Type.value, shape = RoundedCornerShape(26.dp),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { hands.clearFocus(); onSearch() }),
                    trailingIcon = { if (typed.isNotEmpty()) IconButton({ onType(""); focus.requestFocus() }) { Icon(Icons.Close, "Clear") } },
                    colors = TextFieldDefaults.colors(focusedContainerColor = c.surface, unfocusedContainerColor = c.surface, focusedIndicatorColor = c.surface.copy(alpha = 0f), unfocusedIndicatorColor = c.surface.copy(alpha = 0f), cursorColor = c.accent))
            }
            if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Searching" }, trackColor = c.ink) else Spacer(Modifier.height(4.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                if (s.title != null || s.text != null) item {
                    Column(Modifier.padding(20.dp, 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(6.dp)) {
                        s.title?.let { Text(it, style = Type.value) }; s.text?.let { Text(it, style = Type.body, color = c.muted) }
                        if (s.keyHelps) Button(onKeys, Modifier.padding(top = 6.dp)) { Text("Add a free key") }
                    }
                }
                items(s.ships, key = { it.mmsi }) { v -> ShipRow(v, if (v.pos != null) Ago.of(v.posMs, now) else "No position", Modifier.clickable { onShip(v) }, if (v.imo != null && !v.imoSure) "IMO ${v.imo}, unconfirmed" else null) }
            }
        }
    }
}
