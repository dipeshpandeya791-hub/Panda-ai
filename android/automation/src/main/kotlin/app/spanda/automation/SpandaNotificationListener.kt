package app.spanda.automation

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import app.spanda.core.safety.SafetyPolicy

data class SpokenNotification(val app: String, val title: String, val text: String)

/** Reads notifications only when asked. Nothing is stored. */
class SpandaNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
    }

    override fun onListenerDisconnected() {
        instance = null
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    private fun snapshot(limit: Int): List<SpokenNotification> {
        val posted = try {
            activeNotifications.orEmpty()
        } catch (_: SecurityException) {
            return emptyList()
        }
        return posted.asSequence()
            .filter { it.packageName != packageName && !it.isOngoing }
            .filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            .sortedByDescending { it.postTime }
            .mapNotNull { entry ->
                val label = try {
                    packageManager.getApplicationLabel(packageManager.getApplicationInfo(entry.packageName, 0)).toString()
                } catch (_: PackageManager.NameNotFoundException) {
                    entry.packageName
                }
                // Banking and payment alerts stay private.
                if (SafetyPolicy.isBlockedApp(entry.packageName, label)) return@mapNotNull null
                val extras = entry.notification.extras
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
                if (title.isBlank() && text.isBlank()) return@mapNotNull null
                val safe = SafetyPolicy.redact("$title\n$text").split("\n", limit = 2)
                SpokenNotification(label, safe[0], safe.getOrElse(1) { "" })
            }
            .take(limit)
            .toList()
    }

    companion object {
        @Volatile
        private var instance: SpandaNotificationListener? = null

        /** Null when notification access is off. */
        fun recent(limit: Int = 5): List<SpokenNotification>? = instance?.snapshot(limit)

        fun isEnabled(context: Context): Boolean {
            val own = ComponentName(context, SpandaNotificationListener::class.java)
            val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == own }
        }
    }
}
