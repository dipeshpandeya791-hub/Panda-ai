package app.spanda.assistant

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow

/** Whether our own screen is in front, and one-shot requests passed to it from inside the app. */
@Singleton
class AppVisibility @Inject constructor() {
    val activityVisible = MutableStateFlow(false)
    val overlayRunning = MutableStateFlow(false)

    /** Set only by our own service and tile, so other apps cannot start the microphone. */
    val listenRequested = MutableStateFlow(false)
    val openScreen = MutableStateFlow<String?>(null)
}
