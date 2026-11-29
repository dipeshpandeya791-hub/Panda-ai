package app.spanda.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import app.spanda.character.CharacterHub
import app.spanda.core.text.Text
import app.spanda.di.AppScope
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class SpeakOutcome { SPOKEN, NO_ENGINE, NO_VOICE_FOR_LANGUAGE }

/** Android text-to-speech with mouth shapes for lip-sync. */
@Singleton
class Speaker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val hub: CharacterHub,
    @AppScope private val scope: CoroutineScope,
) {
    private var engine: TextToSpeech? = null
    private var ready = CompletableDeferred<Boolean>()
    private var finished: CompletableDeferred<Unit>? = null
    private var currentId = ""
    private var currentText = ""
    private var mouthJob: Job? = null

    @Volatile
    private var gotWordTiming = false

    private fun ensureEngine(): TextToSpeech = engine ?: TextToSpeech(context) { status ->
        ready.complete(status == TextToSpeech.SUCCESS)
    }.also { created ->
        created.setOnUtteranceProgressListener(listener)
        engine = created
    }

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String) = Unit

        override fun onDone(utteranceId: String) {
            scope.launch { if (utteranceId == currentId) finished?.complete(Unit) }
        }

        @Deprecated("Required by the platform for old versions")
        override fun onError(utteranceId: String) = onDone(utteranceId)

        override fun onRangeStart(utteranceId: String, start: Int, end: Int, frame: Int) {
            gotWordTiming = true
            scope.launch {
                if (utteranceId == currentId && start in 0 until end && end <= currentText.length) {
                    animateWord(currentText.substring(start, end))
                }
            }
        }
    }

    private fun animateWord(word: String) {
        mouthJob?.cancel()
        mouthJob = scope.launch {
            for (shape in shapesFor(word)) {
                hub.mouth.value = shape
                delay(MOUTH_STEP_MS)
            }
            hub.mouth.value = "closed"
        }
    }

    private fun shapesFor(word: String): List<String> {
        val latin = Text.fold(word)
        val shapes = latin.filter { it.isLetter() }.chunked(2).map { chunk ->
            when {
                chunk.any { it in "ou" } -> "o"
                chunk.any { it in "ae" } -> "wide"
                chunk.any { it in "mbp" } -> "closed"
                else -> "small"
            }
        }
        return shapes.ifEmpty { listOf("small") }
    }

    /** The voice for [languageTag] must be installed; otherwise the reply stays on screen only. */
    suspend fun speak(text: String, languageTag: String, rate: Float, pitch: Float): SpeakOutcome {
        stop()
        val tts = ensureEngine()
        val started = withTimeoutOrNull(INIT_TIMEOUT_MS) { ready.await() } ?: false
        if (!started) {
            tts.shutdown()
            engine = null
            ready = CompletableDeferred()
            return SpeakOutcome.NO_ENGINE
        }
        val locale = Locale.forLanguageTag(languageTag)
        if (tts.isLanguageAvailable(locale) < TextToSpeech.LANG_AVAILABLE) return SpeakOutcome.NO_VOICE_FOR_LANGUAGE
        tts.language = locale
        if (!useOnPhoneVoice(tts, locale)) return SpeakOutcome.NO_VOICE_FOR_LANGUAGE
        tts.setSpeechRate(rate)
        tts.setPitch(pitch)
        val spoken = text.take(TextToSpeech.getMaxSpeechInputLength() - 1)
        val done = CompletableDeferred<Unit>()
        finished = done
        currentText = spoken
        currentId = UUID.randomUUID().toString()
        gotWordTiming = false
        if (tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, Bundle(), currentId) != TextToSpeech.SUCCESS) {
            return SpeakOutcome.NO_ENGINE
        }
        // Some engines give no word timing: move the mouth on a timer instead.
        val fallback = scope.launch {
            delay(FALLBACK_AFTER_MS)
            val cycle = listOf("small", "wide", "closed", "o")
            var i = 0
            while (!gotWordTiming) {
                hub.mouth.value = cycle[i++ % cycle.size]
                delay(MOUTH_STEP_MS * 2)
            }
        }
        try {
            withTimeoutOrNull(3000L + spoken.length * 140L) { done.await() }
        } finally {
            fallback.cancel()
            mouthJob?.cancel()
            hub.mouth.value = null
            if (!done.isCompleted) tts.stop()
        }
        return SpeakOutcome.SPOKEN
    }

    /**
     * Replies can contain screen or notification text, so a voice that needs the network is
     * never used. Returns false when only network voices exist for this language.
     */
    private fun useOnPhoneVoice(tts: TextToSpeech, locale: Locale): Boolean {
        val chosen = tts.voice
        if (chosen != null && !chosen.isNetworkConnectionRequired) return true
        val local = tts.voices.orEmpty()
            .filter {
                it.locale.language == locale.language && !it.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features
            }
            .sortedByDescending { it.locale.country == locale.country }
            .firstOrNull()
        return local != null && tts.setVoice(local) == TextToSpeech.SUCCESS
    }

    fun stop() {
        engine?.stop()
        finished?.complete(Unit)
        mouthJob?.cancel()
        hub.mouth.value = null
    }

    private companion object {
        const val INIT_TIMEOUT_MS = 5000L
        const val FALLBACK_AFTER_MS = 500L
        const val MOUTH_STEP_MS = 70L
    }
}
