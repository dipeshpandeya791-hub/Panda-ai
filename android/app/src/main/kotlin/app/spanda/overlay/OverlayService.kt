package app.spanda.overlay

import android.Manifest
import android.animation.ValueAnimator
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.spanda.R
import app.spanda.assistant.AppVisibility
import app.spanda.assistant.AssistantEngine
import app.spanda.assistant.AssistantState
import app.spanda.assistant.ConfirmRequest
import app.spanda.assistant.Confirmations
import app.spanda.character.CharacterHub
import app.spanda.character.CharacterView
import app.spanda.core.character.Pose
import app.spanda.data.SettingsStore
import app.spanda.ui.MainActivity
import app.spanda.ui.theme.SpandaTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The floating character. Runs only while its notification is visible. */
@AndroidEntryPoint
class OverlayService : Service(), TouchActions {
    @Inject lateinit var settingsStore: SettingsStore
    @Inject lateinit var hub: CharacterHub
    @Inject lateinit var engine: AssistantEngine
    @Inject lateinit var confirmations: Confirmations
    @Inject lateinit var visibility: AppVisibility

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windows: WindowManager

    private class OverlayWindow(val root: View, val params: WindowManager.LayoutParams, val owner: ServiceViewOwner)

    private var character: OverlayWindow? = null
    private var bubble: OverlayWindow? = null
    private var confirm: OverlayWindow? = null
    private var menu: OverlayWindow? = null

    private var microphoneActive = false
    private var dragStartX = 0
    private var dragStartY = 0
    private var snap: ValueAnimator? = null
    private var fadeJob: Job? = null
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windows = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android requires the notification right away, even if we are about to stop.
        if (!goForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_STOP -> engine.stopAll()
            ACTION_HIDE -> {
                hide()
                return START_NOT_STICKY
            }
        }
        // Never run unseen: without notifications the person could not tell it is running.
        if (!Settings.canDrawOverlays(this) || !NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!started) {
            started = true
            scope.launch {
                val saved = settingsStore.current()
                showCharacter(saved.overlayX, saved.overlayY, dp(saved.sizeDp))
                observe()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        visibility.overlayRunning.value = false
        scope.cancel()
        snap?.cancel()
        (character?.root as? TouchSurface)?.dispose()
        listOf(menu, confirm, bubble, character).forEach(::remove)
        menu = null
        confirm = null
        bubble = null
        character = null
        // A question that can no longer be shown counts as "no".
        if (!visibility.activityVisible.value) confirmations.cancel()
        super.onDestroy()
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun goForeground(): Boolean {
        val wantsMicrophone = Build.VERSION.SDK_INT >= 30 && granted(Manifest.permission.RECORD_AUDIO)
        if (wantsMicrophone && tryForeground(withMicrophone = true)) {
            microphoneActive = true
            return true
        }
        val ok = tryForeground(withMicrophone = false)
        // Before Android 11 a foreground service needs no microphone type.
        microphoneActive = ok && Build.VERSION.SDK_INT < 30 && granted(Manifest.permission.RECORD_AUDIO)
        return ok
    }

    private fun tryForeground(withMicrophone: Boolean): Boolean {
        var type = 0
        if (Build.VERSION.SDK_INT >= 34) type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        if (withMicrophone && Build.VERSION.SDK_INT >= 30) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            // Android refuses microphone services started from the background.
            false
        }
    }

    private fun notification(): android.app.Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_floating), NotificationManager.IMPORTANCE_LOW),
        )
        fun service(action: String, code: Int) = PendingIntent.getService(
            this,
            code,
            Intent(this, OverlayService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_spanda)
            .setContentTitle(getString(R.string.floating_title))
            .setContentText(getString(R.string.floating_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.stop), service(ACTION_STOP, 1))
            .addAction(0, getString(R.string.menu_hide), service(ACTION_HIDE, 2))
            .build()
    }

    private fun hide() {
        engine.stopAll()
        scope.launch {
            settingsStore.update { it.copy(floatingEnabled = false) }
            stopSelf()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun screenWidth() = resources.displayMetrics.widthPixels

    private fun screenHeight() = resources.displayMetrics.heightPixels

    private fun layoutParams(width: Int, height: Int, extraFlags: Int = 0) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            extraFlags,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private fun addWindow(
        root: FrameLayout,
        params: WindowManager.LayoutParams,
        content: @Composable () -> Unit,
    ): OverlayWindow? {
        val owner = ServiceViewOwner()
        owner.attachTo(root)
        root.addView(
            ComposeView(this).apply {
                setContent {
                    val settings by settingsStore.state.collectAsState()
                    SpandaTheme(settings.theme, settings.dynamicColor, settings.character) { content() }
                }
            },
        )
        return try {
            windows.addView(root, params)
            OverlayWindow(root, params, owner)
        } catch (_: WindowManager.BadTokenException) {
            owner.destroy()
            null
        } catch (_: SecurityException) {
            owner.destroy()
            null
        }
    }

    private fun remove(window: OverlayWindow?) {
        if (window == null) return
        if (window.root.isAttachedToWindow) windows.removeViewImmediate(window.root)
        window.owner.destroy()
    }

    private fun update(window: OverlayWindow) {
        if (window.root.isAttachedToWindow) windows.updateViewLayout(window.root, window.params)
    }

    private fun showCharacter(savedX: Int, savedY: Int, size: Int) {
        val surface = TouchSurface(this, this)
        surface.contentDescription = getString(R.string.character_description)
        val params = layoutParams(size, size).apply {
            x = if (savedX >= 0) savedX else screenWidth() - size
            y = if (savedY >= 0) savedY else screenHeight() / 3
            x = x.coerceIn(0, max(0, screenWidth() - size))
            y = y.coerceIn(0, max(0, screenHeight() - size))
        }
        character = addWindow(surface, params) {
            val settings by settingsStore.state.collectAsState()
            val pose by hub.pose.collectAsState()
            val screenOn by hub.screenOn.collectAsState()
            CharacterView(
                character = settings.character,
                skin = settings.skin,
                pose = pose,
                mouth = { hub.mouth.value },
                micLevel = { hub.micLevel.value },
                animate = screenOn,
                description = stringResource(R.string.character_description),
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (character == null) {
            stopSelf()
        } else {
            visibility.overlayRunning.value = true
        }
    }

    private fun observe() {
        scope.launch {
            settingsStore.state.map { it.sizeDp }.distinctUntilChanged().collect { size ->
                val window = character ?: return@collect
                window.params.width = dp(size)
                window.params.height = dp(size)
                clamp(window)
                update(window)
            }
        }
        // Fade after a few quiet seconds, return to full strength when something happens.
        fadeJob = scope.launch {
            combine(hub.pose, settingsStore.state) { pose, settings -> pose to settings }
                .collectLatest { (pose, settings) ->
                    setAlpha(settings.opacity)
                    if (settings.fadeWhenIdle && (pose == Pose.IDLE || pose == Pose.SLEEPING)) {
                        delay(FADE_AFTER_MS)
                        setAlpha(settings.opacity * IDLE_ALPHA)
                    }
                }
        }
        scope.launch {
            combine(engine.state, visibility.activityVisible, confirmations.pending) { state, visible, request ->
                // The bubble must never cover the confirmation buttons.
                Triple(state, visible, request != null)
            }.distinctUntilChanged().collectLatest { (state, visible, asking) -> showBubble(state, visible, asking) }
        }
        scope.launch {
            combine(confirmations.pending, visibility.activityVisible) { request, visible ->
                if (visible) null else request
            }.distinctUntilChanged().collect(::showConfirm)
        }
    }

    private fun setAlpha(alpha: Float) {
        val window = character ?: return
        window.params.alpha = alpha.coerceIn(0.25f, 1f)
        update(window)
    }

    private val bubbleState = mutableStateOf(AssistantState())
    private val bubbleHasStop = mutableStateOf(false)
    private var dismissedReply = 0L

    private suspend fun showBubble(state: AssistantState, activityVisible: Boolean, asking: Boolean) {
        val busy = state.listening || state.running
        val freshReply = state.reply.isNotBlank() && state.replyId != dismissedReply
        if (activityVisible || asking || (!busy && !freshReply)) {
            // The app screen shows the same information, so remember the reply as seen.
            if (activityVisible) dismissedReply = state.replyId
            remove(bubble)
            bubble = null
            return
        }
        bubbleState.value = state
        bubbleHasStop.value = busy
        // While only showing a finished reply, touches pass through to the app underneath.
        val passThrough = !busy
        val flags = if (passThrough) WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else 0
        val existing = bubble
        val params = existing?.params ?: layoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
        )
        params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or flags
        // Android 12+ blocks touches under a see-through window unless it is at most this opaque.
        params.alpha = if (passThrough && Build.VERSION.SDK_INT >= 31) PASS_THROUGH_ALPHA else 1f
        placeBeside(params)
        if (existing == null) {
            bubble = addWindow(FrameLayout(this), params) {
                BubbleContent(bubbleState.value, bubbleHasStop.value) { engine.stopAll() }
            }
        } else {
            update(existing)
        }
        if (!busy) {
            delay(BUBBLE_BASE_MS + state.reply.length * BUBBLE_PER_CHAR_MS)
            dismissedReply = state.replyId
            remove(bubble)
            bubble = null
        }
    }

    /** Below the character in the top half of the screen, above it in the bottom half. */
    private fun placeBeside(params: WindowManager.LayoutParams) {
        val anchor = character?.params ?: return
        val onRight = anchor.x + anchor.width / 2 > screenWidth() / 2
        val inTop = anchor.y < screenHeight() / 2
        params.gravity = (if (inTop) Gravity.TOP else Gravity.BOTTOM) or (if (onRight) Gravity.END else Gravity.START)
        params.x = 0
        params.y = if (inTop) anchor.y + anchor.height else screenHeight() - anchor.y
    }

    private fun showConfirm(request: ConfirmRequest?) {
        remove(confirm)
        confirm = null
        if (request == null) return
        closeMenu()
        val params = layoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
        ).apply { gravity = Gravity.CENTER }
        val root = FrameLayout(this)
        // Refuse taps while another window covers the buttons.
        root.filterTouchesWhenObscured = true
        confirm = addWindow(root, params) {
            ConfirmContent(request) { approved -> confirmations.respond(request.id, approved) }
        }
        if (confirm == null) confirmations.respond(request.id, false)
    }

    private fun closeMenu() {
        remove(menu)
        menu = null
    }

    override fun onTaps(count: Int) {
        closeMenu()
        when (count) {
            1 -> talk()
            2 -> openApp(null)
            else -> engine.stopAll()
        }
    }

    private fun talk() {
        hub.interact()
        if (microphoneActive || engine.state.value.listening) {
            engine.toggleListening()
        } else {
            // Without a microphone-type service Android only lets a visible app listen.
            visibility.listenRequested.value = true
            openApp(null)
        }
    }

    private fun openApp(screen: String?) {
        visibility.openScreen.value = screen
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onLongPress() {
        closeMenu()
        val params = layoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
        )
        placeBeside(params)
        val root = object : FrameLayout(this) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    post { closeMenu() }
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }
        }
        menu = addWindow(root, params) {
            val settings by settingsStore.state.collectAsState()
            MenuContent(muted = !settings.speakReplies) { choice ->
                // Posted so the window is not removed while it is still handling the tap.
                root.post { choose(choice) }
            }
        }
    }

    private fun choose(choice: MenuChoice) {
        closeMenu()
        when (choice) {
            MenuChoice.MUTE -> scope.launch {
                settingsStore.update { it.copy(speakReplies = !it.speakReplies) }
            }
            MenuChoice.SLEEP -> {
                engine.stopAll()
                hub.sleep()
            }
            MenuChoice.HIDE -> hide()
            MenuChoice.STOP -> engine.stopAll()
            MenuChoice.SETTINGS -> openApp(app.spanda.ui.Routes.SETTINGS)
        }
    }

    override fun onDragStart() {
        closeMenu()
        snap?.cancel()
        val params = character?.params ?: return
        dragStartX = params.x
        dragStartY = params.y
    }

    override fun onDrag(dx: Int, dy: Int) {
        val window = character ?: return
        window.params.x = dragStartX + dx
        window.params.y = dragStartY + dy
        clamp(window)
        update(window)
    }

    /** Carries on in the direction of the throw, then settles against the nearest side. */
    override fun onDragEnd(velocityX: Float, velocityY: Float) {
        val window = character ?: return
        val params = window.params
        val projectedX = params.x + velocityX * INERTIA_SECONDS
        val maxX = max(0, screenWidth() - params.width)
        val maxY = max(0, screenHeight() - params.height)
        val targetX = if (projectedX + params.width / 2f < screenWidth() / 2f) 0 else maxX
        val targetY = (params.y + velocityY * INERTIA_SECONDS).roundToInt().coerceIn(0, maxY)
        val startX = params.x
        val startY = params.y
        snap = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SNAP_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                params.x = (startX + (targetX - startX) * t).roundToInt()
                params.y = (startY + (targetY - startY) * t).roundToInt()
                update(window)
            }
            start()
        }
        scope.launch { settingsStore.update { it.copy(overlayX = targetX, overlayY = targetY) } }
    }

    private fun clamp(window: OverlayWindow) {
        val params = window.params
        params.x = params.x.coerceIn(0, max(0, screenWidth() - params.width))
        params.y = params.y.coerceIn(0, max(0, screenHeight() - params.height))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        closeMenu()
        val window = character ?: return
        clamp(window)
        update(window)
    }

    companion object {
        private const val CHANNEL = "floating"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "app.spanda.overlay.STOP"
        private const val ACTION_HIDE = "app.spanda.overlay.HIDE"
        private const val FADE_AFTER_MS = 6000L
        private const val IDLE_ALPHA = 0.6f
        private const val PASS_THROUGH_ALPHA = 0.8f
        private const val BUBBLE_BASE_MS = 5000L
        private const val BUBBLE_PER_CHAR_MS = 50L
        private const val INERTIA_SECONDS = 0.12f
        private const val SNAP_MS = 260L

        /** Call while the app is on screen so the microphone can be included. */
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, OverlayService::class.java))
            } catch (_: IllegalStateException) {
                // Android does not allow it from the background; it starts when the app is opened.
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}
