package app.spanda.tools

import android.app.ActivityManager
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.Formatter
import android.view.KeyEvent
import app.spanda.R
import app.spanda.assistant.RunScope
import app.spanda.assistant.ToolResult
import app.spanda.character.CharacterHub
import app.spanda.core.nlu.Command
import app.spanda.core.nlu.TimeParser
import app.spanda.core.safety.SafetyPolicy
import app.spanda.core.text.FuzzyMatcher
import app.spanda.core.text.MatchResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class PhoneTools @Inject constructor(
    @ApplicationContext private val context: Context,
    private val hub: CharacterHub,
) {
    private fun say(id: Int, vararg args: Any) = ToolResult(context.getString(id, *args))

    private fun fail(id: Int, vararg args: Any) = ToolResult(context.getString(id, *args), ok = false)

    private fun opened(ok: Boolean, id: Int, vararg args: Any) =
        if (ok) say(id, *args) else fail(R.string.no_app_for_that)

    suspend fun run(tool: PhoneTool, command: Command, run: RunScope): ToolResult = when (tool) {
        PhoneTool.open_app -> openApp(command["app"].orEmpty(), run)
        PhoneTool.flashlight -> flashlight(command["state"] == "on")
        PhoneTool.volume -> volume(command)
        PhoneTool.brightness -> brightness(command)
        PhoneTool.media -> media(command["action"].orEmpty())
        PhoneTool.open_panel -> openPanel(command["panel"].orEmpty())
        PhoneTool.phone_status -> status(command["topic"].orEmpty())
        PhoneTool.set_alarm -> alarm(command["time"].orEmpty())
        PhoneTool.set_timer -> timer(command["duration"].orEmpty())
        PhoneTool.open_camera -> camera(command["mode"].orEmpty())
        PhoneTool.navigate -> {
            val place = command["place"].orEmpty()
            opened(
                context.launch(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(place)}"))) ||
                    context.launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(place)}"))),
                R.string.opening_map,
                place,
            )
        }
        PhoneTool.find_nearby -> {
            val place = command["place"].orEmpty()
            opened(
                context.launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(place)}"))),
                R.string.opening_map,
                place,
            )
        }
        PhoneTool.web_search -> {
            val query = command["query"].orEmpty()
            opened(
                context.launchFirst(
                    Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query),
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=${Uri.encode(query)}")),
                ),
                R.string.searching,
                query,
            )
        }
        PhoneTool.youtube_search -> {
            val query = command["query"].orEmpty()
            val web = Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
            opened(
                context.launchFirst(
                    Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube")
                        .putExtra(SearchManager.QUERY, query),
                    Intent(Intent.ACTION_VIEW, web),
                ),
                R.string.searching_youtube,
                query,
            )
        }
    }

    private data class InstalledApp(val label: String, val packageName: String, val activity: String)

    private suspend fun installedApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val manager = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        manager.queryIntentActivities(launcher, 0).map {
            InstalledApp(it.loadLabel(manager).toString(), it.activityInfo.packageName, it.activityInfo.name)
        }.filter { it.packageName != context.packageName }
    }

    private suspend fun openApp(name: String, run: RunScope): ToolResult {
        val app = when (val match = FuzzyMatcher.best(name, installedApps()) { it.label }) {
            MatchResult.NotFound -> return fail(R.string.app_not_found, name)
            is MatchResult.Ambiguous ->
                return fail(R.string.which_one, match.choices.joinToString(", ") { it.label })
            is MatchResult.Found -> match.item
        }
        if (SafetyPolicy.isBlockedApp(app.packageName, app.label)) return fail(R.string.app_blocked, app.label)
        run.step(context.getString(R.string.step_opening, app.label))
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(app.packageName, app.activity)
            .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return opened(context.launch(intent), R.string.opening, app.label)
    }

    private fun flashlight(on: Boolean): ToolResult {
        val cameras = context.getSystemService(CameraManager::class.java)
        val id = cameras.cameraIdList.firstOrNull {
            cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return fail(R.string.no_flashlight)
        return try {
            cameras.setTorchMode(id, on)
            say(if (on) R.string.flashlight_on else R.string.flashlight_off)
        } catch (_: android.hardware.camera2.CameraAccessException) {
            fail(R.string.flashlight_busy)
        }
    }

    private fun volume(command: Command): ToolResult {
        val audio = context.getSystemService(AudioManager::class.java)
        val stream = AudioManager.STREAM_MUSIC
        val max = audio.getStreamMaxVolume(stream)
        val flags = AudioManager.FLAG_SHOW_UI
        when (command["action"]) {
            "up" -> repeat(2) { audio.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, flags) }
            "down" -> repeat(2) { audio.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, flags) }
            "mute" -> audio.setStreamVolume(stream, 0, flags)
            "max" -> audio.setStreamVolume(stream, max, flags)
            else -> {
                val percent = percent(command["level"]) ?: return fail(R.string.not_understood)
                audio.setStreamVolume(stream, Math.round(max * percent / 100f), flags)
            }
        }
        return say(R.string.volume_now, audio.getStreamVolume(stream) * 100 / max)
    }

    private fun percent(text: String?): Int? =
        text?.removeSuffix("%")?.trim()?.let(TimeParser::number)?.takeIf { it in 0..100 }

    private fun brightness(command: Command): ToolResult {
        if (!Settings.System.canWrite(context)) {
            context.launch(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")),
            )
            return fail(R.string.need_write_settings)
        }
        val resolver = context.contentResolver
        val now = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128) * 100 / 255
        val target = when (command["action"]) {
            "up" -> now + 20
            "down" -> now - 20
            "max" -> 100
            "min" -> 5
            else -> percent(command["level"]) ?: return fail(R.string.not_understood)
        }.coerceIn(2, 100)
        Settings.System.putInt(
            resolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
        )
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, target * 255 / 100)
        return say(R.string.brightness_set, target)
    }

    private fun media(action: String): ToolResult {
        val code = when (action) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            else -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return say(R.string.media_sent)
    }

    /** Android does not let ordinary apps flip these switches, so the right panel is opened. */
    private fun openPanel(panel: String): ToolResult {
        val wireless = Intent(Settings.ACTION_WIRELESS_SETTINGS)
        val ok = when (panel) {
            "wifi" -> if (Build.VERSION.SDK_INT >= 29) {
                context.launchFirst(Intent(Settings.Panel.ACTION_WIFI), Intent(Settings.ACTION_WIFI_SETTINGS))
            } else {
                context.launch(Intent(Settings.ACTION_WIFI_SETTINGS))
            }
            "bluetooth" -> context.launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            "hotspot" -> context.launchFirst(Intent("android.settings.TETHER_SETTINGS"), wireless)
            "airplane" -> context.launchFirst(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), wireless)
            "location" -> context.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            else -> context.launch(Intent(Settings.ACTION_SETTINGS))
        }
        return opened(ok, R.string.panel_opened)
    }

    private fun status(topic: String): ToolResult {
        val parts = mutableListOf<String>()
        fun wants(name: String) = topic == name || topic == "all"
        if (wants("battery")) {
            val battery = context.getSystemService(BatteryManager::class.java)
            val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val surroundings = hub.pose.value
            parts += context.getString(R.string.status_battery, level)
            if (surroundings.id == "charging") parts += context.getString(R.string.status_charging)
        }
        if (wants("storage")) {
            val stat = StatFs(Environment.getDataDirectory().path)
            parts += context.getString(
                R.string.status_storage,
                Formatter.formatShortFileSize(context, stat.availableBytes),
                Formatter.formatShortFileSize(context, stat.totalBytes),
            )
        }
        if (wants("memory")) {
            val info = ActivityManager.MemoryInfo()
            context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
            parts += context.getString(
                R.string.status_memory,
                Formatter.formatShortFileSize(context, info.availMem),
                Formatter.formatShortFileSize(context, info.totalMem),
            )
        }
        if (wants("network")) {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val capabilities = manager.activeNetwork?.let { manager.getNetworkCapabilities(it) }
            val kind = when {
                capabilities == null -> R.string.network_none
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> R.string.network_wifi
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> R.string.network_mobile
                else -> R.string.network_other
            }
            parts += context.getString(kind)
            parts += context.getString(if (hub.online.value) R.string.internet_working else R.string.internet_not_working)
        }
        return if (parts.isEmpty()) fail(R.string.not_understood) else ToolResult(parts.joinToString(" "))
    }

    private fun alarm(text: String): ToolResult {
        val time = TimeParser.clockTime(text) ?: return fail(R.string.not_understood)
        val now = Calendar.getInstance()
        val minutes = TimeParser.minutesUntil(time, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))
        val at = (now.clone() as Calendar).apply { add(Calendar.MINUTE, minutes) }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, at.get(Calendar.HOUR_OF_DAY))
            .putExtra(AlarmClock.EXTRA_MINUTES, at.get(Calendar.MINUTE))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val spoken = String.format(
            Locale.US,
            "%d:%02d %s",
            at.get(Calendar.HOUR).let { if (it == 0) 12 else it },
            at.get(Calendar.MINUTE),
            if (at.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM",
        )
        return opened(context.launch(intent), R.string.alarm_requested, spoken)
    }

    private fun timer(text: String): ToolResult {
        val seconds = TimeParser.durationSeconds(text) ?: return fail(R.string.not_understood)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return opened(context.launch(intent), R.string.timer_requested, text)
    }

    /** Opens the phone's own camera. The person presses the shutter. */
    private fun camera(mode: String): ToolResult {
        val action = if (mode == "video") MediaStore.INTENT_ACTION_VIDEO_CAMERA
        else MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
        val id = if (mode == "selfie") R.string.camera_selfie else R.string.camera_open
        return opened(context.launch(Intent(action)), id)
    }
}
