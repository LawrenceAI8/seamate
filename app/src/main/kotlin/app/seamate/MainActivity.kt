package app.seamate

import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import app.seamate.data.*
import app.seamate.ui.map.*
import app.seamate.ui.theme.SeaTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var feed: LiveFeed

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Debug builds can show made-up ships: adb shell am start -n app.seamate/.MainActivity --ei ships 10000
        if (BuildConfig.DEBUG) intent.getIntExtra("ships", 0).takeIf { it > 0 }?.let { feed.source = FakeSource(it) }
        setContent {
            SeaTheme {
                val vm = hiltViewModel<MapViewModel>()
                Box { MapPane(vm, Modifier.fillMaxSize()); MapScreen(vm) }
            }
        }
    }
}
