package com.jarvis.assistant.persona

import java.util.Locale

/**
 * The language Forge answers in. Bengali is the default: answers are spoken in
 * Bengali script. English stays available for users who pick it; in Hindi mode
 * only the listening changes (Google's Hindi recognizer), never the reply.
 */
object ReplyLanguage {

    /** One line for the model, given with every request. [speechLanguage] is "bn", "en" or "hi" (see Settings). */
    fun instruction(speechLanguage: String): String =
        if (speechLanguage == "bn") {
            "The user speaks Bengali (Bangla), sometimes written in Roman letters (Banglish). Understand it, and always answer in Bengali script (Bangla). " +
                "Keep English names, app names and numbers in English. Keep answers short by default."
        } else if (speechLanguage == "hi") {
            "The user may speak Hindi or Hinglish. Understand it, but always answer in English, in Latin letters, " +
                "because your voice speaks English only."
        } else {
            "Always answer in English, even when the request, the screen or earlier messages contain Hindi or another language."
        }

    /**
     * The language Google's recognizer listens for. English is asked for by name: left unset, the recognizer uses the
     * phone's language, so a phone set to Hindi heard English commands as Hindi.
     */
    fun recognizerTag(speechLanguage: String, phone: Locale = Locale.getDefault()): String = when {
        speechLanguage == "bn" -> "bn-BD"
        speechLanguage == "hi" -> "hi-IN"
        else -> englishTag(phone)
    }

    /** English for the phone's region where that is a common variant (India, UK...), otherwise US English. */
    fun englishTag(phone: Locale = Locale.getDefault()): String = when {
        phone.language == "en" && phone.country.isNotEmpty() -> "en-${phone.country}"
        phone.country == "IN" -> "en-IN"
        else -> "en-US"
    }
}
