package app.seamate.map

import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import app.seamate.core.map.ShipGeoJson
import app.seamate.core.ship.*
import app.seamate.data.net.OpenWatersSource
import app.seamate.ui.theme.SeaColors
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.*
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.*
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.*
import org.maplibre.geojson.*
import kotlin.math.hypot

/** What the user touched. */
sealed interface Hit {
    data class Ship(val mmsi: Int) : Hit
    data class Cluster(val at: LatLng) : Hit
}

/**
 * Ships as layers of the map itself, never as views: dots from ready-made tiles for the whole world, numbered groups for a region,
 * and turned icons close up.
 */
class ShipLayer(private val style: Style, private val c: SeaColors) {
    private val ships = GeoJsonSource("ships", GeoJsonOptions().withCluster(true).withClusterMaxZoom(CLUSTER_ZOOM).withClusterRadius(34).withClusterMinPoints(5).withMaxZoom(16))
    private val wide = GeoJsonSource("wide")
    private val chosen = GeoJsonSource("chosen")
    private val track = GeoJsonSource("track")
    private val logos = HashSet<String>()

    init {
        ShipIcons.all(c).forEach { (name, b) -> style.addImage(name, b) }
        style.addSource(VectorSource("world", Uri.parse(OpenWatersSource.WORLD_TILES)).apply { setMinimumTileUpdateInterval(60_000L) })
        listOf(ships, wide, chosen, track).forEach(style::addSource)

        // The second service's ships look like the world's own dots and lie under them, so a ship that both know is still one dot.
        style.addLayer(CircleLayer("wide", "wide").withProperties(
            circleColor(match(get("c"), literal(c.of(VesselCategory.OTHER).hex), *VesselCategory.entries.map { stop(it.ordinal, c.of(it).hex) }.toTypedArray())), circleRadius(dot()), circleOpacity(.9f), visibility(Property.NONE)))
        style.addLayer(CircleLayer("world", "world").withSourceLayer("vessels").withProperties(
            circleColor(byRun()), circleRadius(dot()), circleOpacity(.9f)))
        style.addLayer(LineLayer("track", "track").withProperties(lineColor(c.accent.hex), lineWidth(2.5f), lineOpacity(.9f), lineCap("round"), lineJoin("round")))
        style.addLayer(CircleLayer("groups", "ships").withProperties(circleColor(c.surface.hex), circleOpacity(.92f), circleStrokeColor(c.muted.hex), circleStrokeWidth(1.5f),
            circleRadius(step(get("point_count"), literal(14f), stop(25, 17f), stop(100, 20f), stop(1000, 24f)))).apply { setFilter(has("point_count")) })
        style.addLayer(SymbolLayer("group-counts", "ships").withProperties(textField(toString(get("point_count_abbreviated"))), textFont(FONT), textSize(12.5f), textColor(c.text.hex),
            textAllowOverlap(true), textIgnorePlacement(true)).apply { setFilter(has("point_count")) })
        style.addLayer(SymbolLayer("ships", "ships").withProperties(*icon(), iconSize(size(1f)), iconOpacity(switchCase(has("old"), literal(.45f), literal(1f)))).apply { setFilter(not(has("point_count"))) })
        style.addLayer(SymbolLayer("names", "ships").withProperties(textField(get("n")), textFont(FONT), textSize(11.5f), textColor(c.text.hex), textHaloColor(c.ink.hex), textHaloWidth(1.2f),
            textAnchor("top"), textOffset(arrayOf(0f, 1.3f)), textOptional(true)).apply { setFilter(not(has("point_count"))); minZoom = 11.5f })
        // Logos stand above their ship and stay upright. Where they would cover each other, only some are shown.
        style.addLayer(SymbolLayer("logos", "ships").withProperties(iconImage(get("l")), iconAnchor("bottom"), iconOffset(arrayOf(0f, -17f)), iconRotationAlignment("viewport"), iconPadding(3f)).apply { setFilter(all(has("l"), not(has("point_count")))); minZoom = LOGO_ZOOM })
        style.addLayer(CircleLayer("chosen-ring", "chosen").withProperties(circleColor(c.accent.hex), circleOpacity(.22f), circleRadius(22f), circleStrokeColor(c.accent.hex), circleStrokeWidth(2f)))
        style.addLayer(SymbolLayer("chosen", "chosen").withProperties(*icon(), iconSize(1f)))
    }

    private fun icon() = arrayOf(iconImage(get("i")), iconRotate(get("r")), iconRotationAlignment("map"), iconAllowOverlap(true), iconIgnorePlacement(true),
        // Otherwise the map sorts all ships anew for every frame while it moves.
        symbolZOrder(Property.SYMBOL_Z_ORDER_SOURCE))
    private fun dot() = interpolate(linear(), zoom(), stop(1, 1.3f), stop(4, 2.4f), stop(7, 4f))
    private fun size(times: Float) = interpolate(linear(), zoom(), stop(5, .5f * times), stop(9, .62f * times), stop(13, .9f * times), stop(16, 1.25f * times))

    /** The world tiles carry the bare type number. */
    private fun byRun(): Expression = VesselCategory.RUNS.let { runs -> step(coalesce(get("type"), literal(0)), literal(c.of(runs[0].second).hex), *runs.drop(1).map { stop(it.first, c.of(it.second).hex) }.toTypedArray()) }

    fun show(geoJson: String) = ships.setGeoJson(geoJson)
    fun showWide(geoJson: String) = wide.setGeoJson(geoJson)
    /** The logos among [ids] that the map doesn't have yet. */
    fun missing(ids: Collection<String>) = ids.filterNot(logos::contains)
    fun add(more: Map<String, Bitmap>) { if (more.isNotEmpty()) { style.addImages(HashMap(more.mapKeys { logoName(it.key) })); logos += more.keys } }
    fun showWorld(on: Boolean) = style.getLayer("world")!!.setProperties(visibility(if (on) Property.VISIBLE else Property.NONE))
    fun showWide(on: Boolean) = style.getLayer("wide")!!.setProperties(visibility(if (on) Property.VISIBLE else Property.NONE))
    fun showNear(on: Boolean) = listOf("groups", "group-counts", "ships", "names", "logos").forEach { style.getLayer(it)!!.setProperties(visibility(if (on) Property.VISIBLE else Property.NONE)) }

    /** The chosen ship is drawn on its own, so it stays visible inside a group and in the world view. */
    fun showChosen(v: Vessel?) = chosen.setGeoJson(ShipGeoJson.of(listOfNotNull(v)))
    fun showTrack(points: List<TrackPoint>) = track.setGeoJson(FeatureCollection.fromFeatures(
        if (points.size < 2) emptyList() else listOf(Feature.fromGeometry(LineString.fromLngLats(points.map { Point.fromLngLat(it.pos.lon, it.pos.lat) })))))

    /** Hides [hidden] categories in the world tiles. The other ships are filtered before they reach the map, so that groups count right. */
    fun filterWorld(hidden: Set<VesselCategory>) {
        val shown = VesselCategory.RUNS.let { runs -> step(coalesce(get("type"), literal(0)), literal(runs[0].second !in hidden), *runs.drop(1).map { stop(it.first, literal(it.second !in hidden)) }.toTypedArray()) }
        (style.getLayer("world") as CircleLayer).setFilter(shown)
    }

    companion object {
        /** Up to this zoom, ships close to each other are drawn as one group. */
        const val CLUSTER_ZOOM = 7
        /** Further out, logos would only cover each other. */
        const val LOGO_ZOOM = 9f
        fun logoName(id: String) = "logo-$id"
        private val FONT = arrayOf("Noto Sans Regular")

        /** The nearest thing inside a 48 dp square around the finger. */
        fun hit(map: MapLibreMap, at: LatLng, density: Float): Hit? {
            val p = map.projection.toScreenLocation(at); val r = 24 * density
            // A logo belongs to its own ship, also when another one is nearer.
            map.queryRenderedFeatures(p, "logos").firstOrNull()?.getNumberProperty("m")?.let { return Hit.Ship(it.toInt()) }
            val found = map.queryRenderedFeatures(RectF(p.x - r, p.y - r, p.x + r, p.y + r), "ships", "groups", "world", "wide").mapNotNull { f ->
                val g = f.geometry() as? Point ?: return@mapNotNull null; val ll = LatLng(g.latitude(), g.longitude()); val q = map.projection.toScreenLocation(ll)
                val hit = if (f.hasProperty("point_count")) Hit.Cluster(ll) else (f.getNumberProperty("m") ?: f.getNumberProperty("mmsi"))?.let { Hit.Ship(it.toInt()) }
                hit?.to(hypot(q.x - p.x, q.y - p.y))
            }
            return found.minByOrNull { it.second }?.first
        }
    }
}
