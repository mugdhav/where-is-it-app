package com.example.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class VoiceRecorderManager(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var isRecording = false

    fun startRecording(): Boolean {
        stopAndReleaseSilently()
        val audioDir = File(context.filesDir, "audio").apply { mkdirs() }
        val file = File(audioDir, "voice_${System.currentTimeMillis()}.m4a")
        outputFile = file

        return try {
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(AUDIO_BITRATE_32_KBPS)
                setAudioChannels(1)
                setAudioSamplingRate(16_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            isRecording = true
            true
        } catch (_: Exception) {
            stopAndReleaseSilently()
            runCatching { file.delete() }
            outputFile = null
            false
        }
    }

    fun stopRecording(): File? {
        val file = outputFile
        if (!isRecording || recorder == null) {
            stopAndReleaseSilently()
            return null
        }

        val stoppedCleanly = try {
            recorder?.stop()
            true
        } catch (_: RuntimeException) {
            false
        } finally {
            runCatching { recorder?.reset() }
            runCatching { recorder?.release() }
            recorder = null
            isRecording = false
        }

        return if (stoppedCleanly && file != null && file.exists() && file.length() > 0L) {
            file
        } else {
            runCatching { file?.delete() }
            null
        }
    }

    fun cancelRecording() {
        val file = outputFile
        stopAndReleaseSilently()
        runCatching { file?.delete() }
        outputFile = null
    }

    fun release() {
        stopAndReleaseSilently()
    }

    private fun stopAndReleaseSilently() {
        if (isRecording) {
            runCatching { recorder?.stop() }
        }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        isRecording = false
    }

    companion object {
        private const val AUDIO_BITRATE_32_KBPS = 32_000
    }
}
