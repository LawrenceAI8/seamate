package app.seamate.data

import android.Manifest.permission.*
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Location
import android.location.LocationManager
import android.os.*
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import app.seamate.core.geo.LatLon
import com.google.android.gms.location.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import javax.inject.*

/** Where the phone is. [accuracyM] is how far off [pos] can be, in metres. */
data class Me(val pos: LatLon, val accuracyM: Float)

/** The phone's position from Google's fused location provider. Positions are never stored or sent. */
@Singleton
class Locator @Inject constructor(@ApplicationContext private val context: Context) {
    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    val allowed get() = listOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION).any { ContextCompat.checkSelfPermission(context, it) == PERMISSION_GRANTED }
    val switchedOn get() = context.getSystemService(LocationManager::class.java)?.let(LocationManagerCompat::isLocationEnabled) == true

    /** Follows the position for as long as this is collected. Nothing comes when the user hasn't allowed it. */
    @SuppressLint("MissingPermission") // Checked by [allowed]; the permission can still be withdrawn in between.
    fun follow(everyMs: Long = 5_000): Flow<Me> = callbackFlow {
        if (!allowed) { close(); return@callbackFlow }
        val hear = object : LocationCallback() { override fun onLocationResult(r: LocationResult) { r.lastLocation?.let { trySend(it.me()) } } }
        try {
            client.lastLocation.addOnSuccessListener { l -> if (l != null && SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos < 3_600_000_000_000) trySend(l.me()) }
            client.requestLocationUpdates(LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, everyMs).setMinUpdateDistanceMeters(5f).build(), hear, Looper.getMainLooper())
        } catch (e: SecurityException) { close() }
        awaitClose { client.removeLocationUpdates(hear) }
    }

    private fun Location.me() = Me(LatLon(latitude, longitude), if (hasAccuracy()) accuracy else 0f)
}
