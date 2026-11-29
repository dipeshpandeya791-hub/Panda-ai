package app.spanda.assistant

import app.spanda.data.Settings

/** [speech] is read aloud and shown. [detail] is shown only, for long answers. */
data class ToolResult(val speech: String, val ok: Boolean = true, val detail: String? = null)

/** What a running tool may do besides returning a result. */
interface RunScope {
    val settings: Settings

    /** True only when the person taps Confirm on this phone. Spoken words never count. */
    suspend fun confirm(title: String, detail: String): Boolean

    /** Adds a step to the visible action timeline. */
    fun step(label: String)

    /** Shows where data is being sent while a request is in flight. */
    suspend fun <T> sending(destination: String, block: suspend () -> T): T
}
