package app.spanda.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.spanda.data.SettingsStore
import app.spanda.overlay.OverlayService
import app.spanda.ui.theme.SpandaTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    @Inject lateinit var settingsStore: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            SpandaTheme(settings.theme, settings.dynamicColor, settings.character) {
                AppRoot(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.visibility.activityVisible.value = true
        // Restarting while visible lets the floating service use the microphone.
        lifecycleScope.launch {
            if (settingsStore.current().floatingEnabled &&
                android.provider.Settings.canDrawOverlays(this@MainActivity)
            ) {
                OverlayService.start(this@MainActivity)
            }
        }
    }

    override fun onPause() {
        viewModel.visibility.activityVisible.value = false
        super.onPause()
    }
}
