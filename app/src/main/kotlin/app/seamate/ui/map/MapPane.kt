package app.seamate.ui.map

import android.view.Gravity
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.seamate.map.*
import app.seamate.ui.theme.*
import kotlinx.coroutines.*
import org.maplibre.android.camera.*
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.*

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
        view.getMapAsync { m -> map = m; host = MapHost(owner.lifecycleScope, view, m, vm.online, vm.http, { vm.mapFailed.value = it }) { style, c -> connect(owner, m, style, c, vm, density) } }
        onDispose { owner.lifecycle.removeObserver(watch); host?.close(); view.onPause(); view.onStop(); view.onDestroy() }
    }
    LaunchedEffect(host, night) { host?.show(night) }
    LaunchedEffect(map) {
        val m = map ?: return@LaunchedEffect
        for (to in vm.goTo) m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(to.pos.lat, to.pos.lon), to.zoom ?: maxOf(m.cameraPosition.zoom, 11.0)), 900)
    }
    AndroidView({ view }, modifier)
}

/** Draws the app's layers on a freshly loaded style and keeps them current until the returned function is called. */
private fun connect(owner: LifecycleOwner, map: MapLibreMap, style: Style, c: SeaColors, vm: MapViewModel, density: Float): () -> Unit {
    val me = MeLayer(style, c)
    val job = owner.lifecycleScope.launch {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { vm.me.collect(me::show) }
            launch { vm.settings.seamarks.now.collect { SeamarkLayer.show(style, it) } }
        }
    }
    return { job.cancel() }
}
