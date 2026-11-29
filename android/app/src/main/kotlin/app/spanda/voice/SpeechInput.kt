package app.spanda.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class SpeechProblem {
    NO_PERMISSION, UNAVAILABLE, NEEDS_ONLINE_SPEECH, NOTHING_HEARD, NETWORK, LANGUAGE, BUSY, OTHER,
}

interface SpeechCallbacks {
    fun onPartial(text: String)
    fun onLevel(level: Float)
    fun onResult(text: String)
    fun onProblem(problem: SpeechProblem)
}

/**
 * The single owner of the microphone. Starting again always releases the previous
 * recognizer first. Call only on the main thread.
 */
@Singleton
class SpeechInput @Inject constructor(@ApplicationContext private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private var session = 0

    private fun onDeviceAvailable(): Boolean =
        Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    /**
     * Returns true when audio may leave the phone, so the caller can show that.
     * Without the user's online-speech permission only the on-device recognizer is used.
     */
    fun start(languageTag: String, onlineAllowed: Boolean, online: Boolean, callbacks: SpeechCallbacks): Boolean {
        release()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            callbacks.onProblem(SpeechProblem.NO_PERMISSION)
            return false
        }
        val useOnDevice = onDeviceAvailable() && (!onlineAllowed || !online)
        val created = when {
            useOnDevice && Build.VERSION.SDK_INT >= 31 -> SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            !onlineAllowed -> {
                callbacks.onProblem(SpeechProblem.NEEDS_ONLINE_SPEECH)
                return false
            }
            SpeechRecognizer.isRecognitionAvailable(context) -> SpeechRecognizer.createSpeechRecognizer(context)
            else -> {
                callbacks.onProblem(SpeechProblem.UNAVAILABLE)
                return false
            }
        }
        recognizer = created
        val mine = ++session
        created.setRecognitionListener(object : RecognitionListener {
            private fun active() = mine == session

            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onRmsChanged(rmsdB: Float) {
                if (active()) callbacks.onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = best(partialResults)
                if (active() && text != null) callbacks.onPartial(text)
            }

            override fun onResults(results: Bundle?) {
                if (!active()) return
                val text = best(results)
                release()
                if (text.isNullOrBlank()) callbacks.onProblem(SpeechProblem.NOTHING_HEARD) else callbacks.onResult(text)
            }

            override fun onError(error: Int) {
                if (!active()) return
                release()
                callbacks.onProblem(problemFor(error))
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !onlineAllowed || !online)
        created.startListening(intent)
        return !useOnDevice && online
    }

    private fun best(bundle: Bundle?): String? =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    // Numbers are used because several constants only exist on newer Android versions.
    private fun problemFor(error: Int): SpeechProblem = when (error) {
        1, 2, 4, 11 -> SpeechProblem.NETWORK
        6, 7 -> SpeechProblem.NOTHING_HEARD
        8, 10 -> SpeechProblem.BUSY
        9 -> SpeechProblem.NO_PERMISSION
        12, 13 -> SpeechProblem.LANGUAGE
        else -> SpeechProblem.OTHER
    }

    fun release() {
        session++
        recognizer?.let {
            it.cancel()
            it.destroy()
        }
        recognizer = null
    }
}
