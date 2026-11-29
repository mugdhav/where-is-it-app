package com.example.media

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.ui.tutorial.TutorialLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class TutorialVoiceNarrator(context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isInitialized = false
    private var pendingText: String? = null
    private var pendingLanguage: TutorialLanguage = TutorialLanguage.ENGLISH

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            tts?.setSpeechRate(0.90f)
            tts?.setPitch(1.0f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                }
            })

            val queued = pendingText
            val queuedLang = pendingLanguage
            pendingText = null
            if (!queued.isNullOrBlank()) {
                speak(queued, queuedLang)
            }
        } else {
            Log.w(TAG, "TextToSpeech initialization failed with status=$status")
            isInitialized = false
            _isSpeaking.value = false
        }
    }

    fun speak(text: String, language: TutorialLanguage) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return

        if (!isInitialized || tts == null) {
            pendingText = cleaned
            pendingLanguage = language
            return
        }

        val engine = tts ?: return
        applyBestLocale(engine, language)
        val utteranceId = "yaadrakho_tut_${UUID.randomUUID()}"
        val result = engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.SUCCESS) {
            _isSpeaking.value = true
        } else {
            _isSpeaking.value = false
        }
    }

    fun stop() {
        pendingText = null
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun release() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        isInitialized = false
    }

    private fun applyBestLocale(engine: TextToSpeech, language: TutorialLanguage) {
        val preferred = Locale.forLanguageTag(language.localeTag)
        val availability = engine.isLanguageAvailable(preferred)
        if (availability >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = preferred
            return
        }

        // Graceful fallback: Marathi -> Hindi -> Indian English -> English
        val fallbackTags = when (language) {
            TutorialLanguage.MARATHI -> listOf("hi-IN", "en-IN", "en-US")
            TutorialLanguage.HINDI -> listOf("en-IN", "en-US")
            TutorialLanguage.ENGLISH -> listOf("en-US")
        }
        for (tag in fallbackTags) {
            val candidate = Locale.forLanguageTag(tag)
            if (engine.isLanguageAvailable(candidate) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = candidate
                return
            }
        }
    }

    private companion object {
        const val TAG = "TutorialVoiceNarrator"
    }
}
