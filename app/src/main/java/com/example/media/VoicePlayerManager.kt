package com.example.media

import android.media.AudioAttributes
import android.media.MediaPlayer
import java.io.File

class VoicePlayerManager {

    private var player: MediaPlayer? = null

    fun play(
        audioPath: String,
        onStarted: () -> Unit,
        onCompleted: () -> Unit,
        onError: () -> Unit
    ) {
        stop()
        val file = File(audioPath)
        if (!file.exists() || file.length() == 0L) {
            onError()
            return
        }

        try {
            val mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnPreparedListener { mp ->
                    mp.start()
                    onStarted()
                }
                setOnCompletionListener {
                    stop()
                    onCompleted()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onError()
                    true
                }
                prepareAsync()
            }
            player = mediaPlayer
        } catch (_: Exception) {
            stop()
            onError()
        }
    }

    fun stop() {
        runCatching {
            player?.let { mp ->
                if (mp.isPlaying) {
                    mp.stop()
                }
                mp.reset()
                mp.release()
            }
        }
        player = null
    }

    fun release() {
        stop()
    }
}
