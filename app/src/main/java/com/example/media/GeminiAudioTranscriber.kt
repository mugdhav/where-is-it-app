package com.example.media

import android.util.Log
import com.example.telemetry.OperationFlow
import com.example.telemetry.OperationLogger
import com.example.telemetry.OperationStage
import com.example.telemetry.OperationStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

class GeminiAudioTranscriber(
    private val logger: OperationLogger? = null
) {

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(MODEL_NAME)
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL_NAME)
    }

    suspend fun transcribeAudioFile(
        audioFile: File,
        operationId: String? = null,
        flow: OperationFlow = OperationFlow.TRANSCRIBE
    ): Result<String> {
        if (!audioFile.exists() || audioFile.length() == 0L) {
            return Result.failure(IllegalArgumentException("No audio recording was captured."))
        }
        if (audioFile.length() > MAX_INLINE_AUDIO_BYTES) {
            return Result.failure(IllegalArgumentException("Audio recording exceeds 20 MB limit."))
        }

        val audioBytes = try {
            withContext(Dispatchers.IO) { audioFile.readBytes() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val startMs = System.currentTimeMillis()
        val prompt = "Transcribe the spoken audio accurately. The speaker may speak in English, Hindi, Marathi, or a mix of these languages. Return only the transcription text without extra commentary."

        try {
            val response = withTimeout(TRANSCRIBE_TIMEOUT_MS) {
                primaryModel.generateContent(
                    content {
                        inlineData(audioBytes, AUDIO_MIME_TYPE)
                        text(prompt)
                    }
                )
            }
            val text = response.text?.trim().orEmpty()
            if (text.isNotEmpty()) {
                if (operationId != null) {
                    logger?.logStage(
                        operationId = operationId,
                        flow = flow,
                        stage = OperationStage.GEMINI_TRANSCRIBE,
                        status = OperationStatus.SUCCESS,
                        durationMs = System.currentTimeMillis() - startMs,
                        detail = "model=$MODEL_NAME chars=${text.length}"
                    )
                }
                return Result.success(text)
            }
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Primary audio transcription timed out; trying fast fallback", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = flow,
                    stage = OperationStage.GEMINI_TRANSCRIBE,
                    status = OperationStatus.TIMEOUT,
                    durationMs = System.currentTimeMillis() - startMs,
                    error = e,
                    detail = "model=$MODEL_NAME"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Primary audio transcription failed; trying fast fallback", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = flow,
                    stage = OperationStage.GEMINI_TRANSCRIBE,
                    status = OperationStatus.ERROR,
                    durationMs = System.currentTimeMillis() - startMs,
                    error = e,
                    detail = "model=$MODEL_NAME"
                )
            }
        }

        // Fast fallback with gemini-3.5-flash-lite
        val fallbackStartMs = System.currentTimeMillis()
        return try {
            val response = withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackModel.generateContent(
                    content {
                        inlineData(audioBytes, AUDIO_MIME_TYPE)
                        text(prompt)
                    }
                )
            }
            val text = response.text?.trim().orEmpty()
            if (text.isNotEmpty()) {
                if (operationId != null) {
                    logger?.logStage(
                        operationId = operationId,
                        flow = flow,
                        stage = OperationStage.GEMINI_FALLBACK_LITE,
                        status = OperationStatus.FALLBACK,
                        durationMs = System.currentTimeMillis() - fallbackStartMs,
                        detail = "model=$FALLBACK_MODEL_NAME chars=${text.length}"
                    )
                }
                Result.success(text)
            } else {
                Result.failure(IllegalStateException("Could not hear speech clearly. Clear and try again."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Fallback audio transcription timed out", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = flow,
                    stage = OperationStage.GEMINI_FALLBACK_LITE,
                    status = OperationStatus.TIMEOUT,
                    durationMs = System.currentTimeMillis() - fallbackStartMs,
                    error = e
                )
            }
            Result.failure(IllegalStateException("Transcription timed out. Clear and try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Fallback audio transcription failed", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = flow,
                    stage = OperationStage.GEMINI_FALLBACK_LITE,
                    status = OperationStatus.ERROR,
                    durationMs = System.currentTimeMillis() - fallbackStartMs,
                    error = e
                )
            }
            Result.failure(IllegalStateException("Could not transcribe voice note. Clear and try again.", e))
        }
    }

    companion object {
        private const val TAG = "GeminiAudioTranscriber"
        private const val MODEL_NAME = "gemini-3.5-transcribe"
        private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val AUDIO_MIME_TYPE = "audio/mp4"
        private const val TRANSCRIBE_TIMEOUT_MS = 20_000L
        private const val FALLBACK_TIMEOUT_MS = 15_000L
        private const val MAX_INLINE_AUDIO_BYTES = 19 * 1024 * 1024L
    }
}
