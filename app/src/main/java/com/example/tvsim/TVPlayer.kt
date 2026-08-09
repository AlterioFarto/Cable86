package com.example.tvsim

import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

class TVPlayer(private val exoPlayer: ExoPlayer) {

    var onPlaybackEnded: (() -> Unit)? = null

    init {
        exoPlayer.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "ExoPlayer Error [${error.errorCodeName}]: ${error.message}", error)
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                Log.d(TAG, "Player State Changed: $playbackState")
                if (playbackState == Player.STATE_ENDED) {
                    onPlaybackEnded?.invoke()
                }
            }
        })
    }

    fun playProgram(program: Program, offsetMs: Long) {
        playVideoPath(program.videoPath, offsetMs)
    }

    fun playVideoPath(path: String, offsetMs: Long = 0) {
        val file = File(path)
        Log.d(TAG, "Attempting to play file: ${file.absolutePath} | Exists: ${file.exists()} | CanRead: ${file.canRead()}")
        if (!file.exists()) {
            Log.e(TAG, "CRITICAL: File does not exist at path: ${file.absolutePath}")
            return
        }
        val mediaItem = MediaItem.fromUri(Uri.fromFile(file))
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.setMediaItem(mediaItem, offsetMs)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    fun pause() {
        exoPlayer.playWhenReady = false
    }

    fun resume() {
        exoPlayer.playWhenReady = true
    }

    fun release() {
        exoPlayer.release()
    }

    private companion object {
        const val TAG = "TVPlayer"
    }
}