package app.seamate.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.seamate.core.ship.*
import app.seamate.data.Lists
import app.seamate.ui.theme.*
import kotlinx.coroutines.*

/** The user's units. */
val LocalUnits = staticCompositionLocalOf { Units.METRIC }
/** Port names and companies. Null in tests that don't need them. */
val LocalLists = staticCompositionLocalOf<Lists?> { null }
/** Whether the user wants to see company logos. */
val LocalLogos = staticCompositionLocalOf { true }

/** Where the ship goes, with the names of its port codes. Null when the crew entered nothing. */
@Composable
fun destinationOf(v: Vessel): String? {
    val lists = LocalLists.current; val sent = v.destination
    return produceState(Ports.tidy(sent), sent) { value = Ports.tidy(sent)?.let { t -> if (lists == null) t else withContext(Dispatchers.Default) { lists.ports.readable(t) } } }.value
}

/** Who runs the ship, with the logo. Nothing is shown when it isn't known, or when the user switched logos off. */
@Composable
fun CompanyLine(v: Vessel, modifier: Modifier = Modifier) {
    val lists = LocalLists.current; if (lists == null || !LocalLogos.current) return
    val found by produceState<Pair<Company, ImageBitmap>?>(null, v.imo, v.imoSure, v.name, v.category) { value = withContext(Dispatchers.Default) { lists.companies.of(v)?.let { c -> lists.logo(c.id, false)?.let { c to it.asImageBitmap() } } } }
    val (company, logo) = found ?: return
    Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        // Logos are made for a light ground.
        Image(logo, null, Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White).padding(8.dp, 5.dp).height(22.dp).widthIn(max = 72.dp), contentScale = ContentScale.Fit)
        Text(company.name, Modifier.weight(1f), style = Type.body, color = LocalSea.current.muted, maxLines = 2)
    }
}
