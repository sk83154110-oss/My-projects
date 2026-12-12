package com.accessible.chess

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper

/**
 * Plays user-chosen background music continuously across all screens in the app session,
 * alongside a separate track-preview player for Background Music Settings.
 * Loops the main track from start to finish indefinitely, supports live volume (1..10),
 * pausing a preview in place when background music starts from 0:00, and restarting the
 * main track from 0:00 whenever a new game begins.
 */
class BackgroundMusicPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var mediaPlayer: MediaPlayer? = null
    private var loadedUri: String? = null
    private var prepared: Boolean = false
    private var desiredPlaying: Boolean = false
    private var pausedByLifecycle: Boolean = false

    private var previewPlayer: MediaPlayer? = null
    private var previewLoadedUri: String? = null
    private var previewPrepared: Boolean = false

    private var volumeLevel: Int = DEFAULT_VOLUME

    val isPlaying: Boolean
        get() = try {
            mediaPlayer?.isPlaying == true
        } catch (_: Throwable) {
            false
        }

    val isPreviewPlaying: Boolean
        get() = try {
            previewPlayer?.isPlaying == true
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

    /**
     * Starts or restarts [uriString] from the very beginning (0 ms) looping forever at [volume].
     * Used when turning the background music toggle ON and when starting a new game.
     */
    fun playFromStart(uriString: String, volume: Int) {
        volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
        desiredPlaying = true
        pausedByLifecycle = false

        val existing = mediaPlayer
        if (existing != null && prepared && loadedUri == uriString) {
            applyVolume(existing, volumeLevel)
            try {
                existing.seekTo(0)
                if (!existing.isPlaying) {
                    existing.start()
                }
                return
            } catch (_: Throwable) {
                prepareAndStart(uriString)
                return
            }
        }

        prepareAndStart(uriString)
    }

    /** Alias for restarting the saved background track from the very beginning on a new game. */
    fun restartFromBeginning(uriString: String, volume: Int) {
        playFromStart(uriString, volume)
    }

    /** Pauses main playback while keeping the current track loaded so Play resumes cleanly. */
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

    /** Stops and releases the main background track completely. */
    fun stop() {
        desiredPlaying = false
        pausedByLifecycle = false
        releasePlayerOnly()
    }

    /**
     * Starts or resumes previewing [uriString] in the separate preview player.
     * If the same track was previously paused in place, resumes from that exact position;
     * otherwise loads and starts from the beginning.
     */
    fun playPreview(uriString: String, volume: Int, onCompleted: () -> Unit = {}) {
        volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)

        // Pause main background music if it is currently audible so two tracks never overlap.
        try {
            val main = mediaPlayer
            if (main != null && prepared && main.isPlaying) {
                main.pause()
            }
        } catch (_: Throwable) {
        }

        val existing = previewPlayer
        if (existing != null && previewPrepared && previewLoadedUri == uriString) {
            applyVolume(existing, volumeLevel)
            existing.setOnCompletionListener { mp ->
                if (mp === previewPlayer) {
                    try {
                        mp.seekTo(0)
                    } catch (_: Throwable) {
                    }
                    mainHandler.post(onCompleted)
                }
            }
            try {
                if (!existing.isPlaying) {
                    existing.start()
                }
                return
            } catch (_: Throwable) {
                prepareAndStartPreview(uriString, onCompleted)
                return
            }
        }

        prepareAndStartPreview(uriString, onCompleted)
    }

    /** Pauses the preview right where it is without resetting its position. */
    fun pausePreview() {
        try {
            val player = previewPlayer
            if (player != null && previewPrepared && player.isPlaying) {
                player.pause()
            }
        } catch (_: Throwable) {
        }
    }

    /** Stops and releases the preview player completely (used on Save, Back, or track removal). */
    fun stopPreview() {
        releasePreviewOnly()
    }

    /** Updates playback volume (1..10) immediately on both main and preview players without restarting. */
    fun setVolume(volume: Int) {
        volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
        mediaPlayer?.let { player ->
            if (prepared) {
                applyVolume(player, volumeLevel)
            }
        }
        previewPlayer?.let { player ->
            if (previewPrepared) {
                applyVolume(player, volumeLevel)
            }
        }
    }

    /** Applies the saved app-wide background music state (used on launch, Save, and Back cancel). */
    fun applySavedState(enabled: Boolean, trackUri: String?, volume: Int) {
        releasePreviewOnly()
        volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
        if (enabled && !trackUri.isNullOrBlank()) {
            play(trackUri, volumeLevel)
        } else {
            stop()
        }
    }

    /** Pauses gently when the entire app goes to the background; never called on in-app screen changes. */
    fun onAppBackgrounded() {
        pausePreview()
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
        releasePreviewOnly()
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

    private fun prepareAndStartPreview(uriString: String, onCompleted: () -> Unit) {
        releasePreviewOnly()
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
                isLooping = false
                setOnCompletionListener { mp ->
                    if (mp === previewPlayer) {
                        try {
                            mp.seekTo(0)
                        } catch (_: Throwable) {
                        }
                        mainHandler.post(onCompleted)
                    }
                }
                setOnErrorListener { _, _, _ ->
                    releasePreviewOnly()
                    mainHandler.post(onCompleted)
                    true
                }
                prepare()
                applyVolume(this, volumeLevel)
                start()
            }
            previewPlayer = player
            previewLoadedUri = uriString
            previewPrepared = true
        } catch (_: Throwable) {
            try {
                player?.release()
            } catch (_: Throwable) {
            }
            previewPlayer = null
            previewLoadedUri = null
            previewPrepared = false
            mainHandler.post(onCompleted)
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

    private fun releasePreviewOnly() {
        val player = previewPlayer
        previewPlayer = null
        previewLoadedUri = null
        previewPrepared = false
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
