package com.jarvis.assistant.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.jarvis.assistant.router.AlternativePicker
import com.jarvis.assistant.router.FastCommandRouter
import com.jarvis.assistant.router.MemoryIntentParser
import com.jarvis.assistant.tasks.TaskControl
import java.util.concurrent.atomic.AtomicLong

/** One-shot transcription of what the user says after the wake word. All recognizer calls run on main. */
class CommandListener(private val context: Context) {
    sealed interface Outcome {
        data class Success(val text: String) : Outcome
        object NoSpeech : Outcome
        object PermissionDenied : Outcome
        object NoInternet : Outcome
        object RecognizerUnavailable : Outcome
        data class Error(val code: Int) : Outcome
    }

    private val main = Handler(Looper.getMainLooper())
    private val generation = AtomicLong()
    private var recognizer: SpeechRecognizer? = null

    /** [language] is a BCP-47 tag such as "hi-IN"; Bengali falls back bn-BD → bn-IN → en-US. */
    fun listen(language: String?, onPartial: (String) -> Unit = {}, onResult: (Outcome) -> Unit) {
        val ticket = generation.incrementAndGet()
        main.post {
            if (generation.get() != ticket) return@post
            destroyRecognizer()
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                deliver(ticket, onResult, Outcome.PermissionDenied)
                return@post
            }
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                deliver(ticket, onResult, Outcome.RecognizerUnavailable)
                return@post
            }
            val languages = if (language?.startsWith("bn", ignoreCase = true) == true) listOf("bn-BD", "bn-IN", "en-US") else listOfNotNull(language)
            startAttempt(ticket, languages, 0, false, onPartial, onResult)
        }
    }

    private fun startAttempt(
        ticket: Long,
        languages: List<String>,
        languageIndex: Int,
        retried: Boolean,
        onPartial: (String) -> Unit,
        onResult: (Outcome) -> Unit,
    ) {
        if (generation.get() != ticket) return
        val r = try {
            SpeechRecognizer.createSpeechRecognizer(context).also { recognizer = it }
        } catch (_: Exception) {
            deliver(ticket, onResult, Outcome.RecognizerUnavailable)
            return
        }
        var completed = false
        fun finish(outcome: Outcome) {
            if (completed || generation.get() != ticket) return
            completed = true
            destroyRecognizer(r)
            if (recognizer === r) recognizer = null
            onResult(outcome)
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val alternatives = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val text = AlternativePicker.pick(alternatives) { candidate ->
                    FastCommandRouter.parse(candidate) != null || MemoryIntentParser.parse(candidate) != null || TaskControl.parse(candidate) != null
                }
                finish(text?.let { Outcome.Success(it) } ?: Outcome.NoSpeech)
            }
            override fun onError(error: Int) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE || error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)) {
                    if (languageIndex + 1 < languages.size) {
                        completed = true
                        destroyRecognizer(r)
                        if (recognizer === r) recognizer = null
                        main.postDelayed({ startAttempt(ticket, languages, languageIndex + 1, retried, onPartial, onResult) }, RECREATE_DELAY_MS)
                        return
                    }
                }
                if (!retried && error in TRANSIENT_ERRORS) {
                    completed = true
                    destroyRecognizer(r)
                    if (recognizer === r) recognizer = null
                    main.postDelayed({ startAttempt(ticket, languages, languageIndex, true, onPartial, onResult) }, RETRY_DELAY_MS)
                    return
                }
                finish(when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Outcome.NoSpeech
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Outcome.PermissionDenied
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> Outcome.NoInternet
                    else -> Outcome.Error(error)
                })
            }
            override fun onPartialResults(partialResults: Bundle?) {
                if (generation.get() != ticket || completed) return
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
            }
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, VoiceInput.END_OF_SPEECH_MS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, VoiceInput.END_OF_SPEECH_MS)
        languages.getOrNull(languageIndex)?.let { intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, it).putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, it) }
        try {
            r.startListening(intent)
        } catch (_: SecurityException) {
            finish(Outcome.PermissionDenied)
        } catch (_: Exception) {
            if (!retried) {
                completed = true
                destroyRecognizer(r)
                if (recognizer === r) recognizer = null
                main.postDelayed({ startAttempt(ticket, languages, languageIndex, true, onPartial, onResult) }, RETRY_DELAY_MS)
            } else finish(Outcome.RecognizerUnavailable)
        }
    }

    private fun deliver(ticket: Long, callback: (Outcome) -> Unit, outcome: Outcome) {
        if (generation.get() != ticket) return
        callback(outcome)
    }

    /** Invalidates queued callbacks synchronously, so a prior listen cannot affect its replacement. */
    fun cancel() {
        val ticket = generation.incrementAndGet()
        main.post { if (generation.get() == ticket) destroyRecognizer() }
    }

    private fun destroyRecognizer(target: SpeechRecognizer? = recognizer) {
        try { target?.cancel() } catch (_: Exception) { }
        try { target?.destroy() } catch (_: Exception) { }
        if (recognizer === target) recognizer = null
    }

    companion object {
        private const val RECREATE_DELAY_MS = 180L
        private const val RETRY_DELAY_MS = 350L
        private val TRANSIENT_ERRORS = setOf(SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_AUDIO)
    }
}
