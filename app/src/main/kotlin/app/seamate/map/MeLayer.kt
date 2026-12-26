package app.seamate.map

import app.seamate.core.geo.Geo
import app.seamate.data.Me
import app.seamate.ui.theme.SeaColors
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.*

/** The blue dot, with a circle for the area the phone can be in. */
class MeLayer(style: Style, c: SeaColors) {
    private val dot = GeoJsonSource("me"); private val area = GeoJsonSource("me-area")

    init {
        style.addSource(dot); style.addSource(area)
        style.addLayer(FillLayer("me-area", "me-area").withProperties(fillColor(c.me.hex), fillOpacity(.15f)))
        style.addLayer(CircleLayer("me", "me").withProperties(circleColor(c.me.hex), circleRadius(7f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(2.5f)))
    }

    fun show(me: Me?) {
        dot.setGeoJson(collection(me?.let { Point.fromLngLat(it.pos.lon, it.pos.lat) }))
        area.setGeoJson(collection(me?.takeIf { it.accuracyM > 15 }?.let { m ->
            Polygon.fromLngLats(listOf((0..48).map { Geo.move(m.pos, it * 7.5 % 360, m.accuracyM / 1852.0) }.map { Point.fromLngLat(it.lon, it.lat) }))
        }))
    }

    private fun collection(g: Geometry?) = FeatureCollection.fromFeatures(listOfNotNull(g?.let { Feature.fromGeometry(it) }))
}
