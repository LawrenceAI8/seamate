package app.seamate.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.seamate.core.ship.*
import app.seamate.ui.map.ShipSymbol
import app.seamate.ui.theme.*
import kotlinx.coroutines.delay

/** A whole screen that covers the map. */
@Composable
fun Page(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalSea.current
    Surface(Modifier.fillMaxSize(), color = c.ink, contentColor = c.text) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.Back, "Back") }
                Text(title, Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.title)
                actions()
            }
            content()
        }
    }
}

/** The time now, renewed often enough for ages in minutes. */
@Composable
fun rememberNow(): Long = produceState(System.currentTimeMillis()) { while (true) { delay(10_000); value = System.currentTimeMillis() } }.value

/** One ship in a list. [note] is shown at the end, such as an age or a distance. */
@Composable
fun ShipRow(v: Vessel, note: String?, modifier: Modifier = Modifier, warning: String? = null) {
    val c = LocalSea.current
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp).padding(16.dp, 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        ShipSymbol(v.category, 28.dp)
        Column(Modifier.weight(1f)) {
            Text(listOfNotNull(v.flag?.let(Mmsi::emoji), v.title).joinToString(" "), maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.value)
            Text(listOfNotNull(VesselCategory.describe(v.type), v.imo?.takeIf { v.imoSure }?.let { "IMO $it" }, v.name?.let { "MMSI ${v.mmsi}" }).joinToString(", "), style = Type.label, color = c.muted)
            warning?.let { Text(it, style = Type.label, color = c.alert) }
        }
        note?.let { Text(it, style = Type.label, color = c.muted, textAlign = androidx.compose.ui.text.style.TextAlign.End) }
    }
}
