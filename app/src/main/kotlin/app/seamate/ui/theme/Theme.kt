package app.seamate.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.seamate.core.ship.VesselCategory

/** [accent] marks selection and actions only; [alert] is for problems. [me] is the user's own position. */
@Immutable
data class SeaColors(val ink: Color, val surface: Color, val raised: Color, val text: Color, val muted: Color,
                     val line: Color, val accent: Color, val onAccent: Color, val alert: Color, val me: Color, val night: Boolean, private val ships: List<Color>) {
    fun of(c: VesselCategory) = ships[c.ordinal]
}

val Night = SeaColors(Color(0xFF08161D), Color(0xFF10232C), Color(0xFF1A323D), Color(0xFFE6F0F2), Color(0xFF9DB4BC),
    Color(0xFF2B4752), Color(0xFFFFB454), Color(0xFF2A1800), Color(0xFFFF7B72), Color(0xFF4DA3FF), true,
    listOf(0xFF4FC98F, 0xFFFF7A6B, 0xFF7FB0FF, 0xFFF2C14E, 0xFF45D3E6, 0xFFD58CFF, 0xFFFF8FC7, 0xFF9FB2B9).map(::Color))
val Day = SeaColors(Color(0xFFE8F0F2), Color(0xFFFFFFFF), Color(0xFFEFF5F6), Color(0xFF0E2129), Color(0xFF4C636C),
    Color(0xFFCFDDE1), Color(0xFF0F6E84), Color(0xFFFFFFFF), Color(0xFFB3261E), Color(0xFF1A73E8), false,
    listOf(0xFF1B8A57, 0xFFC8372B, 0xFF2A5FD0, 0xFF9A6B00, 0xFF007C91, 0xFF8A3CC2, 0xFFC22B7E, 0xFF5B6D75).map(::Color))

val LocalSea = staticCompositionLocalOf { Night }

object Type {
    private const val TABULAR = "tnum"
    val title = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR)
    val value = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = TABULAR)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontFeatureSettings = TABULAR)
    val label = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontFeatureSettings = TABULAR)
}

@Composable
fun SeaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) Night else Day
    val base = if (dark) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalSea provides c) {
        MaterialTheme(base.copy(primary = c.accent, onPrimary = c.onAccent, background = c.ink, onBackground = c.text, surface = c.surface, onSurface = c.text,
            onSurfaceVariant = c.muted, surfaceTint = c.surface, surfaceContainerHigh = c.surface, surfaceContainerHighest = c.raised, surfaceContainer = c.surface, surfaceContainerLow = c.surface,
            secondaryContainer = c.accent, onSecondaryContainer = c.onAccent, outline = c.muted, outlineVariant = c.line, error = c.alert), content = content)
    }
}
