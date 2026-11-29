package app.spanda.assistant

import android.content.Context
import android.content.Intent
import app.spanda.R
import app.spanda.character.CharacterHub
import app.spanda.core.character.Activity
import app.spanda.core.character.Mood
import app.spanda.core.nlu.Command
import app.spanda.core.nlu.Conversation
import app.spanda.core.nlu.RuleEngine
import app.spanda.core.text.Text
import app.spanda.core.tools.Requires
import app.spanda.core.tools.Risk
import app.spanda.core.tools.ToolRegistry
import app.spanda.data.ActivityEntry
import app.spanda.data.Settings
import app.spanda.data.SettingsStore
import app.spanda.data.SpandaDao
import app.spanda.di.AppScope
import app.spanda.tools.CommTool
import app.spanda.tools.CommTools
import app.spanda.tools.EngineTool
import app.spanda.tools.InfoTool
import app.spanda.tools.InfoTools
import app.spanda.tools.PhoneTool
import app.spanda.tools.PhoneTools
import app.spanda.tools.ProductivityTool
import app.spanda.tools.ProductivityTools
import app.spanda.tools.ScreenTool
import app.spanda.tools.ScreenTools
import app.spanda.ui.MainActivity
import app.spanda.voice.SpeakOutcome
import app.spanda.voice.Speaker
import app.spanda.voice.SpeechCallbacks
import app.spanda.voice.SpeechInput
import app.spanda.voice.SpeechProblem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

data class AssistantState(
    val listening: Boolean = false,
    val running: Boolean = false,
    /** What was heard, shown while listening and afterwards. */
    val heard: String = "",
    val reply: String = "",
    val detail: String? = null,
    val steps: List<String> = emptyList(),
    /** Destination while data is leaving the phone, otherwise null. */
    val sendingTo: String? = null,
    /** Changes with every new reply so the speech bubble can re-appear. */
    val replyId: Long = 0,
)

/** One request at a time: hear, understand, check safety, run, answer. */
@Singleton
class AssistantEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    @AppScope private val scope: CoroutineScope,
    private val settingsStore: SettingsStore,
    private val hub: CharacterHub,
    private val speaker: Speaker,
    private val speechInput: SpeechInput,
    private val confirmations: Confirmations,
    private val visibility: AppVisibility,
    private val shake: ShakeStop,
    private val dao: SpandaDao,
    private val registry: ToolRegistry,
    private val rules: RuleEngine,
    private val phone: PhoneTools,
    private val comm: CommTools,
    private val productivity: ProductivityTools,
    private val info: InfoTools,
    private val screen: ScreenTools,
) {
    private val mutable = MutableStateFlow(AssistantState())
    val state: StateFlow<AssistantState> = mutable.asStateFlow()

    private val conversation = Conversation()
    private var job: Job? = null

    init {
        scope.launch {
            hub.backOnline.collect {
                if (!mutable.value.running && !mutable.value.listening) {
                    show(context.getString(R.string.back_online))
                }
            }
        }
    }

    private fun show(reply: String, detail: String? = null) {
        mutable.update { it.copy(reply = reply, detail = detail, replyId = it.replyId + 1) }
    }

    /** Push-to-talk. Calling it again while listening stops listening. */
    fun toggleListening() {
        if (mutable.value.listening) {
            stopListening()
            return
        }
        if (confirmations.pending.value != null) {
            show(context.getString(R.string.tap_to_confirm))
            return
        }
        // Barge-in: talking interrupts whatever is being said or done.
        cancelRun()
        hub.setActivity(Activity.LISTENING)
        mutable.update { it.copy(listening = true, heard = "", reply = "", detail = null, steps = emptyList()) }
        scope.launch {
            val settings = settingsStore.current()
            if (!mutable.value.listening) return@launch
            val audioLeaves = speechInput.start(
                languageTag = settings.voiceLanguage.ifBlank { Locale.getDefault().toLanguageTag() },
                onlineAllowed = settings.onlineSpeech,
                online = hub.online.value,
                callbacks = object : SpeechCallbacks {
                    override fun onPartial(text: String) {
                        mutable.update { it.copy(heard = text) }
                    }

                    override fun onLevel(level: Float) {
                        hub.micLevel.value = level
                    }

                    override fun onResult(text: String) {
                        endListening()
                        submit(text)
                    }

                    override fun onProblem(problem: SpeechProblem) {
                        endListening()
                        hub.react(Mood.CONFUSED)
                        show(context.getString(problemText(problem)))
                    }
                },
            )
            if (audioLeaves && mutable.value.listening) {
                mutable.update { it.copy(sendingTo = context.getString(R.string.speech_service)) }
            }
        }
    }

    private fun problemText(problem: SpeechProblem): Int = when (problem) {
        SpeechProblem.NO_PERMISSION -> R.string.speech_no_permission
        SpeechProblem.UNAVAILABLE -> R.string.speech_unavailable
        SpeechProblem.NEEDS_ONLINE_SPEECH -> R.string.speech_needs_online
        SpeechProblem.NOTHING_HEARD -> R.string.speech_nothing
        SpeechProblem.NETWORK -> R.string.speech_network
        SpeechProblem.LANGUAGE -> R.string.speech_language
        SpeechProblem.BUSY -> R.string.speech_busy
        SpeechProblem.OTHER -> R.string.speech_other
    }

    private fun endListening() {
        mutable.update { it.copy(listening = false, sendingTo = null) }
        hub.setActivity(Activity.NONE)
    }

    private fun stopListening() {
        speechInput.release()
        endListening()
    }

    /** STOP: cancels listening, speaking, waiting questions and the running tool at once. */
    fun stopAll() {
        cancelRun()
        show(context.getString(R.string.stopped))
    }

    private fun cancelRun() {
        speechInput.release()
        // The job is cancelled first. Answering its question first would let it carry on for a moment.
        val old = job
        job = null
        old?.cancel()
        confirmations.cancel()
        speaker.stop()
        shake.stop()
        hub.setActivity(Activity.NONE)
        mutable.update { it.copy(listening = false, running = false, sendingTo = null, steps = emptyList()) }
    }

    /** A request typed by the user, or the words the microphone heard. */
    fun submit(utterance: String) {
        val said = utterance.trim()
        if (said.isEmpty()) return
        mutable.update { it.copy(heard = said) }
        val command = rules.parse(said, listOf(settingsStore.state.value.name))
        if (command?.tool == EngineTool.assistant_control.name && command["action"] == "stop") {
            stopAll()
            return
        }
        if (confirmations.pending.value != null) {
            show(context.getString(R.string.tap_to_confirm))
            return
        }
        cancelRun()
        mutable.update { it.copy(reply = "", detail = null) }
        job = scope.launch {
            val mine = coroutineContext[Job]
            mutable.update { it.copy(running = true) }
            shake.start { stopAll() }
            try {
                handle(command)
            } finally {
                if (job === mine) {
                    shake.stop()
                    hub.setActivity(Activity.NONE)
                    mutable.update { it.copy(running = false, sendingTo = null) }
                }
            }
        }
    }

    private suspend fun handle(parsed: Command?) {
        val settings = settingsStore.current()
        hub.interact()
        if (parsed == null) {
            answer(settings, ToolResult(context.getString(R.string.not_understood), ok = false))
            return
        }
        val command = when (val resolution = conversation.resolve(parsed)) {
            is Conversation.Resolution.Ready -> resolution.command
            Conversation.Resolution.NothingToRepeat -> {
                answer(settings, ToolResult(context.getString(R.string.nothing_to_repeat), ok = false))
                return
            }
            Conversation.Resolution.UnknownPerson -> {
                answer(settings, ToolResult(context.getString(R.string.unknown_person), ok = false))
                return
            }
        }
        val spec = registry.find(command.tool)
        if (spec == null || registry.missingArgs(spec, command.args).isNotEmpty()) {
            answer(settings, ToolResult(context.getString(R.string.not_understood), ok = false))
            return
        }
        // Weather handles being offline itself because it has a saved forecast.
        if (spec.requires == Requires.INTERNET && !hub.online.value && command.tool != InfoTool.weather.name) {
            answer(settings, ToolResult(context.getString(R.string.needs_internet, spec.title), ok = false))
            return
        }

        hub.setActivity(Activity.THINKING)
        val run = object : RunScope {
            override val settings: Settings = settings

            override suspend fun confirm(title: String, detail: String): Boolean {
                if (!visibility.activityVisible.value && !visibility.overlayRunning.value) bringAppForward()
                hub.setActivity(Activity.THINKING)
                val approved = confirmations.ask(title, detail)
                hub.setActivity(Activity.WORKING)
                return approved
            }

            override fun step(label: String) {
                hub.setActivity(Activity.WORKING)
                mutable.update { it.copy(steps = it.steps + label) }
            }

            override suspend fun <T> sending(destination: String, block: suspend () -> T): T {
                mutable.update { it.copy(sendingTo = destination) }
                try {
                    return block()
                } finally {
                    mutable.update { it.copy(sendingTo = null) }
                }
            }
        }
        val result = try {
            // The limit leaves room for one confirmation, which has its own one-minute limit.
            withTimeout(RUN_LIMIT_MS) { execute(command, run) }
        } catch (_: TimeoutCancellationException) {
            ToolResult(context.getString(R.string.timed_out), ok = false)
        } catch (e: CancellationException) {
            // A cancelled coroutine cannot write to the database without this.
            withContext(NonCancellable) { log(spec.name, OUTCOME_STOPPED) }
            throw e
        } catch (_: SecurityException) {
            ToolResult(context.getString(R.string.permission_blocked), ok = false)
        } catch (_: Exception) {
            ToolResult(context.getString(R.string.tool_failed), ok = false)
        }
        conversation.remember(command)
        log(spec.name, if (result.ok) OUTCOME_DONE else OUTCOME_FAILED)
        if (spec.risk == Risk.HIGH && result.ok) hub.react(Mood.HAPPY)
        answer(settings, result)
    }

    private suspend fun execute(command: Command, run: RunScope): ToolResult {
        val name = command.tool
        PhoneTool.entries.firstOrNull { it.name == name }?.let { return phone.run(it, command, run) }
        CommTool.entries.firstOrNull { it.name == name }?.let { return comm.run(it, command, run) }
        ProductivityTool.entries.firstOrNull { it.name == name }?.let { return productivity.run(it, command, run) }
        InfoTool.entries.firstOrNull { it.name == name }?.let { return info.run(it, command, run) }
        ScreenTool.entries.firstOrNull { it.name == name }?.let { return screen.run(it, command, run) }
        return when (EngineTool.valueOf(name)) {
            EngineTool.assistant_control -> when (command["action"]) {
                "sleep" -> {
                    hub.sleep()
                    ToolResult(context.getString(R.string.going_to_sleep))
                }
                "hide" -> {
                    app.spanda.overlay.OverlayService.stop(context)
                    settingsStore.update { it.copy(floatingEnabled = false) }
                    ToolResult(context.getString(R.string.hiding))
                }
                else -> ToolResult(context.getString(R.string.stopped))
            }
            // Conversation replaces "repeat" with the previous command before this point.
            EngineTool.repeat_last -> ToolResult(context.getString(R.string.nothing_to_repeat), ok = false)
        }
    }

    private suspend fun answer(settings: Settings, result: ToolResult) {
        if (!result.ok) hub.react(Mood.CONFUSED)
        show(result.speech, result.detail)
        if (settings.speakReplies) {
            hub.setActivity(Activity.SPEAKING)
            val outcome = speaker.speak(
                result.speech,
                replyLanguage(result.speech, settings),
                settings.speechRate,
                settings.speechPitch,
            )
            hub.setActivity(Activity.NONE)
            val note = when (outcome) {
                SpeakOutcome.SPOKEN -> null
                SpeakOutcome.NO_ENGINE -> context.getString(R.string.tts_no_engine)
                SpeakOutcome.NO_VOICE_FOR_LANGUAGE -> context.getString(R.string.tts_no_voice)
            }
            if (note != null) {
                mutable.update { it.copy(detail = listOfNotNull(it.detail, note).joinToString("\n")) }
            }
        } else {
            hub.setActivity(Activity.NONE)
        }
    }

    /** Replies are written in English; Devanagari content is read with a Hindi or Nepali voice. */
    private fun replyLanguage(text: String, settings: Settings): String {
        val devanagari = text.count { it in 'ऀ'..'ॿ' }
        if (Text.hasDevanagari(text) && devanagari > text.length / 4) {
            return if (settings.voiceLanguage.startsWith("ne")) "ne-NP" else "hi-IN"
        }
        return settings.voiceLanguage.takeIf { it.startsWith("en") } ?: "en-US"
    }

    private fun bringAppForward() {
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private suspend fun log(tool: String, outcome: String) {
        dao.log(ActivityEntry(at = System.currentTimeMillis(), tool = tool, outcome = outcome))
        dao.trimActivity()
    }

    /** Forgets conversation context, used by "Delete all my data". */
    fun forget() {
        cancelRun()
        conversation.forget()
        mutable.value = AssistantState()
    }

    companion object {
        private const val RUN_LIMIT_MS = 90_000L
        const val OUTCOME_DONE = "done"
        const val OUTCOME_FAILED = "failed"
        const val OUTCOME_STOPPED = "stopped"
    }
}
