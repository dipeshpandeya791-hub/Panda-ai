package app.spanda.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.spanda.R
import app.spanda.assistant.AssistantEngine

@Composable
fun HistoryScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val notes by viewModel.notes.collectAsStateWithLifecycle(emptyList())
    val entries by viewModel.listEntries.collectAsStateWithLifecycle(emptyList())
    val reminders by viewModel.reminders.collectAsStateWithLifecycle(emptyList())
    val activity by viewModel.activity.collectAsStateWithLifecycle(emptyList())

    fun time(at: Long) = DateUtils.formatDateTime(
        context,
        at,
        DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL,
    )

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { ScreenTitle(stringResource(R.string.history_title)) }

        item { Heading(stringResource(R.string.reminders_heading)) }
        if (reminders.isEmpty()) item { Text(stringResource(R.string.no_reminders)) }
        items(reminders, key = { "reminder-${it.id}" }) { reminder ->
            DeletableRow("${reminder.text} (${time(reminder.dueAt)})") { viewModel.deleteReminder(reminder.id) }
        }

        item { Heading(stringResource(R.string.notes_heading)) }
        if (notes.isEmpty()) item { Text(stringResource(R.string.no_notes)) }
        items(notes, key = { "note-${it.id}" }) { note ->
            DeletableRow(note.text) { viewModel.deleteNote(note.id) }
        }

        item { Heading(stringResource(R.string.lists_heading)) }
        if (entries.isEmpty()) item { Text(stringResource(R.string.lists_empty)) }
        items(entries, key = { "entry-${it.id}" }) { entry ->
            val list = stringResource(
                if (entry.listName == "shopping") R.string.shopping_list else R.string.todo_list,
            )
            DeletableRow("${entry.item} ($list)") { viewModel.deleteListEntry(entry.id) }
        }

        item {
            Heading(stringResource(R.string.activity_heading))
            Text(stringResource(R.string.activity_privacy), style = MaterialTheme.typography.bodySmall)
        }
        if (activity.isEmpty()) item { Text(stringResource(R.string.activity_empty)) }
        items(activity, key = { "activity-${it.id}" }) { entry ->
            val outcome = stringResource(
                when (entry.outcome) {
                    AssistantEngine.OUTCOME_DONE -> R.string.outcome_done
                    AssistantEngine.OUTCOME_STOPPED -> R.string.outcome_stopped
                    else -> R.string.outcome_failed
                },
            )
            val title = viewModel.registry.find(entry.tool)?.title ?: entry.tool
            Text("${time(entry.at)}: $title, $outcome", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun DeletableRow(text: String, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f))
        TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.delete))
        }
    }
}
