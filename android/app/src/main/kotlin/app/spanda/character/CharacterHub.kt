package app.spanda.character

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import app.spanda.core.character.Activity
import app.spanda.core.character.CharacterBrain
import app.spanda.core.character.Mood
import app.spanda.core.character.Pose
import app.spanda.core.character.Surroundings
import app.spanda.data.SettingsStore
import app.spanda.di.AppScope
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Feeds phone events into the character's brain and publishes what to draw. */
@Singleton
class CharacterHub @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsStore,
    @AppScope private val scope: CoroutineScope,
) {
    private val brain = CharacterBrain()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    private val poseState = MutableStateFlow(Pose.IDLE)
    val pose: StateFlow<Pose> = poseState.asStateFlow()

    private val onlineState = MutableStateFlow(true)
    val online: StateFlow<Boolean> = onlineState.asStateFlow()

    private val screenState = MutableStateFlow(true)
    val screenOn: StateFlow<Boolean> = screenState.asStateFlow()

    private val reconnected = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val backOnline: SharedFlow<Unit> = reconnected.asSharedFlow()

    val mouth = MutableStateFlow<String?>(null)
    val micLevel = MutableStateFlow(0f)

    private var capabilities: NetworkCapabilities? = null
    private var treatAsOnline = false
    private var started = false

    private fun now() = SystemClock.elapsedRealtime()

    fun start() {
        if (started) return
        started = true
        screenState.value = context.getSystemService(PowerManager::class.java).isInteractive
        capabilities = connectivity.activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
        applyNetwork()
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                scope.launch {
                    capabilities = networkCapabilities
                    applyNetwork()
                }
            }

            override fun onLost(network: Network) {
                scope.launch {
                    capabilities = null
                    applyNetwork()
                }
            }
        })
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        val sticky = ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        if (sticky?.action == Intent.ACTION_BATTERY_CHANGED) applyBattery(sticky)
        scope.launch {
            settings.state.map { it.treatNetworkAsOnline }.distinctUntilChanged().collect {
                treatAsOnline = it
                applyNetwork()
            }
        }
        scope.launch {
            var ticks = 0
            while (true) {
                if (screenState.value) {
                    if (ticks++ % MUSIC_CHECK_TICKS == 0) {
                        val speaking = brain.pose(now()) == Pose.SPEAKING
                        change(brain.surroundings.copy(musicPlaying = !speaking && audio.isMusicActive))
                    }
                    publish()
                    delay(TICK_MS)
                } else {
                    delay(SCREEN_OFF_TICK_MS)
                }
            }
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> applyBattery(intent)
                Intent.ACTION_SCREEN_ON -> {
                    screenState.value = true
                    change(brain.surroundings.copy(screenOn = true))
                }
                Intent.ACTION_SCREEN_OFF -> {
                    screenState.value = false
                    change(brain.surroundings.copy(screenOn = false))
                }
            }
        }
    }

    private fun applyBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val max = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        change(
            brain.surroundings.copy(
                batteryPercent = if (level >= 0 && max > 0) level * 100 / max else 100,
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL,
                batteryTemperatureC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250) / 10f,
            ),
        )
    }

    /** "Online" means Android has checked that the internet really works, not just that Wi-Fi is joined. */
    private fun applyNetwork() {
        val current = capabilities
        val isOnline = current != null &&
            current.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (treatAsOnline || current.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
        val was = onlineState.value
        onlineState.value = isOnline
        change(brain.surroundings.copy(online = isOnline))
        if (started && !was && isOnline) reconnected.tryEmit(Unit)
    }

    private fun change(surroundings: Surroundings) {
        brain.update(surroundings, now())
        publish()
    }

    private fun publish() {
        poseState.value = brain.pose(now())
    }

    fun setActivity(activity: Activity) {
        brain.setActivity(activity, now())
        if (activity != Activity.SPEAKING) mouth.value = null
        if (activity != Activity.LISTENING) micLevel.value = 0f
        publish()
    }

    fun interact() {
        brain.interact(now())
        publish()
    }

    fun react(mood: Mood) {
        brain.react(mood, now())
        publish()
    }

    fun sleep() {
        brain.sleepNow()
        publish()
    }

    private companion object {
        const val TICK_MS = 200L
        const val SCREEN_OFF_TICK_MS = 5000L
        const val MUSIC_CHECK_TICKS = 8
    }
}
