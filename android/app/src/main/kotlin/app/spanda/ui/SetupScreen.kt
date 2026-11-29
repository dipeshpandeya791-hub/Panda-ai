package app.spanda.ui

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.spanda.R
import app.spanda.system.SetupItem
import app.spanda.system.Xiaomi
import app.spanda.system.appDetails
import app.spanda.system.openFirstAvailable
import app.spanda.tools.launch

/** The health check: what works now, what is missing, and a button to fix each thing. */
@Composable
fun SetupScreen() {
    val context = LocalContext.current
    val activity: Activity? = LocalActivity.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    var disclosing by remember { mutableStateOf<SetupItem?>(null) }
    var asking by rememberSaveable { mutableStateOf<SetupItem?>(null) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh++
        val item = asking
        asking = null
        val name = item?.permission ?: Manifest.permission.POST_NOTIFICATIONS
        // Android stops showing the pop-up after two refusals, so open settings instead.
        if (!granted && item != null && activity != null && !activity.shouldShowRequestPermissionRationale(name)) {
            context.openFirstAvailable(item.settingsIntents(context))
        }
    }

    fun fix(item: SetupItem) {
        val runtime = when {
            item.permission != null -> item.permission
            item == SetupItem.NOTIFICATIONS && Build.VERSION.SDK_INT >= 33 -> Manifest.permission.POST_NOTIFICATIONS
            else -> null
        }
        when {
            runtime != null -> {
                asking = item
                permission.launch(runtime)
            }
            item.disclosure != null -> disclosing = item
            else -> context.openFirstAvailable(item.settingsIntents(context))
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle(stringResource(R.string.setup_title))
        Text(stringResource(R.string.setup_intro))
        for (item in SetupItem.entries.filter { it.applies }) {
            val done = remember(refresh, item) { item.isDone(context) }
            val status = stringResource(if (done) R.string.status_ready else R.string.status_missing)
            SectionCard("$status ${stringResource(item.title)}") {
                Text(stringResource(item.why), style = MaterialTheme.typography.bodyMedium)
                if (!done) {
                    Button(onClick = { fix(item) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.fix))
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= 33) {
            SectionCard(stringResource(R.string.restricted_title)) {
                Text(stringResource(R.string.restricted_help))
                OutlinedButton(
                    onClick = { context.launch(appDetails(context)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.open_app_info)) }
            }
        }

        if (Xiaomi.isThisPhone()) {
            ScreenTitle(stringResource(R.string.xiaomi_title))
            Text(stringResource(R.string.xiaomi_intro))
            ManualStep(R.string.xiaomi_autostart, R.string.xiaomi_autostart_help) {
                Xiaomi.open(context, Xiaomi.autostartIntent())
            }
            ManualStep(R.string.xiaomi_battery, R.string.xiaomi_battery_help) {
                Xiaomi.open(context, Xiaomi.batteryIntent(context))
            }
            ManualStep(R.string.xiaomi_popup, R.string.xiaomi_popup_help) { Xiaomi.open(context, null) }
            ManualStep(R.string.xiaomi_lockscreen, R.string.xiaomi_lockscreen_help) { Xiaomi.open(context, null) }
            ManualStep(R.string.xiaomi_recents, R.string.xiaomi_recents_help, null)
        }
    }

    disclosing?.let { item ->
        AlertDialog(
            onDismissRequest = { disclosing = null },
            title = { Text(stringResource(item.title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(item.disclosure!!))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    disclosing = null
                    context.openFirstAvailable(item.settingsIntents(context))
                }) { Text(stringResource(R.string.i_agree)) }
            },
            dismissButton = {
                TextButton(onClick = { disclosing = null }) { Text(stringResource(R.string.not_now)) }
            },
        )
    }
}

@Composable
private fun ManualStep(title: Int, help: Int, open: (() -> Unit)?) {
    SectionCard(stringResource(title)) {
        Text(stringResource(help))
        if (open != null) {
            OutlinedButton(onClick = open, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.open_setting))
            }
        }
    }
}
