package app.spanda.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.spanda.R
import app.spanda.core.tools.Requires
import app.spanda.core.tools.Risk
import app.spanda.core.tools.ToolSpec

@Composable
fun CommandsScreen(viewModel: MainViewModel, onTry: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = viewModel.registry.tools.filter {
        query.isBlank() || it.title.contains(query, ignoreCase = true) || it.example.contains(query, ignoreCase = true)
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            ScreenTitle(stringResource(R.string.commands_title))
            Text(stringResource(R.string.commands_intro))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.search_commands)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (matches.isEmpty()) item { Text(stringResource(R.string.no_matches)) }
        items(matches, key = { it.name }) { tool ->
            SectionCard(tool.title) {
                Text(stringResource(R.string.say_example, tool.example))
                Text(tags(tool), style = MaterialTheme.typography.labelMedium)
                FilledTonalButton(
                    onClick = {
                        viewModel.draft = tool.example
                        onTry()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.try_it)) }
            }
        }
    }
}

@Composable
private fun tags(tool: ToolSpec): String {
    val tags = mutableListOf(
        stringResource(if (tool.requires == Requires.INTERNET) R.string.tag_internet else R.string.tag_offline),
    )
    if (tool.needsAccessibility) tags += stringResource(R.string.tag_screen_control)
    if (tool.risk == Risk.HIGH) tags += stringResource(R.string.tag_confirm)
    return tags.joinToString(" · ")
}
