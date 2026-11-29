package app.spanda.automation

/** Why a screen action could not be done. The app turns each reason into a plain sentence. */
enum class ScreenFailure {
    SERVICE_OFF, BLOCKED_APP, OWN_APP, HIDDEN_CONTENT, NOT_FOUND, SENSITIVE_FIELD,
    NO_TEXT_FIELD, NOT_CONFIRMED, SCREEN_CHANGED, NOT_SUPPORTED, FAILED,
}

sealed interface ScreenResult<out T> {
    data class Ok<T>(val value: T) : ScreenResult<T>
    data class Failed(val reason: ScreenFailure) : ScreenResult<Nothing>
}

enum class GlobalCommand { BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, SCREENSHOT, LOCK, POWER_MENU, SPLIT_SCREEN }

enum class Direction { UP, DOWN, LEFT, RIGHT }
