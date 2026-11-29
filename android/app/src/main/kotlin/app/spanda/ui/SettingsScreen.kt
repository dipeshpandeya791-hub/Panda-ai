package app.spanda.ui

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.spanda.BuildInfo
import app.spanda.R
import app.spanda.data.Settings
import app.spanda.tools.launch
import kotlin.math.roundToInt

private val PANDA_SKINS = listOf("classic", "astronaut", "ninja", "festival")
private val SPIDER_SKINS = listOf("neon", "frost", "ninja", "festival")

@Composable
fun SettingsScreen(viewModel: MainViewModel, onSetup: () -> Unit) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val spider = settings.character == Settings.SPIDER
    var askDelete by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle(stringResource(R.string.settings_title))
        OutlinedButton(onClick = onSetup, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.open_setup))
        }

        SectionCard(stringResource(R.string.settings_character)) {
            Chips(
                listOf(
                    Settings.PANDA to stringResource(R.string.panda),
                    Settings.SPIDER to stringResource(R.string.spider),
                ),
                settings.character,
            ) { choice -> viewModel.update { it.copy(character = choice) } }
            SavedTextField(
                label = stringResource(R.string.character_name),
                saved = settings.name,
                key = "${settings.character}-${viewModel.generation}",
            ) { typed ->
                val name = typed.trim().take(MAX_NAME)
                if (name.isNotEmpty()) {
                    viewModel.update { if (spider) it.copy(spiderName = name) else it.copy(pandaName = name) }
                }
            }
            Text(stringResource(R.string.outfit))
            val skinNames = mapOf(
                "classic" to stringResource(R.string.skin_classic),
                "astronaut" to stringResource(R.string.skin_astronaut),
                "ninja" to stringResource(R.string.skin_ninja),
                "festival" to stringResource(R.string.skin_festival),
                "neon" to stringResource(R.string.skin_neon),
                "frost" to stringResource(R.string.skin_frost),
            )
            Chips((if (spider) SPIDER_SKINS else PANDA_SKINS).map { it to skinNames.getValue(it) }, settings.skin) { skin ->
                viewModel.update { if (spider) it.copy(spiderSkin = skin) else it.copy(pandaSkin = skin) }
            }
            LabelledSlider(
                label = { stringResource(R.string.size_value, it.roundToInt()) },
                value = settings.sizeDp.toFloat(),
                range = Settings.MIN_SIZE.toFloat()..Settings.MAX_SIZE.toFloat(),
            ) { value -> viewModel.update { it.copy(sizeDp = value.roundToInt()) } }
            LabelledSlider(
                label = { stringResource(R.string.opacity_value, (it * 100).roundToInt()) },
                value = settings.opacity,
                range = 0.3f..1f,
            ) { value -> viewModel.update { it.copy(opacity = value) } }
            SwitchRow(stringResource(R.string.fade_idle), settings.fadeWhenIdle) { on ->
                viewModel.update { it.copy(fadeWhenIdle = on) }
            }
        }

        SectionCard(stringResource(R.string.settings_voice)) {
            SwitchRow(stringResource(R.string.speak_replies), settings.speakReplies) { on ->
                viewModel.update { it.copy(speakReplies = on) }
            }
            LabelledSlider(
                label = { stringResource(R.string.speed_value, (it * 100).roundToInt()) },
                value = settings.speechRate,
                range = 0.5f..2f,
            ) { value -> viewModel.update { it.copy(speechRate = value) } }
            LabelledSlider(
                label = { stringResource(R.string.pitch_value, (it * 100).roundToInt()) },
                value = settings.speechPitch,
                range = 0.5f..2f,
            ) { value -> viewModel.update { it.copy(speechPitch = value) } }
            Text(stringResource(R.string.voice_language))
            Chips(
                listOf(
                    "" to stringResource(R.string.language_phone),
                    "en-IN" to stringResource(R.string.language_en_in),
                    "en-US" to stringResource(R.string.language_en_us),
                    "hi-IN" to stringResource(R.string.language_hi),
                    "ne-NP" to stringResource(R.string.language_ne),
                ),
                settings.voiceLanguage,
            ) { tag -> viewModel.update { it.copy(voiceLanguage = tag) } }
            Text(stringResource(R.string.language_note), style = MaterialTheme.typography.bodySmall)
            Button(onClick = { viewModel.testVoice() }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.test_voice))
            }
            viewModel.voiceCheck?.let { Text(stringResource(it)) }
            TextButton(
                onClick = { context.launch(Intent("com.android.settings.TTS_SETTINGS")) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.phone_voice_settings)) }
        }

        SectionCard(stringResource(R.string.settings_privacy)) {
            Text(stringResource(R.string.privacy_intro), style = MaterialTheme.typography.bodySmall)
            SwitchRow(
                stringResource(R.string.online_features),
                settings.onlineFeatures,
                stringResource(R.string.online_features_help),
            ) { on -> viewModel.update { it.copy(onlineFeatures = on) } }
            SwitchRow(
                stringResource(R.string.online_speech),
                settings.onlineSpeech,
                stringResource(R.string.online_speech_help),
            ) { on -> viewModel.update { it.copy(onlineSpeech = on) } }
            SwitchRow(
                stringResource(R.string.treat_online),
                settings.treatNetworkAsOnline,
                stringResource(R.string.treat_online_help),
            ) { on -> viewModel.update { it.copy(treatNetworkAsOnline = on) } }
            SavedTextField(
                label = stringResource(R.string.weather_city),
                saved = settings.weatherCity,
                key = "city-${viewModel.generation}",
            ) { typed -> viewModel.update { it.copy(weatherCity = typed.trim()) } }
            SavedTextField(
                label = stringResource(R.string.country_code),
                saved = settings.countryCode,
                key = "code-${viewModel.generation}",
            ) { typed -> viewModel.update { it.copy(countryCode = typed.filter { c -> c.isDigit() }.take(4)) } }
        }

        SectionCard(stringResource(R.string.settings_appearance)) {
            Chips(
                listOf(
                    "system" to stringResource(R.string.theme_system),
                    "light" to stringResource(R.string.theme_light),
                    "dark" to stringResource(R.string.theme_dark),
                    "amoled" to stringResource(R.string.theme_amoled),
                ),
                settings.theme,
            ) { theme -> viewModel.update { it.copy(theme = theme) } }
            if (Build.VERSION.SDK_INT >= 31) {
                SwitchRow(stringResource(R.string.dynamic_color), settings.dynamicColor) { on ->
                    viewModel.update { it.copy(dynamicColor = on) }
                }
            }
        }

        SectionCard(stringResource(R.string.settings_data)) {
            Text(stringResource(R.string.data_help))
            Button(
                onClick = { askDelete = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.delete_all)) }
        }
        Text(stringResource(R.string.about, BuildInfo.VERSION), style = MaterialTheme.typography.bodySmall)
    }

    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(stringResource(R.string.delete_all)) },
            text = { Text(stringResource(R.string.delete_all_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    viewModel.deleteAllData()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Chips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, label) in options) {
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

/** Saves when the person lets go, not on every movement. */
@Composable
private fun LabelledSlider(
    label: @Composable (Float) -> String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onDone: (Float) -> Unit,
) {
    var position by remember(value) { mutableFloatStateOf(value) }
    val text = label(position)
    Text(text)
    Slider(
        value = position,
        onValueChange = { position = it },
        onValueChangeFinished = { onDone(position) },
        valueRange = range,
        modifier = Modifier.semantics { contentDescription = text },
    )
}

/** Keeps its own text so the cursor never jumps while the value is being saved. */
@Composable
private fun SavedTextField(label: String, saved: String, key: String, onChange: (String) -> Unit) {
    var text by remember(key) { mutableStateOf(saved) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onChange(it)
        },
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

private const val MAX_NAME = 20
