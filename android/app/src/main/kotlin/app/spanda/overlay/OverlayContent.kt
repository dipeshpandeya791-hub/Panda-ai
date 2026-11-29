package app.spanda.overlay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.spanda.R
import app.spanda.assistant.AssistantState
import app.spanda.assistant.ConfirmRequest

@Composable
fun BubbleContent(state: AssistantState, showStop: Boolean, onStop: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp,
        modifier = Modifier.padding(4.dp).widthIn(max = 260.dp),
    ) {
        Column(Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            state.sendingTo?.let {
                Text(
                    stringResource(R.string.sending_to, it),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            val main = when {
                state.listening -> state.heard.ifBlank { stringResource(R.string.listening) }
                state.reply.isNotBlank() -> state.reply
                else -> state.steps.lastOrNull() ?: stringResource(R.string.working)
            }
            Text(main, style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
            state.detail?.takeIf { !state.listening }?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (showStop) {
                TextButton(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.stop))
                }
            }
        }
    }
}

@Composable
fun ConfirmContent(request: ConfirmRequest, onAnswer: (Boolean) -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
        modifier = Modifier.padding(16.dp).widthIn(max = 360.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(request.title, style = MaterialTheme.typography.titleLarge)
            Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                Text(request.detail, style = MaterialTheme.typography.bodyLarge)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onAnswer(false) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cancel))
                }
                Button(onClick = { onAnswer(true) }, modifier = Modifier.padding(start = 8.dp).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.confirm))
                }
            }
        }
    }
}

@Composable
fun MenuContent(muted: Boolean, onChoose: (MenuChoice) -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier = Modifier.padding(4.dp),
    ) {
        Column(Modifier.width(180.dp).padding(vertical = 4.dp)) {
            for (choice in MenuChoice.entries) {
                val label = when (choice) {
                    MenuChoice.MUTE -> if (muted) R.string.menu_unmute else R.string.menu_mute
                    MenuChoice.SLEEP -> R.string.menu_sleep
                    MenuChoice.HIDE -> R.string.menu_hide
                    MenuChoice.STOP -> R.string.stop
                    MenuChoice.SETTINGS -> R.string.menu_settings
                }
                TextButton(onClick = { onChoose(choice) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(label))
                }
            }
        }
    }
}

enum class MenuChoice { MUTE, SLEEP, HIDE, STOP, SETTINGS }
