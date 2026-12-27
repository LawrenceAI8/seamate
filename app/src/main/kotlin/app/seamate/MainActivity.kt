package app.seamate

import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import app.seamate.core.ship.Vessel
import app.seamate.data.*
import app.seamate.ui.map.*
import app.seamate.ui.near.NearScreen
import app.seamate.ui.search.*
import app.seamate.ui.ship.*
import app.seamate.ui.*
import app.seamate.ui.settings.*
import app.seamate.ui.theme.SeaTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable object OnMap
@Serializable object Finder
@Serializable object Preferences
@Serializable object NearMe
@Serializable data class Details(val mmsi: Int)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var feed: LiveFeed
    @Inject lateinit var settings: Settings
    @Inject lateinit var lists: Lists

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Debug builds can show made-up ships: adb shell am start -n app.seamate/.MainActivity --ei ships 10000
        if (BuildConfig.DEBUG) intent.getIntExtra("ships", 0).takeIf { it > 0 }?.let { feed.source = FakeSource(it) }
        if (BuildConfig.DEBUG) intent.getIntExtra("second", 0).takeIf { it > 0 }?.let { feed.second = FakeArea(it) }
        setContent {
            val theme by settings.theme.now.collectAsStateWithLifecycle(); val units by settings.units.now.collectAsStateWithLifecycle(); val logos by settings.logos.now.collectAsStateWithLifecycle()
            val dark = when (theme) { Theme.SYSTEM -> isSystemInDarkTheme(); Theme.LIGHT -> false; Theme.DARK -> true }
            // The clock and the battery sign have to stand out from the app's own theme.
            LaunchedEffect(dark) { SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }.let { enableEdgeToEdge(it, it) } }
            SeaTheme(dark) { CompositionLocalProvider(LocalUnits provides units, LocalLogos provides logos, LocalLists provides lists) {
                val vm = hiltViewModel<MapViewModel>()
                val nav = rememberNavController()
                fun back() { if (nav.previousBackStackEntry != null) nav.popBackStack() }
                fun showOnMap(v: Vessel) { vm.show(v); nav.popBackStack<OnMap>(inclusive = false) }
                Box {
                    // The map stays loaded below the other screens.
                    MapPane(vm, Modifier.fillMaxSize())
                    NavHost(nav, OnMap, Modifier.fillMaxSize(), enterTransition = { fadeIn(tween(180)) }, exitTransition = { fadeOut(tween(120)) }) {
                        composable<OnMap> { MapScreen(vm, { nav.navigate(Finder) { launchSingleTop = true } }, { nav.navigate(Preferences) { launchSingleTop = true } }) { nav.navigate(NearMe) { launchSingleTop = true } } }
                        composable<Finder> {
                            // A ship without a known position can't be shown on the map, so its details open instead.
                            SearchScreen(hiltViewModel(), ::back, { nav.navigate(Preferences) }) { v -> if (v.pos != null) showOnMap(v) else nav.navigate(Details(v.mmsi)) }
                        }
                        composable<Details> { DetailsScreen(hiltViewModel(), ::back, ::showOnMap) }
                        composable<NearMe> { NearScreen(vm, hiltViewModel(), ::back, ::showOnMap) }
                        composable<Preferences> { SettingsScreen(hiltViewModel(), ::back) }
                    }
                }
            } }
        }
    }
}
