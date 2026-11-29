package app.spanda.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

/** Opens another app's screen. Returns false when nothing on the phone can handle it. */
fun Context.launch(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

fun Context.launchFirst(vararg intents: Intent): Boolean = intents.any { launch(it) }
