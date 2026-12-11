package com.accessible.chess

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri

/**
 * Plays user-chosen background music continuously across all screens in the app session.
 * Loops the entire track from start to finish indefinitely, supports live volume (1..10),
 * play/pause without losing position, and never interrupts short game SFX or TTS.
 */
class BackgroundMusicPlayer(context: Context) {
    private val appContext = context.applicationContext

    private var mediaPlayer: MediaPlayer? = null
    private var loadedUri: String? = null
    private var prepared: Boolean = false
    private var desiredPlaying: Boolean = false
    private var pausedByLifecycle: Boolean = false
    private var volumeLevel: Int = DEFAULT_VOLUME

    val isPlaying: Boolean
        get() = try {
            mediaPlayer?.isPlaying == true
        } catch (_: Throwable) {
            false
        }

    /** Starts or resumes [uriString] looping forever at [volume] (1..10). */
    fun play(uriString: String, volume: Int) {
        volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
        desiredPlaying = true
        pausedByLifecycle = false

        val existing = mediaPlayer
        if (existing != null && prepared && loadedUri == uriString) {
            applyVolume(existing, volumeLevel)
            try {
                if (!existing.isPlaying) {
                    existing.start()
                }
            } catch (_: Throwable) {
                prepareAndStart(uriString)
            }
            return
        }

        prepareAndStart(uriString)
    }

    /** Pauses playback while keeping the current track loaded so Play resumes cleanly. */
    fun pause() {
        desiredPlaying = false
        pausedByLifecycle = false
        try {
            val player = mediaPlayer
            if (player != null && prepared && player.isPlaying) {
                player.pause()
            }
        } catch (_: Throwable) {
        }
    }

    /** Stops and releases the active track completely. */
    fun stop() {
        desiredPlaying = false
        pausedByLifecycle = false
        releasePlayerOnly()
    }

    /** Updates playback volume (1..10) immediately without restarting the track. */
    fun setVolume(volume: Int) {
        volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
        mediaPlayer?.let { player ->
            if (prepared) {
                applyVolume(player, volumeLevel)
            }
        }
    }

    /** Applies the saved app-wide background music state (used on launch, Save, and Back cancel). */
    fun applySavedState(enabled: Boolean, trackUri: String?, volume: Int) {
        volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
        if (enabled && !trackUri.isNullOrBlank()) {
            play(trackUri, volumeLevel)
        } else {
            stop()
        }
    }

    /** Pauses gently when the entire app goes to the background; never called on in-app screen changes. */
    fun onAppBackgrounded() {
        try {
            val player = mediaPlayer
            if (player != null && prepared && player.isPlaying) {
                player.pause()
                pausedByLifecycle = true
            }
        } catch (_: Throwable) {
        }
    }

    /** Resumes if music was playing before the app went to the background. */
    fun onAppForegrounded() {
        if (!pausedByLifecycle || !desiredPlaying) return
        pausedByLifecycle = false
        try {
            val player = mediaPlayer
            if (player != null && prepared) {
                applyVolume(player, volumeLevel)
                if (!player.isPlaying) {
                    player.start()
                }
            } else {
                loadedUri?.let { prepareAndStart(it) }
            }
        } catch (_: Throwable) {
        }
    }

    fun release() {
        desiredPlaying = false
        pausedByLifecycle = false
        releasePlayerOnly()
    }

    private fun prepareAndStart(uriString: String) {
        releasePlayerOnly()
        var player: MediaPlayer? = null
        try {
            val uri = Uri.parse(uriString)
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(appContext, uri)
                isLooping = true
                // Belt-and-suspenders loop restart in case a device codec ignores isLooping.
                setOnCompletionListener { mp ->
                    if (desiredPlaying && mp === mediaPlayer) {
                        try {
                            mp.seekTo(0)
                            mp.start()
                        } catch (_: Throwable) {
                        }
                    }
                }
                setOnErrorListener { _, _, _ ->
                    releasePlayerOnly()
                    true
                }
                prepare()
                applyVolume(this, volumeLevel)
                start()
            }
            mediaPlayer = player
            loadedUri = uriString
            prepared = true
        } catch (_: Throwable) {
            try {
                player?.release()
            } catch (_: Throwable) {
            }
            mediaPlayer = null
            loadedUri = null
            prepared = false
        }
    }

    private fun applyVolume(player: MediaPlayer, level: Int) {
        val gain = volumeToGain(level)
        try {
            player.setVolume(gain, gain)
        } catch (_: Throwable) {
        }
    }

    private fun releasePlayerOnly() {
        val player = mediaPlayer
        mediaPlayer = null
        loadedUri = null
        prepared = false
        if (player != null) {
            try {
                if (player.isPlaying) {
                    player.stop()
                }
            } catch (_: Throwable) {
            }
            try {
                player.release()
            } catch (_: Throwable) {
            }
        }
    }

    companion object {
        const val MIN_VOLUME = 1
        const val MAX_VOLUME = 10
        const val DEFAULT_VOLUME = 5

        /** Maps user volume steps 1..10 smoothly to Android MediaPlayer gain 0.1..1.0. */
        fun volumeToGain(level: Int): Float =
            level.coerceIn(MIN_VOLUME, MAX_VOLUME) / 10f
    }
}
