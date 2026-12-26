package app.seamate.ui.map

import androidx.lifecycle.*
import app.seamate.core.geo.LatLon
import app.seamate.data.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import okhttp3.OkHttpClient
import javax.inject.Inject

/** Where the map should move. Without [zoom] it keeps at least a regional view. */
data class Move(val pos: LatLon, val zoom: Double? = null)

@HiltViewModel
class MapViewModel @Inject constructor(val settings: Settings, val online: Online, val http: OkHttpClient, private val locator: Locator) : ViewModel() {
    val me = MutableStateFlow<Me?>(null)
    val notice = MutableStateFlow<String?>(null)
    /** True while the map background is missing and only the app's own layers are drawn. */
    val mapFailed = MutableStateFlow(false)
    val goTo = Channel<Move>(Channel.CONFLATED)
    private var locating: Job? = null
    private var centreNext = false

    val locationAllowed get() = locator.allowed

    /** Starts showing the user's position and moves the map there once it is known. */
    fun locate() {
        if (!locator.switchedOn) { notice.value = "Location is switched off on this phone. Switch it on in the quick settings, then try again."; return }
        me.value?.let { goTo.trySend(Move(it.pos)) } ?: run { centreNext = true }
        watch()
        viewModelScope.launch { delay(15_000); if (centreNext && me.value == null) { centreNext = false; notice.value = "Your position isn't known yet. It works best with a clear view of the sky." } }
    }

    /** Follows the position while the map is in view, if the user already allowed it. */
    fun watch() {
        if (locating?.isActive == true || !locator.allowed) return
        locating = viewModelScope.launch { locator.follow().collect { me.value = it; if (centreNext) { centreNext = false; goTo.trySend(Move(it.pos)) } } }
    }
    fun rest() { locating?.cancel(); locating = null }
}
