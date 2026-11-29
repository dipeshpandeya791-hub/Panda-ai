package app.spanda.system

import android.Manifest
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.spanda.R
import app.spanda.automation.SpandaAccessibilityService
import app.spanda.automation.SpandaNotificationListener
import app.spanda.tools.launch

/** One line of the setup health check. */
enum class SetupItem(
    val title: Int,
    val why: Int,
    /** Asked with Android's own pop-up when set. */
    val permission: String? = null,
    /** Shown and accepted before the settings page opens. */
    val disclosure: Int? = null,
) {
    MICROPHONE(R.string.setup_mic, R.string.setup_mic_why, Manifest.permission.RECORD_AUDIO),
    NOTIFICATIONS(R.string.setup_notifications, R.string.setup_notifications_why),
    OVERLAY(R.string.setup_overlay, R.string.setup_overlay_why),
    ACCESSIBILITY(
        R.string.setup_accessibility,
        R.string.setup_accessibility_why,
        disclosure = R.string.disclosure_accessibility,
    ),
    NOTIFICATION_ACCESS(
        R.string.setup_notification_access,
        R.string.setup_notification_access_why,
        disclosure = R.string.disclosure_notifications,
    ),
    CONTACTS(R.string.setup_contacts, R.string.setup_contacts_why, Manifest.permission.READ_CONTACTS),
    PHONE(R.string.setup_phone, R.string.setup_phone_why, Manifest.permission.CALL_PHONE),
    SMS(R.string.setup_sms, R.string.setup_sms_why, Manifest.permission.SEND_SMS),
    MODIFY_SETTINGS(R.string.setup_write_settings, R.string.setup_write_settings_why),
    EXACT_ALARMS(R.string.setup_exact_alarms, R.string.setup_exact_alarms_why),
    BATTERY(R.string.setup_battery, R.string.setup_battery_why);

    val applies: Boolean get() = this != EXACT_ALARMS || Build.VERSION.SDK_INT >= 31

    fun isDone(context: Context): Boolean {
        fun granted(name: String) = ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED
        return when (this) {
            MICROPHONE, CONTACTS, PHONE, SMS -> granted(permission!!)
            NOTIFICATIONS -> NotificationManagerCompat.from(context).areNotificationsEnabled()
            OVERLAY -> Settings.canDrawOverlays(context)
            ACCESSIBILITY -> SpandaAccessibilityService.isEnabled(context)
            NOTIFICATION_ACCESS -> SpandaNotificationListener.isEnabled(context)
            MODIFY_SETTINGS -> Settings.System.canWrite(context)
            EXACT_ALARMS -> Build.VERSION.SDK_INT < 31 ||
                context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
            BATTERY -> context.getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(context.packageName)
        }
    }

    /** Settings pages to try, best first. The app's own details page is always the last resort. */
    fun settingsIntents(context: Context): List<Intent> {
        val own = Uri.parse("package:${context.packageName}")
        val specific = when (this) {
            MICROPHONE, CONTACTS, PHONE, SMS -> emptyList()
            NOTIFICATIONS -> listOf(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
            OVERLAY -> listOf(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, own))
            ACCESSIBILITY -> listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            NOTIFICATION_ACCESS -> listOf(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            MODIFY_SETTINGS -> listOf(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, own))
            EXACT_ALARMS ->
                if (Build.VERSION.SDK_INT >= 31) listOf(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, own))
                else emptyList()
            BATTERY -> listOf(
                @Suppress("BatteryLife")
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, own),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            )
        }
        return specific + appDetails(context)
    }
}

fun appDetails(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

fun Context.openFirstAvailable(intents: List<Intent>): Boolean = intents.any { launch(it) }

/**
 * Xiaomi, Redmi and POCO phones have extra switches that Android cannot report, so these
 * are never shown as passed or failed. Their settings pages differ between versions.
 */
object Xiaomi {
    fun isThisPhone(): Boolean {
        val maker = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return listOf("xiaomi", "redmi", "poco").any { it in maker }
    }

    fun autostartIntent(): Intent = Intent().setComponent(
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
    )

    fun batteryIntent(context: Context): Intent = Intent()
        .setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
        .putExtra("package_name", context.packageName)
        .putExtra("package_label", context.getString(R.string.app_name))

    /** Returns false when the special page is missing and the app details page was opened instead. */
    fun open(context: Context, special: Intent?): Boolean {
        if (special != null && special.resolveActivity(context.packageManager) != null && context.launch(special)) {
            return true
        }
        context.launch(appDetails(context))
        return false
    }
}
