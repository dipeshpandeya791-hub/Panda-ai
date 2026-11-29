package app.spanda.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.spanda.core.safety.SafetyPolicy
import app.spanda.core.screen.ScreenNode
import app.spanda.core.screen.SelectorMatcher
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The only code that touches other apps' screens. Every entry point re-checks the safety
 * rules against the window that is in front at that moment. Screen text is returned as
 * data for showing or reading aloud; it is never parsed as a command and never stored.
 */
class SpandaAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        current.value = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        current.value = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        current.value = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    private class Target(val root: AccessibilityNodeInfo, val packageName: String)

    private fun guard(): ScreenResult<Target> {
        val root = rootInActiveWindow ?: return ScreenResult.Failed(ScreenFailure.HIDDEN_CONTENT)
        val name = root.packageName?.toString().orEmpty()
        // Never operate our own screens, so no command can press our confirmation button.
        if (name == packageName) return ScreenResult.Failed(ScreenFailure.OWN_APP)
        if (isBlocked(name)) return ScreenResult.Failed(ScreenFailure.BLOCKED_APP)
        return ScreenResult.Ok(Target(root, name))
    }

    private fun isBlocked(name: String): Boolean {
        if (SafetyPolicy.isProtectedSystemScreen(name)) return true
        val label = try {
            val info = packageManager.getApplicationInfo(name, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            ""
        }
        return SafetyPolicy.isBlockedApp(name, label)
    }

    private class Element(val info: AccessibilityNodeInfo, val node: ScreenNode)

    private fun isSensitive(node: AccessibilityNodeInfo): Boolean {
        val hint = if (Build.VERSION.SDK_INT >= 26) node.hintText else null
        // Only fields you can type into are judged by their hints; labels like "Change password" stay visible.
        if (node.isPassword) return true
        return node.isEditable && SafetyPolicy.isSensitiveField(false, hint, node.viewIdResourceName, node.contentDescription)
    }

    private fun elements(root: AccessibilityNodeInfo): List<Element> {
        val found = mutableListOf<Element>()
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > MAX_DEPTH || found.size >= MAX_NODES) return
            if (node.isVisibleToUser && !isSensitive(node)) {
                val text = node.text?.toString().orEmpty()
                val description = node.contentDescription?.toString().orEmpty()
                val viewId = node.viewIdResourceName.orEmpty()
                if (text.isNotBlank() || description.isNotBlank() || (node.isClickable && viewId.isNotBlank())) {
                    found += Element(node, ScreenNode(found.size, text, description, viewId, node.isClickable))
                }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it, depth + 1) }
        }
        visit(root, 0)
        return found
    }

    suspend fun perform(command: GlobalCommand): ScreenResult<Unit> {
        if (command == GlobalCommand.SCREENSHOT) {
            val blocked = rootInActiveWindow?.packageName?.toString()?.let { it != packageName && isBlocked(it) } == true
            if (blocked) return ScreenResult.Failed(ScreenFailure.BLOCKED_APP)
        }
        val action = when (command) {
            GlobalCommand.BACK -> GLOBAL_ACTION_BACK
            GlobalCommand.HOME -> GLOBAL_ACTION_HOME
            GlobalCommand.RECENTS -> GLOBAL_ACTION_RECENTS
            GlobalCommand.NOTIFICATIONS -> GLOBAL_ACTION_NOTIFICATIONS
            GlobalCommand.QUICK_SETTINGS -> GLOBAL_ACTION_QUICK_SETTINGS
            GlobalCommand.POWER_MENU -> GLOBAL_ACTION_POWER_DIALOG
            GlobalCommand.SPLIT_SCREEN -> GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
            GlobalCommand.SCREENSHOT ->
                if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_TAKE_SCREENSHOT
                else return ScreenResult.Failed(ScreenFailure.NOT_SUPPORTED)
            GlobalCommand.LOCK ->
                if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_LOCK_SCREEN
                else return ScreenResult.Failed(ScreenFailure.NOT_SUPPORTED)
        }
        return if (performGlobalAction(action)) ScreenResult.Ok(Unit) else ScreenResult.Failed(ScreenFailure.FAILED)
    }

    /** Visible text, top to bottom, with codes and card numbers hidden. */
    fun readScreen(): ScreenResult<List<String>> {
        val target = when (val result = guard()) {
            is ScreenResult.Failed -> return result
            is ScreenResult.Ok -> result.value
        }
        val lines = elements(target.root)
            .map { it.node.text.ifBlank { it.node.description }.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        if (lines.isEmpty()) return ScreenResult.Failed(ScreenFailure.HIDDEN_CONTENT)
        // Redact the whole screen together: the word "code" and the digits may be separate elements.
        return ScreenResult.Ok(SafetyPolicy.redact(lines.joinToString("\n")).split("\n"))
    }

    /**
     * Taps the element called [query], scrolling to find it. [confirm] is asked first when
     * the button could send, buy or delete something.
     */
    suspend fun tapText(query: String, confirm: suspend (label: String) -> Boolean): ScreenResult<String> {
        var scrolls = 0
        while (true) {
            val target = when (val result = guard()) {
                is ScreenResult.Failed -> return result
                is ScreenResult.Ok -> result.value
            }
            val all = elements(target.root)
            val match = SelectorMatcher.find(query, all.map { it.node })
            if (match != null) {
                var element = all[match.index]
                val label = match.text.ifBlank { match.description }.ifBlank { query }
                // Icon buttons often have no words, so the internal name is checked too.
                val internalName = match.viewId.substringAfterLast('/').replace('_', ' ')
                if (listOf(query, label, internalName).any(SafetyPolicy::isRiskyTap)) {
                    if (!confirm(label)) return ScreenResult.Failed(ScreenFailure.NOT_CONFIRMED)
                    delay(SETTLE_MS)
                    // The screen may have changed while the person was deciding.
                    val again = when (val result = guard()) {
                        is ScreenResult.Failed -> return result
                        is ScreenResult.Ok -> result.value
                    }
                    if (again.packageName != target.packageName) return ScreenResult.Failed(ScreenFailure.SCREEN_CHANGED)
                    element = elements(again.root).firstOrNull {
                        it.node.text == match.text && it.node.description == match.description && it.node.viewId == match.viewId
                    } ?: return ScreenResult.Failed(ScreenFailure.SCREEN_CHANGED)
                }
                return if (click(element.info)) ScreenResult.Ok(label) else ScreenResult.Failed(ScreenFailure.FAILED)
            }
            val scrollable = largestScrollable(target.root)
            if (scrolls >= MAX_SCROLLS || scrollable == null ||
                !scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            ) {
                return ScreenResult.Failed(ScreenFailure.NOT_FOUND)
            }
            scrolls++
            delay(SETTLE_MS)
        }
    }

    private suspend fun click(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var steps = 0
        while (current != null && steps < 6) {
            if (current.isClickable && current.isEnabled) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
            steps++
        }
        // Last resort: tap the middle of the element.
        val bounds = Rect().also { node.getBoundsInScreen(it) }
        if (bounds.isEmpty) return false
        val path = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
        return gesture(path, TAP_MS)
    }

    private fun largestScrollable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0L
        var seen = 0
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > MAX_DEPTH || ++seen > MAX_NODES * 3) return
            if (node.isScrollable && node.isVisibleToUser) {
                val r = Rect().also { node.getBoundsInScreen(it) }
                val area = r.width().toLong() * r.height()
                if (area > bestArea) {
                    best = node
                    bestArea = area
                }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it, depth + 1) }
        }
        visit(root, 0)
        return best
    }

    suspend fun scroll(direction: Direction): ScreenResult<Unit> {
        val target = when (val result = guard()) {
            is ScreenResult.Failed -> return result
            is ScreenResult.Ok -> result.value
        }
        if (direction == Direction.UP || direction == Direction.DOWN) {
            val action = if (direction == Direction.DOWN) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            if (largestScrollable(target.root)?.performAction(action) == true) return ScreenResult.Ok(Unit)
        }
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat()
        val h = metrics.heightPixels.toFloat()
        // "Scroll down" moves further down the page, so the finger travels up.
        val path = Path().apply {
            when (direction) {
                Direction.DOWN -> { moveTo(w / 2, h * 0.72f); lineTo(w / 2, h * 0.30f) }
                Direction.UP -> { moveTo(w / 2, h * 0.30f); lineTo(w / 2, h * 0.72f) }
                Direction.LEFT -> { moveTo(w * 0.85f, h / 2); lineTo(w * 0.15f, h / 2) }
                Direction.RIGHT -> { moveTo(w * 0.15f, h / 2); lineTo(w * 0.85f, h / 2) }
            }
        }
        return if (gesture(path, SWIPE_MS)) ScreenResult.Ok(Unit) else ScreenResult.Failed(ScreenFailure.FAILED)
    }

    /** Puts [text] into the focused text box. Password, PIN, OTP and card boxes are refused. */
    fun typeText(text: String): ScreenResult<Unit> {
        val target = when (val result = guard()) {
            is ScreenResult.Failed -> return result
            is ScreenResult.Ok -> result.value
        }
        val field = target.root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: return ScreenResult.Failed(ScreenFailure.NO_TEXT_FIELD)
        val hint = if (Build.VERSION.SDK_INT >= 26) field.hintText else null
        if (SafetyPolicy.isSensitiveField(field.isPassword, hint, field.viewIdResourceName, field.contentDescription)) {
            return ScreenResult.Failed(ScreenFailure.SENSITIVE_FIELD)
        }
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return if (field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)) {
            ScreenResult.Ok(Unit)
        } else {
            ScreenResult.Failed(ScreenFailure.FAILED)
        }
    }

    private suspend fun gesture(path: Path, durationMs: Long): Boolean = suspendCancellableCoroutine { continuation ->
        val description = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        val accepted = dispatchGesture(
            description,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (continuation.isActive) continuation.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (continuation.isActive) continuation.resume(false)
                }
            },
            null,
        )
        if (!accepted && continuation.isActive) continuation.resume(false)
    }

    companion object {
        private const val MAX_NODES = 400
        private const val MAX_DEPTH = 40
        private const val MAX_SCROLLS = 5
        private const val SETTLE_MS = 450L
        private const val TAP_MS = 60L
        private const val SWIPE_MS = 320L

        private val current = MutableStateFlow<SpandaAccessibilityService?>(null)

        /** The running service, or null while the user has it switched off. */
        val instance: StateFlow<SpandaAccessibilityService?> = current.asStateFlow()

        fun isEnabled(context: Context): Boolean {
            val own = ComponentName(context, SpandaAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == own }
        }
    }
}
