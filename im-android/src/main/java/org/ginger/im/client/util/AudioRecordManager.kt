package org.ginger.im.client.util

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * 微信 1:1 风格 AAC 语音消息录制与播放工具类
 *
 * @author ginger
 */
class AudioRecordManager(private val context: Context) {

    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var audioFile: File? = null
    private var startTimeMs: Long = 0

    fun startRecording(): File? {
        return try {
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.aac")
            audioFile = file
            startTimeMs = System.currentTimeMillis()

            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun stopRecording(): Pair<File?, Int> {
        val durationSec = ((System.currentTimeMillis() - startTimeMs) / 1000).toInt().coerceAtLeast(1)
        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        mediaRecorder = null
        return Pair(audioFile, durationSec)
    }

    fun playAudio(urlOrPath: String, onCompletion: () -> Unit) {
        try {
            stopPlaying()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(urlOrPath)
                prepareAsync()
                setOnPreparedListener { start() }
                setOnCompletionListener {
                    onCompletion()
                    stopPlaying()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            onCompletion()
        }
    }

    fun stopPlaying() {
        try {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        } catch (e: Exception) {}
        mediaPlayer = null
    }
}
