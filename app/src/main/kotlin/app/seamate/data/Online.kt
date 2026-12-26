package app.seamate.data

import android.content.Context
import android.net.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.*

/** Whether the phone has any network. A connected phone can still fail to reach a service; those cases are handled per request. */
@Singleton
class Online @Inject constructor(@ApplicationContext context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val state = MutableStateFlow(manager.activeNetwork != null)
    val now: StateFlow<Boolean> = state

    init {
        manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { state.value = true }
            // When another network takes over, onAvailable is called instead, so a loss here means none is left.
            override fun onLost(network: Network) { state.value = false }
        })
    }

    suspend fun wait() { state.first { it } }

    /** Waits [ms] before another try, or less when the connection comes back in the meantime. */
    suspend fun pause(ms: Long) { if (state.value) withTimeoutOrNull(ms) { state.first { !it }; wait() } else wait() }
}
