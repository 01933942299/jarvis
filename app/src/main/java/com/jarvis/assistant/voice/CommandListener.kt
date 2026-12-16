package com.jarvis.assistant.voice

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
        data class Error(val code: Int, val language: String) : Outcome
    }

    private val main = Handler(Looper.getMainLooper())
    private val generation = AtomicLong()
    private var recognizer: SpeechRecognizer? = null

    /** [language] is a BCP-47 tag such as "hi-IN"; Bengali falls back bn-BD → bn-IN → en-US. */
    fun listen(
        language: String?,
        onPartial: (String) -> Unit = {},
        onReady: () -> Unit = {},
        onResult: (Outcome) -> Unit,
    ) {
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
            startAttempt(ticket, languages, 0, false, language?.startsWith("bn", true) == true, onPartial, onReady, onResult)
        }
    }

    private fun startAttempt(
        ticket: Long,
        languages: List<String>,
        languageIndex: Int,
        retried: Boolean,
        bengaliFallback: Boolean,
        onPartial: (String) -> Unit,
        onReady: () -> Unit,
        onResult: (Outcome) -> Unit,
    ) {
        if (generation.get() != ticket) return
        val r = try {
            val component = recognizerComponent()
            (if (component == null) SpeechRecognizer.createSpeechRecognizer(context)
            else SpeechRecognizer.createSpeechRecognizer(context, component)).also { recognizer = it }
        } catch (_: Exception) {
            deliver(ticket, onResult, Outcome.RecognizerUnavailable)
            return
        }
        val language = languages.getOrNull(languageIndex).orEmpty()
        var completed = false
        fun finish(outcome: Outcome) {
            if (completed || generation.get() != ticket) return
            completed = true
            destroyRecognizer(r)
            if (recognizer === r) recognizer = null
            onResult(outcome)
        }
        fun moveToNextLanguage(): Boolean {
            if (languageIndex + 1 >= languages.size) return false
            completed = true
            destroyRecognizer(r)
            if (recognizer === r) recognizer = null
            main.postDelayed({ startAttempt(ticket, languages, languageIndex + 1, false, bengaliFallback, onPartial, onReady, onResult) }, RECREATE_DELAY_MS)
            return true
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
                // These error numbers were introduced after Android 11, but OEM recognizers return them there too.
                if ((error == 12 || error == 13) && moveToNextLanguage()) return
                if (!retried && error in TRANSIENT_ERRORS) {
                    completed = true
                    destroyRecognizer(r)
                    if (recognizer === r) recognizer = null
                    main.postDelayed({ startAttempt(ticket, languages, languageIndex, true, bengaliFallback, onPartial, onReady, onResult) }, RETRY_DELAY_MS)
                    return
                }
                if (bengaliFallback && languageIndex < languages.lastIndex && error == SpeechRecognizer.ERROR_CLIENT && moveToNextLanguage()) return
                finish(when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Outcome.NoSpeech
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Outcome.PermissionDenied
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> Outcome.NoInternet
                    else -> Outcome.Error(error, language)
                })
            }
            override fun onPartialResults(partialResults: Bundle?) {
                if (generation.get() != ticket || completed) return
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
            }
            override fun onReadyForSpeech(params: Bundle?) { if (generation.get() == ticket && !completed) onReady() }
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
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, language != "bn-BD" && language != "bn-IN")
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, VoiceInput.END_OF_SPEECH_MS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, VoiceInput.END_OF_SPEECH_MS)
        if (language.isNotEmpty()) intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language).putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
        try {
            r.startListening(intent)
        } catch (_: SecurityException) {
            finish(Outcome.PermissionDenied)
        } catch (_: Exception) {
            if (!retried) {
                completed = true
                destroyRecognizer(r)
                if (recognizer === r) recognizer = null
                main.postDelayed({ startAttempt(ticket, languages, languageIndex, true, bengaliFallback, onPartial, onReady, onResult) }, RETRY_DELAY_MS)
            } else finish(Outcome.RecognizerUnavailable)
        }
    }

    private fun recognizerComponent(): ComponentName? {
        val intent = Intent("android.speech.RecognitionService")
        val services = context.packageManager.queryIntentServices(intent, 0)
        val chosen = services.firstOrNull { it.serviceInfo?.packageName == GOOGLE_PACKAGE }
            ?: services.firstOrNull()
        val info = chosen?.serviceInfo ?: return null
        return ComponentName(info.packageName, info.name)
    }

    /** Bengali diagnostics include the platform code so OEM-specific failures can be reported precisely. */
    fun diagnostic(error: Outcome.Error): String = "${errorReason(error.code)} (কোড ${error.code}, ভাষা ${error.language})"

    private fun errorReason(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "নেটওয়ার্কে সময়সীমা পেরিয়ে গেছে"
        SpeechRecognizer.ERROR_NETWORK -> "নেটওয়ার্কে সমস্যা হয়েছে"
        SpeechRecognizer.ERROR_AUDIO -> "মাইক্রোফোনের অডিও পাওয়া যায়নি"
        SpeechRecognizer.ERROR_SERVER -> "স্পিচ সার্ভারে সমস্যা হয়েছে"
        SpeechRecognizer.ERROR_CLIENT -> "অ্যাপ বা স্পিচ পরিষেবায় সমস্যা হয়েছে"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "কথা শোনা যায়নি"
        SpeechRecognizer.ERROR_NO_MATCH -> "কথার সঙ্গে মেলানো যায়নি"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "স্পিচ পরিষেবা ব্যস্ত"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "মাইক্রোফোনের অনুমতি নেই"
        10 -> "স্পিচ অনুরোধের সংখ্যা সীমা ছাড়িয়েছে"
        11 -> "স্পিচ সার্ভারের সংযোগ বিচ্ছিন্ন হয়েছে"
        12 -> "ভাষাটি সমর্থিত নয়"
        13 -> "ভাষাটি উপলভ্য নয়"
        14 -> "ভাষা সমর্থন যাচাই করা যায়নি"
        15 -> "ভাষা ডাউনলোডের অবস্থা শোনা যায়নি"
        else -> "অজানা স্পিচ শনাক্তকরণ সমস্যা"
    }

    private fun deliver(ticket: Long, callback: (Outcome) -> Unit, outcome: Outcome) {
        if (generation.get() == ticket) callback(outcome)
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
        private const val GOOGLE_PACKAGE = "com.google.android.googlequicksearchbox"
        private const val RECREATE_DELAY_MS = 180L
        private const val RETRY_DELAY_MS = 350L
        private val TRANSIENT_ERRORS = setOf(SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_AUDIO)
    }
}
