package app.spanda.ui

import android.provider.Settings
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.spanda.R
import app.spanda.automation.SpandaAccessibilityService
import app.spanda.character.CharacterView
import app.spanda.system.SetupItem
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(viewModel: MainViewModel, onTalk: () -> Unit, onSetup: () -> Unit) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val assistant by viewModel.engine.state.collectAsStateWithLifecycle()
    val pose by viewModel.hub.pose.collectAsStateWithLifecycle()
    val online by viewModel.hub.online.collectAsStateWithLifecycle()
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }

    val microphoneReady = remember(resumes) { SetupItem.MICROPHONE.isDone(context) }
    val screenControlReady = remember(resumes) { SpandaAccessibilityService.isEnabled(context) }
    val canFloat = remember(resumes) {
        Settings.canDrawOverlays(context) && SetupItem.NOTIFICATIONS.isDone(context)
    }

    val focus = LocalFocusManager.current
    // Closing the keyboard after sending leaves room to see the reply.
    val send = {
        focus.clearFocus()
        viewModel.send()
    }

    var playState by remember { mutableStateOf<String?>(null) }
    var playCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(playCount) {
        if (playState != null) {
            delay(PLAY_MS)
            playState = null
        }
    }
    fun play(state: String) {
        viewModel.hub.interact()
        playState = state
        playCount++
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle(settings.name)
        CharacterView(
            character = settings.character,
            skin = settings.skin,
            pose = pose,
            mouth = { viewModel.hub.mouth.value },
            micLevel = { viewModel.hub.micLevel.value },
            animate = true,
            description = stringResource(R.string.character_play_description),
            playState = playState,
            modifier = Modifier.size(200.dp).pointerInput(Unit) {
                detectTapGestures(onTap = { play("giggle") }, onLongPress = { play("hug") })
            },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip(stringResource(if (online) R.string.chip_online else R.string.chip_offline), onSetup)
            StatusChip(stringResource(if (microphoneReady) R.string.chip_mic_on else R.string.chip_mic_off), onSetup)
            StatusChip(
                stringResource(if (screenControlReady) R.string.chip_screen_on else R.string.chip_screen_off),
                onSetup,
            )
        }

        assistant.sendingTo?.let {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
            ) {
                Text(stringResource(R.string.sending_to, it), Modifier.padding(12.dp))
            }
        }
        if (assistant.heard.isNotBlank() || assistant.reply.isNotBlank() || assistant.listening || assistant.running) {
            SectionCard {
                Column(
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (assistant.listening && assistant.heard.isBlank()) Text(stringResource(R.string.listening))
                    if (assistant.heard.isNotBlank()) {
                        Text(
                            stringResource(R.string.you_said, assistant.heard),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    for (step in assistant.steps) Text("• $step", style = MaterialTheme.typography.bodySmall)
                    if (assistant.reply.isNotBlank()) {
                        Text(assistant.reply, style = MaterialTheme.typography.bodyLarge)
                    }
                    assistant.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onTalk, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(stringResource(if (assistant.listening) R.string.stop_listening else R.string.talk))
            }
            OutlinedButton(onClick = { viewModel.engine.stopAll() }, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(stringResource(R.string.stop))
            }
        }

        OutlinedTextField(
            value = viewModel.draft,
            onValueChange = { viewModel.draft = it },
            label = { Text(stringResource(R.string.type_command)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            trailingIcon = {
                TextButton(onClick = { send() }, enabled = viewModel.draft.isNotBlank()) {
                    Text(stringResource(R.string.send))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        SectionCard(stringResource(R.string.floating_card_title)) {
            SwitchRow(
                title = stringResource(R.string.floating_switch, settings.name),
                checked = settings.floatingEnabled && canFloat,
                subtitle = stringResource(R.string.floating_help),
            ) { on ->
                if (on && !canFloat) onSetup() else viewModel.setFloating(on)
            }
        }

        if (!microphoneReady || !canFloat || !screenControlReady) {
            SectionCard(stringResource(R.string.setup_card_title)) {
                Text(stringResource(R.string.setup_card_text))
                Button(onClick = onSetup, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.open_setup))
                }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, onClick: () -> Unit) {
    SuggestionChip(onClick = onClick, label = { Text(label) })
}

private const val PLAY_MS = 1600L
