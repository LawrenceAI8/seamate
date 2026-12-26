package app.seamate.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import app.seamate.R
import app.seamate.core.geo.Geo
import app.seamate.data.Me
import app.seamate.ui.theme.SeaColors
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.*

/** SeaMate's captain cat on a pin marks where the user is, with a circle for the area the phone can be in. */
class MeLayer(context: Context, style: Style, c: SeaColors) {
    private val dot = GeoJsonSource("me"); private val area = GeoJsonSource("me-area")

    init {
        style.addSource(dot); style.addSource(area)
        style.addLayer(FillLayer("me-area", "me-area").withProperties(fillColor(c.me.hex), fillOpacity(.15f)))
        style.addImage("me-pin", pin(context))
        style.addLayer(SymbolLayer("me", "me").withProperties(iconImage("me-pin"), iconAnchor("bottom"), iconAllowOverlap(true), iconIgnorePlacement(true)))
    }

    fun show(me: Me?) {
        dot.setGeoJson(collection(me?.let { Point.fromLngLat(it.pos.lon, it.pos.lat) }))
        area.setGeoJson(collection(me?.takeIf { it.accuracyM > 15 }?.let { m ->
            Polygon.fromLngLats(listOf((0..48).map { Geo.move(m.pos, it * 7.5 % 360, m.accuracyM / 1852.0) }.map { Point.fromLngLat(it.lon, it.lat) }))
        }))
    }

    private fun pin(context: Context): Bitmap {
        val d = context.getDrawable(R.drawable.me_pin)!!
        val b = Bitmap.createBitmap(d.intrinsicWidth, d.intrinsicHeight, Bitmap.Config.ARGB_8888).apply { density = context.resources.displayMetrics.densityDpi }
        d.setBounds(0, 0, b.width, b.height); d.draw(Canvas(b))
        return b
    }

    private fun collection(g: Geometry?) = FeatureCollection.fromFeatures(listOfNotNull(g?.let { Feature.fromGeometry(it) }))
}
