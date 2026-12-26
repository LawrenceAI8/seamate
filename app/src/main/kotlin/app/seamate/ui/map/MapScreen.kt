package app.seamate.ui.map

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seamate.ui.*
import app.seamate.ui.theme.*
import kotlinx.coroutines.delay

/** Everything that lies on top of the map. */
@Composable
fun MapScreen(vm: MapViewModel) {
    val c = LocalSea.current
    val seamarks by vm.settings.seamarks.now.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val locate = rememberLocationAccess(vm) { vm.locate() }
    LaunchedEffect(notice) { if (notice != null) { delay(6_000); vm.notice.value = null } }
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.align(Alignment.BottomEnd).padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.End) {
            RoundButton(Icons.Buoy, if (seamarks) "Hide sea marks" else "Show sea marks", on = seamarks) { vm.settings.seamarks.set(!seamarks) }
            RoundButton(Icons.Locate, "My location", onClick = locate)
        }
        notice?.let { Surface(Modifier.align(Alignment.BottomStart).padding(16.dp).padding(end = 72.dp), RoundedCornerShape(16.dp), c.raised, c.text, shadowElevation = 4.dp) { Text(it, Modifier.padding(16.dp, 12.dp), style = Type.body) } }
    }
}

@Composable
fun RoundButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, on: Boolean = false, onClick: () -> Unit) {
    val c = LocalSea.current
    FloatingActionButton(onClick, modifier.size(52.dp), CircleShape, if (on) c.accent else c.surface, if (on) c.onAccent else c.text) { Icon(icon, label) }
}
