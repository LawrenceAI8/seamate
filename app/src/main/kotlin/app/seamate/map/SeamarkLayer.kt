package app.seamate.map

import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.sources.*

/** OpenSeaMap's buoys, lights and harbour marks. Its tiles only have content from zoom 9 on. */
object SeamarkLayer {
    fun show(style: Style, on: Boolean) {
        if (on && style.getLayer("seamarks") == null) {
            if (style.getSource("seamarks") == null) style.addSource(RasterSource("seamarks", TileSet("2.2.0", "https://tiles.openseamap.org/seamark/{z}/{x}/{y}.png").apply { minZoom = 9f; maxZoom = 18f }, 256))
            // Under the user's position and the ships, which are added before.
            // Further out, the marks are unreadable and traffic zones become large patches of colour.
            style.addLayerBelow(RasterLayer("seamarks", "seamarks").apply { minZoom = 9.5f }, "world")
        } else if (!on) style.removeLayer("seamarks")
    }
}
