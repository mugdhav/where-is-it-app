package com.example.media

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

enum class SpeechLanguage(val localeTag: String, val displayLabel: String) {
    ENGLISH_IN("en-IN", "English"),
    HINDI_IN("hi-IN", "हिंदी"),
    MARATHI_IN("mr-IN", "मराठी")
}

data class ParsedItemDetails(
    val title: String,
    val location: String
)

class MultilingualSpeechHelper(private val context: Context) {

    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var silenceRunnable: Runnable? = null
    private var latestPartialText: String = ""
    private var activeListening = false

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        primaryLanguage: SpeechLanguage = SpeechLanguage.ENGLISH_IN,
        ignoreEmptyHardwareError: Boolean = false,
        onPartialResult: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onErrorOrTimeout: (partialSoFar: String) -> Unit
    ) {
        stopListening()

        if (!isAvailable()) {
            if (!ignoreEmptyHardwareError) {
                onErrorOrTimeout("")
            }
            return
        }

        latestPartialText = ""
        activeListening = true

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    scheduleSilenceWatchdog(ignoreEmptyHardwareError, onErrorOrTimeout)
                }

                override fun onBeginningOfSpeech() {
                    scheduleSilenceWatchdog(ignoreEmptyHardwareError, onErrorOrTimeout)
                }

                override fun onRmsChanged(rmsdB: Float) {}

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    cancelSilenceWatchdog()
                }

                override fun onError(error: Int) {
                    if (!activeListening) return
                    activeListening = false
                    cancelSilenceWatchdog()
                    val captured = latestPartialText.trim()
                    if (captured.isNotEmpty()) {
                        onFinalResult(captured)
                    } else if (!ignoreEmptyHardwareError) {
                        onErrorOrTimeout("")
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (!activeListening) return
                    activeListening = false
                    cancelSilenceWatchdog()
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    val finalText = best.ifEmpty { latestPartialText.trim() }
                    if (finalText.isNotEmpty()) {
                        onFinalResult(finalText)
                    } else {
                        onErrorOrTimeout("")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty() && partial != latestPartialText) {
                        latestPartialText = partial
                        onPartialResult(partial)
                        scheduleSilenceWatchdog(ignoreEmptyHardwareError, onErrorOrTimeout)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLanguage.localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, primaryLanguage.localeTag)
                putExtra(
                    "android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES",
                    arrayOf(
                        SpeechLanguage.ENGLISH_IN.localeTag,
                        SpeechLanguage.HINDI_IN.localeTag,
                        SpeechLanguage.MARATHI_IN.localeTag
                    )
                )
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_TIMEOUT_MS)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_TIMEOUT_MS)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2000L)
            }

            recognizer.startListening(intent)
            scheduleSilenceWatchdog(ignoreEmptyHardwareError, onErrorOrTimeout)
        } catch (_: Exception) {
            activeListening = false
            cancelSilenceWatchdog()
            if (!ignoreEmptyHardwareError) {
                onErrorOrTimeout("")
            }
        }
    }

    fun stopListening(): String {
        activeListening = false
        cancelSilenceWatchdog()
        runCatching { speechRecognizer?.stopListening() }
        runCatching { speechRecognizer?.cancel() }
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        return latestPartialText.trim()
    }

    private fun scheduleSilenceWatchdog(
        ignoreEmptyTimeout: Boolean,
        onTimeout: (String) -> Unit
    ) {
        cancelSilenceWatchdog()
        val runnable = Runnable {
            if (!activeListening) return@Runnable
            activeListening = false
            val partial = latestPartialText.trim()
            runCatching { speechRecognizer?.stopListening() }
            if (partial.isNotEmpty() || !ignoreEmptyTimeout) {
                onTimeout(partial)
            }
        }
        silenceRunnable = runnable
        mainHandler.postDelayed(runnable, SILENCE_TIMEOUT_MS)
    }

    private fun cancelSilenceWatchdog() {
        silenceRunnable?.let { mainHandler.removeCallbacks(it) }
        silenceRunnable = null
    }

    companion object {
        const val SILENCE_TIMEOUT_MS = 5000L

        fun parseSpokenItem(transcript: String): ParsedItemDetails {
            val cleaned = transcript.trim()
            if (cleaned.isEmpty()) {
                return ParsedItemDetails(title = "", location = "")
            }

            val splitMarkers = listOf(
                " is kept in ", " is kept on ", " are kept in ", " are kept on ",
                " is in ", " is on ", " are in ", " are on ",
                " kept in ", " kept on ", " placed in ", " placed on ", " inside ", " under ",
                " में रखा ", " में रखी ", " पर रखा ", " पर रखी ", " में है", " पर है", " के पास ",
                " मध्ये ठेवले ", " मध्ये ठेवली ", " वर ठेवले ", " वर ठेवली ", " मध्ये आहे", " वर आहे"
            )

            val lower = cleaned.lowercase()
            for (marker in splitMarkers) {
                val idx = lower.indexOf(marker)
                if (idx > 0) {
                    val left = cleaned.substring(0, idx)
                        .replace(Regex("^(my |the |मेरा |मेरी |मेरे |माझा |माझी |माझे )", RegexOption.IGNORE_CASE), "")
                        .trim()
                    val right = cleaned.substring(idx + marker.length)
                        .trim()
                    val resolvedTitle = left.ifEmpty { cleaned }
                    val resolvedLocation = if (right.isNotEmpty()) {
                        "${marker.trim()} $right".trim()
                    } else {
                        cleaned
                    }
                    return ParsedItemDetails(
                        title = resolvedTitle.replaceFirstChar { it.uppercase() },
                        location = resolvedLocation.replaceFirstChar { it.uppercase() }
                    )
                }
            }

            return ParsedItemDetails(
                title = cleaned.take(40).replaceFirstChar { it.uppercase() },
                location = cleaned.replaceFirstChar { it.uppercase() }
            )
        }
    }
}
