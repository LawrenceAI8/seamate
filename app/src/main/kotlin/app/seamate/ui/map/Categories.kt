package app.seamate.ui.map

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.seamate.core.ship.VesselCategory
import app.seamate.map.ShipIcons
import app.seamate.ui.theme.*

/** The same shape and colour as on the map. */
@Composable
fun ShipSymbol(category: VesselCategory, size: Dp = 22.dp) {
    val shape = remember(category) { ShipIcons.shape(category).asImageBitmap() }
    Image(shape, null, Modifier.size(size), colorFilter = ColorFilter.tint(LocalSea.current.of(category)))
}

/** One switch per ship type. A switched-off type is dimmed and loses its coloured border. */
@Composable
fun CategoryChips(hidden: Set<VesselCategory>, onToggle: (VesselCategory) -> Unit) {
    val c = LocalSea.current
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(VesselCategory.entries) { cat ->
            val on = cat !in hidden
            FilterChip(on, { onToggle(cat) }, { Text(cat.short, style = Type.label) }, leadingIcon = { Box(Modifier.alpha(if (on) 1f else .4f)) { ShipSymbol(cat, 20.dp) } }, shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(containerColor = c.ink.copy(alpha = .8f), labelColor = c.muted, selectedContainerColor = c.surface, selectedLabelColor = c.text),
                border = FilterChipDefaults.filterChipBorder(true, on, borderColor = c.line, selectedBorderColor = c.of(cat), selectedBorderWidth = 1.5.dp),
                modifier = Modifier.semantics { contentDescription = cat.label; stateDescription = if (on) "Shown" else "Hidden" })
        }
    }
}

private val VesselCategory.short get() = when (this) { VesselCategory.TUG -> "Tug, special"; VesselCategory.PLEASURE -> "Sailing, pleasure"; VesselCategory.HIGH_SPEED -> "High-speed"; VesselCategory.OTHER -> "Other"; else -> label }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Legend(hidden: Set<VesselCategory>, onToggle: (VesselCategory) -> Unit, onShowAll: () -> Unit, onClose: () -> Unit) {
    val c = LocalSea.current
    ModalBottomSheet(onClose, containerColor = c.surface, contentColor = c.text) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Symbols on the map", Modifier.semantics { heading() }, style = Type.title)
                if (hidden.isNotEmpty()) TextButton(onShowAll) { Text("Show all") }
            }
            VesselCategory.entries.forEach { cat ->
                Row(Modifier.fillMaxWidth().toggleable(cat !in hidden, role = androidx.compose.ui.semantics.Role.Switch) { onToggle(cat) }.heightIn(min = 48.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    ShipSymbol(cat, 28.dp); Text(cat.label, Modifier.weight(1f), style = Type.body); Switch(cat !in hidden, null)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = c.line)
            Note("The tip of a symbol shows where the bow points.") { ShipSymbol(VesselCategory.CARGO, 28.dp) }
            Note("A round mark is a ship whose direction isn't known.") { Box(Modifier.size(14.dp).background(c.muted, CircleShape)) }
            Note("A number is a group of ships. Tap it to zoom in.") { Box(Modifier.size(28.dp).border(1.5.dp, c.muted, CircleShape), Alignment.Center) { Text("12", style = Type.label) } }
            Note("Small dots are the world view. In crowded places it shows only some of the ships, and it is up to a minute older.") { Box(Modifier.size(6.dp).background(c.of(VesselCategory.CARGO), CircleShape)) }
        }
    }
}

@Composable
private fun Note(text: String, symbol: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Box(Modifier.size(28.dp), Alignment.Center) { symbol() }; Text(text, style = Type.body, color = LocalSea.current.muted)
}
