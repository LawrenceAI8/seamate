package app.seamate

import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import app.seamate.ui.map.*
import app.seamate.ui.theme.SeaTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SeaTheme {
                val vm = hiltViewModel<MapViewModel>()
                Box { MapPane(vm, Modifier.fillMaxSize()); MapScreen(vm) }
            }
        }
    }
}
