package app.seamate.ui.map

import android.graphics.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.seamate.core.geo.*
import app.seamate.core.map.ShipGeoJson
import app.seamate.core.source.LiveFleet
import app.seamate.map.*
import app.seamate.ui.theme.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.maplibre.android.camera.*
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.*
import kotlin.math.pow

/** The map itself. It stays in place under every other screen, so coming back to it is instant. */
@Composable
fun MapPane(vm: MapViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current; val night = LocalSea.current.night
    val density = LocalDensity.current.density
    val view = remember {
        val (lat, lon, zoom) = vm.settings.camera
        MapView(context, MapLibreMapOptions.createFromAttributes(context).camera(CameraPosition.Builder().target(LatLng(lat, lon)).zoom(zoom).build())
            .minZoomPreference(1.0).maxZoomPreference(18.0).tiltGesturesEnabled(false).rotateGesturesEnabled(false).compassEnabled(false).logoEnabled(false)
            .attributionEnabled(false).foregroundLoadColor(android.graphics.Color.TRANSPARENT)).apply { onCreate(null) }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var host by remember { mutableStateOf<MapHost?>(null) }

    DisposableEffect(owner, view) {
        val watch = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> { view.onStart(); vm.watch() }
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> {
                    map?.cameraPosition?.let { p -> p.target?.let { vm.settings.camera = Triple(it.latitude, it.longitude, p.zoom) } }
                    vm.rest(); view.onStop()
                }
                else -> {}
            }
        }
        owner.lifecycle.addObserver(watch)
        view.getMapAsync { m -> map = m; host = MapHost(owner.lifecycleScope, view, m, vm.online, vm.http, { vm.mapFailed.value = it }) { style, c -> connect(context, owner, m, style, c, vm, view, density) } }
        onDispose { owner.lifecycle.removeObserver(watch); host?.close(); view.onPause(); view.onStop(); view.onDestroy() }
    }
    LaunchedEffect(owner) { owner.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.feed.run() } }
    LaunchedEffect(host, night) { host?.show(night) }
    LaunchedEffect(map) {
        val m = map ?: return@LaunchedEffect
        for (to in vm.goTo) m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(to.pos.lat, to.pos.lon), to.zoom ?: maxOf(m.cameraPosition.zoom, 11.0)), 900)
    }
    AndroidView({ view }, modifier)
}

/** Draws the app's layers on a freshly loaded style and keeps them current until the returned function is called. */
private fun connect(context: android.content.Context, owner: LifecycleOwner, map: MapLibreMap, style: Style, c: SeaColors, vm: MapViewModel, view: MapView, density: Float): () -> Unit {
    val ships = ShipLayer(style, c); val me = MeLayer(context, style, c)
    fun look() = vm.look(map.box(view, density))
    var moving = false
    val idle = MapLibreMap.OnCameraIdleListener { moving = false; look() }
    val start = MapLibreMap.OnCameraMoveStartedListener { moving = true }
    val click = MapLibreMap.OnMapClickListener { at ->
        when (val hit = ShipLayer.hit(map, at, density)) {
            is Hit.Ship -> vm.choose(hit.mmsi)
            is Hit.Cluster -> map.animateCamera(CameraUpdateFactory.newLatLngZoom(hit.at, map.cameraPosition.zoom + 1.8), 500)
            null -> vm.choose(null)
        }
        true
    }
    map.addOnCameraIdleListener(idle); map.addOnCameraMoveStartedListener(start); map.addOnMapClickListener(click); look()
    val job = owner.lifecycleScope.launch {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { vm.me.collect(me::show) }
            launch { vm.settings.seamarks.now.collect { SeamarkLayer.show(style, it) } }
            launch { vm.chosen.collect(ships::showChosen) }
            launch { vm.track.collect(ships::showTrack) }
            // The world tiles stay until the first live answer for a region is there, so the map is never empty in between.
            launch { combine(vm.feed.state, vm.fromMemory) { s, memory -> (s.world && !memory) to ((s.world || s.loading) && !memory) }.distinctUntilChanged().collect { (far, tiles) -> ships.showNear(!far); ships.showWorld(tiles) } }
            launch { combine(vm.feed.state, vm.fromMemory) { s, memory -> s.wide && !memory }.distinctUntilChanged().collect { ships.showWide(it) } }
            launch { vm.settings.hidden.collect(ships::filterWorld) }
            launch { drawShips(ships, vm, c.night) { moving } }
        }
    }
    return { job.cancel(); map.removeOnCameraIdleListener(idle); map.removeOnCameraMoveStartedListener(start); map.removeOnMapClickListener(click) }
}

/** Redraws at most once a second, and less often when there is much to draw. Nothing is done while nothing changes, or while the
 * user moves the map, because taking in new data then would make the movement stutter. */
private suspend fun drawShips(layer: ShipLayer, vm: MapViewModel, night: Boolean, moving: () -> Boolean) {
    var drawn: Any? = null
    while (true) {
        val box = vm.view.value; val memory = vm.fromMemory.value; val state = vm.feed.state.value; val wide = state.wide && !memory; val far = state.world && !memory && !wide; val hidden = vm.settings.hidden.value; val logos = vm.settings.logos.now.value
        val now = listOf(vm.feed.fleet.version, box, far, wide, hidden, memory, logos)
        var pause = 250L
        if (box != null && now != drawn && !moving()) {
            drawn = now
            if (far) vm.count.value = null else {
                val (n, text, more) = withContext(Dispatchers.Default) {
                    val area = box.scaled(1.6) // Some more than visible, so that a small move doesn't uncover an empty edge.
                    val around = (if (memory) vm.remembered(area) else vm.feed.fleet.inside(area)).filter { it.category !in hidden }
                    val seen = around.filter { it.pos!! in box }; vm.newestMs.value = seen.maxOfOrNull { it.posMs } ?: 0
                    val old = System.currentTimeMillis() - LiveFleet.STALE_MS
                    // The company's logo stands above its ship. Reading only the pictures in use keeps the memory small.
                    val owners = if (logos && !wide) around.mapNotNull { v -> vm.lists.companies.of(v)?.let { v.mmsi to it.id } }.toMap() else emptyMap()
                    Triple(if (wide) seen.count { it.mmsi in vm.feed.fromSecond } else seen.size, ShipGeoJson.of(around, { v -> owners[v.mmsi]?.let(ShipLayer::logoName) }) { it.posMs < old }, layer.missing(owners.values.toSet()).mapNotNull { id -> vm.lists.logo(id, night)?.let { id to it } }.toMap())
                }
                while (moving()) delay(50)
                layer.add(more); if (wide) layer.showWide(text) else layer.show(text); vm.count.value = n
                pause = if (text.length > 400_000) 2_500 else 1_000
            }
        }
        delay(pause)
    }
}

/** The part of the world in view. The library's own answer is wrong when the world is repeated side by side. */
private fun MapLibreMap.box(view: MapView, density: Float): Box {
    val p = cameraPosition; val lon = p.target!!.longitude
    val top = projection.fromScreenLocation(PointF(0f, 0f)).latitude; val bottom = projection.fromScreenLocation(PointF(0f, view.height.toFloat())).latitude
    val width = view.width / density / (512 * 2.0.pow(p.zoom)) * 360
    return if (width >= 360) Box(bottom, -180.0, top, 180.0) else Box(bottom, Geo.wrapLon(lon - width / 2), top, Geo.wrapLon(lon + width / 2))
}
