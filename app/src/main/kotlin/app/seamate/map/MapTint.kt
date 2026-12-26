package app.seamate.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.layers.PropertyFactory.*

val Color.hex get() = "#%06X".format(toArgb() and 0xFFFFFF)

/** Shifts OpenFreeMap's neutral styles to the app's own colours. The sea is the calm part, because ships are drawn on it. */
object MapTint {
    fun apply(style: Style, night: Boolean) = if (night) paint(style, land = "#16262E", sea = "#08161D", green = "#1A2C33", road = "#263C46", border = "#48626D", label = "#8FA7B0")
        else paint(style, land = "#F3F1EA", sea = "#C9DFE6", green = "#E6EBDD", road = null, border = "#A9A495", label = "#4F6068")

    private fun paint(style: Style, land: String, sea: String, green: String, road: String?, border: String, label: String) = style.layers.forEach { l ->
        when {
            l is BackgroundLayer -> l.setProperties(backgroundColor(land))
            l.id == "water" -> l.setProperties(fillColor(sea))
            l.id == "waterway" -> l.setProperties(lineColor(sea))
            l.id in setOf("landcover_wood", "park", "landuse_park", "landuse_residential") -> l.setProperties(fillColor(green))
            l is LineLayer && l.id.startsWith("highway") -> if (road != null) l.setProperties(lineColor(road))
            l is LineLayer && l.id.startsWith("boundary") -> l.setProperties(lineColor(border))
            l is SymbolLayer -> l.setProperties(textColor(label), textHaloColor(land))
        }
    }
}
