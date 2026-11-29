package app.spanda.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import app.spanda.data.Reminder
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(@ApplicationContext private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    private fun pendingIntent(id: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        // The data address makes every reminder's intent distinct.
        Intent(context, ReminderReceiver::class.java)
            .setData(Uri.parse("spanda://reminder/$id"))
            .putExtra(ReminderReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Returns false when Android only allows an approximate time. */
    fun schedule(reminder: Reminder): Boolean {
        val at = maxOf(reminder.dueAt, System.currentTimeMillis() + 1000)
        val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        if (exact) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(reminder.id))
                return true
            } catch (_: SecurityException) {
                // The permission was withdrawn just now; fall back to an approximate alarm.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(reminder.id))
        return false
    }

    fun cancel(id: Long) = alarms.cancel(pendingIntent(id))

    fun notificationsAllowed(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()
}
