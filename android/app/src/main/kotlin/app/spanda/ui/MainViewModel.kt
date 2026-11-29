package app.spanda.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.spanda.R
import app.spanda.assistant.AppVisibility
import app.spanda.assistant.AssistantEngine
import app.spanda.assistant.Confirmations
import app.spanda.character.CharacterHub
import app.spanda.core.tools.ToolRegistry
import app.spanda.data.Settings
import app.spanda.data.SettingsStore
import app.spanda.data.SpandaDao
import app.spanda.data.SpandaDatabase
import app.spanda.overlay.OverlayService
import app.spanda.reminders.ReminderScheduler
import app.spanda.voice.SpeakOutcome
import app.spanda.voice.Speaker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsStore: SettingsStore,
    private val database: SpandaDatabase,
    private val dao: SpandaDao,
    private val scheduler: ReminderScheduler,
    private val speaker: Speaker,
    val engine: AssistantEngine,
    val hub: CharacterHub,
    val confirmations: Confirmations,
    val visibility: AppVisibility,
    val registry: ToolRegistry,
) : ViewModel() {
    val settings = settingsStore.state
    val activity = dao.watchActivity()
    val notes = dao.watchNotes()
    val listEntries = dao.watchListEntries()
    val reminders = dao.watchReminders()

    /** Text in the "type a command" box, also filled by the Try buttons. */
    var draft by mutableStateOf("")

    /** Result of the last voice test, as a string resource. */
    var voiceCheck by mutableStateOf<Int?>(null)
        private set

    /** Changes after all data is deleted so that text boxes reload. */
    var generation by mutableStateOf(0)
        private set

    fun update(change: (Settings) -> Settings) {
        viewModelScope.launch { settingsStore.update(change) }
    }

    fun send() {
        val text = draft
        draft = ""
        engine.submit(text)
    }

    fun setFloating(on: Boolean) {
        viewModelScope.launch {
            settingsStore.update { it.copy(floatingEnabled = on) }
            if (on) OverlayService.start(context) else OverlayService.stop(context)
        }
    }

    fun testVoice() {
        viewModelScope.launch {
            val current = settingsStore.current()
            val language = current.voiceLanguage.ifBlank { java.util.Locale.getDefault().toLanguageTag() }
            voiceCheck = null
            val outcome = speaker.speak(
                context.getString(R.string.voice_sample, current.name),
                language,
                current.speechRate,
                current.speechPitch,
            )
            voiceCheck = when (outcome) {
                SpeakOutcome.SPOKEN -> R.string.voice_ok
                SpeakOutcome.NO_ENGINE -> R.string.tts_no_engine
                SpeakOutcome.NO_VOICE_FOR_LANGUAGE -> R.string.tts_no_voice
            }
        }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch { dao.deleteNote(id) }
    }

    fun deleteListEntry(id: Long) {
        viewModelScope.launch { dao.deleteListEntry(id) }
    }

    fun deleteReminder(id: Long) {
        viewModelScope.launch {
            scheduler.cancel(id)
            dao.deleteReminder(id)
        }
    }

    fun deleteAllData() {
        viewModelScope.launch {
            engine.forget()
            OverlayService.stop(context)
            dao.reminders().forEach { scheduler.cancel(it.id) }
            withContext(Dispatchers.IO) { database.clearAllTables() }
            settingsStore.clear()
            draft = ""
            voiceCheck = null
            generation++
        }
    }
}
