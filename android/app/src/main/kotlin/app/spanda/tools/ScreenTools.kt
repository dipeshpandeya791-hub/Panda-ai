package app.spanda.tools

import android.content.Context
import app.spanda.R
import app.spanda.assistant.RunScope
import app.spanda.assistant.ToolResult
import app.spanda.automation.Direction
import app.spanda.automation.GlobalCommand
import app.spanda.automation.ScreenFailure
import app.spanda.automation.ScreenResult
import app.spanda.automation.SpandaAccessibilityService
import app.spanda.core.nlu.Command
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay

@Singleton
class ScreenTools @Inject constructor(@ApplicationContext private val context: Context) {

    private fun say(id: Int, vararg args: Any) = ToolResult(context.getString(id, *args))

    private fun fail(reason: ScreenFailure) = ToolResult(
        context.getString(
            when (reason) {
                ScreenFailure.SERVICE_OFF -> R.string.screen_service_off
                ScreenFailure.BLOCKED_APP -> R.string.screen_blocked
                ScreenFailure.OWN_APP -> R.string.screen_own_app
                ScreenFailure.HIDDEN_CONTENT -> R.string.screen_hidden
                ScreenFailure.NOT_FOUND -> R.string.screen_not_found
                ScreenFailure.SENSITIVE_FIELD -> R.string.screen_sensitive
                ScreenFailure.NO_TEXT_FIELD -> R.string.screen_no_field
                ScreenFailure.NOT_CONFIRMED -> R.string.not_confirmed
                ScreenFailure.SCREEN_CHANGED -> R.string.screen_changed
                ScreenFailure.NOT_SUPPORTED -> R.string.screen_unsupported
                ScreenFailure.FAILED -> R.string.tool_failed
            },
        ),
        ok = false,
    )

    suspend fun run(tool: ScreenTool, command: Command, run: RunScope): ToolResult {
        val service = SpandaAccessibilityService.instance.value ?: return fail(ScreenFailure.SERVICE_OFF)
        return when (tool) {
            ScreenTool.screen_action -> {
                val action = GlobalCommand.entries.firstOrNull { it.name.equals(command["action"], ignoreCase = true) }
                    ?: return ToolResult(context.getString(R.string.not_understood), ok = false)
                when (val result = service.perform(action)) {
                    is ScreenResult.Ok -> say(R.string.done)
                    is ScreenResult.Failed -> fail(result.reason)
                }
            }
            ScreenTool.scroll -> {
                val direction = directionOf(command["direction"].orEmpty())
                    ?: return ToolResult(context.getString(R.string.not_understood), ok = false)
                when (val result = service.scroll(direction)) {
                    is ScreenResult.Ok -> say(R.string.done)
                    is ScreenResult.Failed -> fail(result.reason)
                }
            }
            ScreenTool.tap_text -> {
                val target = command["target"].orEmpty()
                run.step(context.getString(R.string.step_looking_for, target))
                val result = service.tapText(target) { label ->
                    run.confirm(
                        context.getString(R.string.confirm_tap_title, label),
                        context.getString(R.string.confirm_tap_detail),
                    )
                }
                when (result) {
                    is ScreenResult.Ok -> say(R.string.tapped, result.value)
                    is ScreenResult.Failed -> fail(result.reason)
                }
            }
            ScreenTool.type_text -> when (val result = service.typeText(command["text"].orEmpty())) {
                is ScreenResult.Ok -> say(R.string.typed)
                is ScreenResult.Failed -> fail(result.reason)
            }
            ScreenTool.read_screen -> {
                delay(READ_DELAY_MS)
                when (val result = service.readScreen()) {
                    is ScreenResult.Ok -> ToolResult(result.value.take(MAX_LINES).joinToString(". "))
                    is ScreenResult.Failed -> fail(result.reason)
                }
            }
        }
    }

    private fun directionOf(word: String): Direction? = when (word.lowercase().trim()) {
        "up" -> Direction.UP
        "down" -> Direction.DOWN
        "left" -> Direction.LEFT
        "right" -> Direction.RIGHT
        else -> null
    }

    private companion object {
        const val MAX_LINES = 25
        const val READ_DELAY_MS = 300L
    }
}
