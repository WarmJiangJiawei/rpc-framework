package org.ginger.im.client.util

import android.media.MediaPlayer
import android.util.Log

/**
 * Android 原生语音播放组件 (MediaPlayer Audio Helper)
 * 支持在线 MinIO 音频 URL 播放与本地音频文件播放
 *
 * @author ginger
 */
object AudioPlayManager {

    private const val TAG = "AudioPlayManager"
    private var mediaPlayer: MediaPlayer? = null
    private var currentPlayingUrl: String? = null

    fun playAudio(urlOrPath: String, onCompletion: (() -> Unit)? = null) {
        try {
            if (currentPlayingUrl == urlOrPath && mediaPlayer?.isPlaying == true) {
                stopPlay()
                onCompletion?.invoke()
                return
            }

            stopPlay()
            currentPlayingUrl = urlOrPath

            mediaPlayer = MediaPlayer().apply {
                setDataSource(urlOrPath)
                prepareAsync()
                setOnPreparedListener {
                    start()
                    Log.i(TAG, "语音开始播放: $urlOrPath")
                }
                setOnCompletionListener {
                    stopPlay()
                    onCompletion?.invoke()
                    Log.i(TAG, "语音播放结束: $urlOrPath")
                }
                setOnErrorListener { _, _, _ ->
                    stopPlay()
                    onCompletion?.invoke()
                    true
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "播放语音异常: ${e.message}", e)
            stopPlay()
            onCompletion?.invoke()
        }
    }

    fun stopPlay() {
        try {
            mediaPlayer?.apply {
                if (isPlaying) {
                    stop()
                }
                release()
            }
        } catch (e: Exception) {}
        mediaPlayer = null
        currentPlayingUrl = null
    }
}
