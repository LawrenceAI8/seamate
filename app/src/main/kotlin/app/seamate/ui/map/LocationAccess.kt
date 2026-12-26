package app.seamate.ui.map

import android.Manifest.permission.*
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings as Android
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.app.ActivityCompat
import app.seamate.ui.theme.*

private enum class Ask { NOTHING, EXPLAIN, BLOCKED }

/**
 * Returns what a button calls to use the location. The reason is shown before Android's own question. Someone who said no keeps
 * the whole app except their own position, and is only sent to the phone's settings when Android no longer asks.
 */
@Composable
fun rememberLocationAccess(vm: MapViewModel, onReady: () -> Unit): () -> Unit {
    val activity = LocalActivity.current as Activity
    var ask by remember { mutableStateOf(Ask.NOTHING) }
    val request = rememberLauncherForActivityResult(RequestMultiplePermissions()) { got ->
        when {
            got.values.any { it } -> onReady()
            ActivityCompat.shouldShowRequestPermissionRationale(activity, ACCESS_FINE_LOCATION) -> vm.notice.value = "No problem. The map works without your location."
            else -> ask = Ask.BLOCKED
        }
    }
    val c = LocalSea.current
    if (ask == Ask.EXPLAIN) AlertDialog({ ask = Ask.NOTHING }, title = { Text("Show where you are?") },
        text = { Text("SeaMate uses your location to centre the map on you and to list the ships near you. Your exact position stays on this phone. The map area you look at is sent to the ship data service.", style = Type.body, color = c.muted) },
        confirmButton = { TextButton({ ask = Ask.NOTHING; vm.settings.locationExplained.set(true); request.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)) }) { Text("Continue") } },
        dismissButton = { TextButton({ ask = Ask.NOTHING }) { Text("Not now", color = c.text) } })
    if (ask == Ask.BLOCKED) AlertDialog({ ask = Ask.NOTHING }, title = { Text("Location is blocked") },
        text = { Text("Android no longer asks for SeaMate. You can allow the location in the app's settings, under Permissions. Everything else works without it.", style = Type.body, color = c.muted) },
        confirmButton = { TextButton({ ask = Ask.NOTHING; activity.startActivity(Intent(Android.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))) }) { Text("Open settings") } },
        dismissButton = { TextButton({ ask = Ask.NOTHING }) { Text("Not now", color = c.text) } })
    return { if (vm.locationAllowed) onReady() else ask = Ask.EXPLAIN }
}
