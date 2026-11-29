package app.spanda.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.spanda.R
import kotlinx.coroutines.delay

private class Tab(val route: String, val label: Int, val icon: Int)

private val TABS = listOf(
    Tab(Routes.HOME, R.string.tab_home, R.drawable.ic_home),
    Tab(Routes.COMMANDS, R.string.tab_commands, R.drawable.ic_commands),
    Tab(Routes.HISTORY, R.string.tab_history, R.drawable.ic_history),
    Tab(Routes.SETTINGS, R.string.tab_settings, R.drawable.ic_settings),
)

private fun NavHostController.openTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = false }
        launchSingleTop = true
    }
}

@Composable
fun AppRoot(viewModel: MainViewModel) {
    val navigation = rememberNavController()
    val context = LocalContext.current
    val entry by navigation.currentBackStackEntryAsState()

    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.engine.toggleListening() else navigation.openTab(Routes.SETUP)
    }
    val talk = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.engine.toggleListening()
        } else {
            microphone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Requests from the floating character and the Quick Settings tile.
    val listenRequested by viewModel.visibility.listenRequested.collectAsStateWithLifecycle()
    val visible by viewModel.visibility.activityVisible.collectAsStateWithLifecycle()
    LaunchedEffect(listenRequested, visible) {
        if (listenRequested && visible) {
            navigation.openTab(Routes.HOME)
            delay(FOCUS_DELAY_MS)
            viewModel.visibility.listenRequested.value = false
            if (!viewModel.engine.state.value.listening) talk()
        }
    }
    val requestedScreen by viewModel.visibility.openScreen.collectAsStateWithLifecycle()
    LaunchedEffect(requestedScreen) {
        requestedScreen?.let {
            viewModel.visibility.openScreen.value = null
            navigation.openTab(it)
        }
    }

    val request by viewModel.confirmations.pending.collectAsStateWithLifecycle()
    request?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.confirmations.respond(pending.id, false) },
            title = { Text(pending.title) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(pending.detail) } },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.confirmations.respond(pending.id, true) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.confirmations.respond(pending.id, false) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                for (tab in TABS) {
                    NavigationBarItem(
                        selected = entry?.destination?.route == tab.route,
                        onClick = { navigation.openTab(tab.route) },
                        icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                        label = { Text(stringResource(tab.label)) },
                    )
                }
            }
        },
    ) { padding ->
        // The app draws edge to edge, so it has to make room for the keyboard itself.
        NavHost(
            navigation,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding(),
        ) {
            composable(Routes.HOME) {
                HomeScreen(viewModel, onTalk = { talk() }, onSetup = { navigation.navigate(Routes.SETUP) })
            }
            composable(Routes.COMMANDS) { CommandsScreen(viewModel) { navigation.openTab(Routes.HOME) } }
            composable(Routes.HISTORY) { HistoryScreen(viewModel) }
            composable(Routes.SETTINGS) { SettingsScreen(viewModel) { navigation.navigate(Routes.SETUP) } }
            composable(Routes.SETUP) { SetupScreen() }
        }
    }
}

private const val FOCUS_DELAY_MS = 350L
