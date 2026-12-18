package com.accessible.chess

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper

/** Lightweight wrapper around MediaPlayer so production uses Android MediaPlayer and unit tests can verify exact volume/lifecycle calls. */
internal interface BgAudioPlayerHandle {
    val isPlaying: Boolean
    fun setVolume(leftVolume: Float, rightVolume: Float)
    fun start()
    fun pause()
    fun stop()
    fun seekTo(msec: Int)
    fun release()
    fun setOnCompletionListener(listener: () -> Unit)
}

private class AndroidMediaPlayerHandle(
    private val player: MediaPlayer
) : BgAudioPlayerHandle {
    override val isPlaying: Boolean
        get() = try {
            player.isPlaying
        } catch (_: Throwable) {
            false
        }

    override fun setVolume(leftVolume: Float, rightVolume: Float) {
        try {
            player.setVolume(leftVolume, rightVolume)
        } catch (_: Throwable) {
        }
    }

    override fun start() {
        player.start()
    }

    override fun pause() {
        player.pause()
    }

    override fun stop() {
        player.stop()
    }

    override fun seekTo(msec: Int) {
        player.seekTo(msec)
    }

    override fun release() {
        player.release()
    }

    override fun setOnCompletionListener(listener: () -> Unit) {
        player.setOnCompletionListener { listener() }
    }
}

/**
 * Plays user-chosen background music continuously across all screens in the app session,
 * alongside a separate track-preview player for Background Music Settings.
 * Loops the main track from start to finish indefinitely, supports live volume (1..10),
 * pausing a preview in place when background music starts from 0:00, restarting the
 * main track from 0:00 whenever a new game begins, and optional app-only Audio ducking
 * to 20% gain for TalkBack audio focus and in-app TTS announcements.
 */
class BackgroundMusicPlayer internal constructor(
    context: Context,
    private val playerFactory: ((uriString: String, looping: Boolean, onError: () -> Unit) -> BgAudioPlayerHandle?)?
) {
    constructor(context: Context) : this(context, null)

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager: AudioManager? =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val stateLock = Any()

    private val loadExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "chess-music-load").apply { isDaemon = true }
    }

    @Volatile
    private var loadGeneration: Long = 0L

    @Volatile
    private var previewLoadGeneration: Long = 0L

    private var mediaPlayer: BgAudioPlayerHandle? = null
    private var loadedUri: String? = null
    private var prepared: Boolean = false
    private var desiredPlaying: Boolean = false
    private var pausedByLifecycle: Boolean = false

    private var previewPlayer: BgAudioPlayerHandle? = null
    private var previewLoadedUri: String? = null
    private var previewPrepared: Boolean = false

    private var volumeLevel: Int = DEFAULT_VOLUME
    private var duckingEnabled: Boolean = true
    private var appInForeground: Boolean = true
    private var duckedByAudioFocus: Boolean = false
    private var duckedByAppSpeech: Boolean = false
    private var hasAudioFocus: Boolean = false
    private var focusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        handleAudioFocusChange(focusChange)
    }

    val isPlaying: Boolean
        get() = synchronized(stateLock) {
            mediaPlayer?.isPlaying == true
        }

    val isPreviewPlaying: Boolean
        get() = synchronized(stateLock) {
            previewPlayer?.isPlaying == true
        }

    internal val isDucked: Boolean
        get() = synchronized(stateLock) { isCurrentlyDuckedLocked() }

    internal val hasActiveAudioFocus: Boolean
        get() = synchronized(stateLock) { hasAudioFocus }

    internal val currentFocusRequest: AudioFocusRequest?
        get() = synchronized(stateLock) { focusRequest }

    internal val currentEffectiveGain: Float
        get() = synchronized(stateLock) {
            effectiveGain(volumeLevel, isCurrentlyDuckedLocked())
        }

    /**
     * Enables or disables app-only audio ducking.
     * Turning OFF immediately restores full volume and abandons any held audio focus.
     * Turning ON while foregrounded and playing requests audio focus so TalkBack ducking works immediately.
     */
    fun setDuckingEnabled(enabled: Boolean) {
        synchronized(stateLock) {
            if (duckingEnabled == enabled) return
            duckingEnabled = enabled
            if (!enabled) {
                clearDuckingAndAbandonFocusLocked()
            } else if (appInForeground && isAnyPlayerActiveLocked()) {
                requestAudioFocusLocked()
            }
        }
    }

    /**
     * Called directly from [ChessAudioController]'s utterance progress tracking when the first
     * utterance of an in-app announcement starts or when the last live utterance ends/errors/stops.
     * Never pauses, stops, or seeks; applies a single instant setVolume call.
     */
    fun setAppSpeechDucked(active: Boolean) {
        synchronized(stateLock) {
            if (!active) {
                if (!duckedByAppSpeech) return
                duckedByAppSpeech = false
                applyEffectiveVolumeToPreparedPlayersLocked()
                return
            }
            if (!duckingEnabled || !appInForeground || !isAnyPlayerActiveLocked()) {
                return
            }
            if (!duckedByAppSpeech) {
                duckedByAppSpeech = true
                applyEffectiveVolumeToPreparedPlayersLocked()
            }
        }
    }

    /**
     * Called when the player leaves a game: immediately clears any active ducking, restores
     * normal volume, and abandons the audio focus request.
     */
    fun onGameLeft() {
        synchronized(stateLock) {
            loadGeneration++
            clearDuckingAndAbandonFocusLocked()
        }
    }

    /** Starts or resumes [uriString] looping forever at [volume] (1..10). */
    fun play(uriString: String, volume: Int) {
        synchronized(stateLock) {
            volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
            desiredPlaying = true
            pausedByLifecycle = false

            val existing = mediaPlayer
            if (existing != null && prepared && loadedUri == uriString) {
                if (duckingEnabled && appInForeground) {
                    requestAudioFocusLocked()
                }
                applyVolumeLocked(existing)
                try {
                    if (!existing.isPlaying) {
                        existing.start()
                    }
                    return
                } catch (_: Throwable) {
                }
            }

            prepareAndStartLocked(uriString)
        }
    }

    /**
     * Starts or restarts [uriString] from the very beginning (0:00) looping forever at [volume].
     * Re-preparing guarantees exact 0:00 restart across all Android codecs and formats when
     * turning background music ON or entering a game again after leaving with Back.
     */
    fun playFromStart(uriString: String, volume: Int) {
        synchronized(stateLock) {
            volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
            desiredPlaying = true
            pausedByLifecycle = false
            prepareAndStartLocked(uriString)
        }
    }

    /** Alias for restarting the saved background track from 0:00 on a new game entry. */
    fun restartFromBeginning(uriString: String, volume: Int) {
        playFromStart(uriString, volume)
    }

    /** Pauses main playback while keeping the current track loaded so Play resumes cleanly. */
    fun pause() {
        synchronized(stateLock) {
            loadGeneration++
            desiredPlaying = false
            pausedByLifecycle = false
            try {
                val player = mediaPlayer
                if (player != null && prepared && player.isPlaying) {
                    player.pause()
                }
            } catch (_: Throwable) {
            }
            if (!isAnyPlayerActiveLocked()) {
                clearDuckingAndAbandonFocusLocked()
            }
        }
    }

    /** Stops and releases the main background track completely. */
    fun stop() {
        synchronized(stateLock) {
            loadGeneration++
            desiredPlaying = false
            pausedByLifecycle = false
            releasePlayerOnlyLocked()
            if (!isAnyPlayerActiveLocked()) {
                clearDuckingAndAbandonFocusLocked()
            }
        }
    }

    /**
     * Starts or resumes previewing [uriString] in the separate preview player.
     * If the same track was previously paused in place, resumes from that exact position;
     * otherwise loads and starts from the beginning.
     */
    fun playPreview(uriString: String, volume: Int, onCompleted: () -> Unit = {}) {
        synchronized(stateLock) {
            volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)

            // Turn off main background music when a preview starts so it stays off after the preview pauses.
            desiredPlaying = false
            pausedByLifecycle = false
            releasePlayerOnlyLocked()

            val existing = previewPlayer
            if (existing != null && previewPrepared && previewLoadedUri == uriString) {
                if (duckingEnabled && appInForeground) {
                    requestAudioFocusLocked()
                }
                applyVolumeLocked(existing)
                existing.setOnCompletionListener {
                    handlePreviewCompleted(existing, onCompleted)
                }
                try {
                    if (!existing.isPlaying) {
                        existing.start()
                    }
                    return
                } catch (_: Throwable) {
                }
            }

            prepareAndStartPreviewLocked(uriString, onCompleted)
        }
    }

    /** Pauses the preview right where it is without resetting its position. */
    fun pausePreview() {
        synchronized(stateLock) {
            previewLoadGeneration++
            try {
                val player = previewPlayer
                if (player != null && previewPrepared && player.isPlaying) {
                    player.pause()
                }
            } catch (_: Throwable) {
            }
            if (!isAnyPlayerActiveLocked()) {
                clearDuckingAndAbandonFocusLocked()
            }
        }
    }

    /** Stops and releases the preview player completely (used on Save, Back, or track removal). */
    fun stopPreview() {
        synchronized(stateLock) {
            previewLoadGeneration++
            releasePreviewOnlyLocked()
            if (!isAnyPlayerActiveLocked()) {
                clearDuckingAndAbandonFocusLocked()
            }
        }
    }

    /**
     * Updates playback volume (1..10) immediately on both main and preview players without restarting.
     * If currently ducked, applies 20% of the new level now and restores to the new level when ducking ends.
     */
    fun setVolume(volume: Int) {
        synchronized(stateLock) {
            volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
            applyEffectiveVolumeToPreparedPlayersLocked()
        }
    }

    /** Applies the saved app-wide background music state (used on launch, Save, and Back cancel). */
    fun applySavedState(enabled: Boolean, trackUri: String?, volume: Int) {
        synchronized(stateLock) {
            releasePreviewOnlyLocked()
            volumeLevel = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
            if (enabled && !trackUri.isNullOrBlank()) {
                // Delegate to play logic while holding stateLock
                desiredPlaying = true
                pausedByLifecycle = false
                val existing = mediaPlayer
                if (existing != null && prepared && loadedUri == trackUri) {
                    if (duckingEnabled && appInForeground) {
                        requestAudioFocusLocked()
                    }
                    applyVolumeLocked(existing)
                    try {
                        if (!existing.isPlaying) {
                            existing.start()
                        }
                        return
                    } catch (_: Throwable) {
                    }
                }
                prepareAndStartLocked(trackUri)
            } else {
                desiredPlaying = false
                pausedByLifecycle = false
                releasePlayerOnlyLocked()
                clearDuckingAndAbandonFocusLocked()
            }
        }
    }

    /**
     * Called on Activity ON_STOP (app going to background):
     * immediately restores normal volume, abandons audio focus, clears all ducking state,
     * and pauses playback gently so nothing stays ducked or holds audio focus in the background.
     */
    fun onAppBackgrounded() {
        synchronized(stateLock) {
            loadGeneration++
            previewLoadGeneration++
            appInForeground = false
            clearDuckingAndAbandonFocusLocked()
            try {
                val preview = previewPlayer
                if (preview != null && previewPrepared && preview.isPlaying) {
                    preview.pause()
                }
            } catch (_: Throwable) {
            }
            try {
                val player = mediaPlayer
                if (player != null && prepared && player.isPlaying) {
                    player.pause()
                    pausedByLifecycle = true
                }
            } catch (_: Throwable) {
            }
        }
    }

    /** Called on Activity ON_START: resumes main music if it was playing before backgrounding. */
    fun onAppForegrounded() {
        synchronized(stateLock) {
            appInForeground = true
            if (!pausedByLifecycle || !desiredPlaying) return
            pausedByLifecycle = false
            try {
                val player = mediaPlayer
                if (player != null && prepared) {
                    if (duckingEnabled) {
                        requestAudioFocusLocked()
                    }
                    applyVolumeLocked(player)
                    if (!player.isPlaying) {
                        player.start()
                    }
                } else {
                    loadedUri?.let { prepareAndStartLocked(it) }
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun release() {
        synchronized(stateLock) {
            loadGeneration++
            previewLoadGeneration++
            desiredPlaying = false
            pausedByLifecycle = false
            duckedByAudioFocus = false
            duckedByAppSpeech = false
            abandonAudioFocusLocked()
            releasePreviewOnlyLocked()
            releasePlayerOnlyLocked()
        }
    }

    internal fun handleAudioFocusChange(focusChange: Int) {
        synchronized(stateLock) {
            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    if (!duckingEnabled || !appInForeground || !isAnyPlayerActiveLocked()) return
                    if (!duckedByAudioFocus) {
                        duckedByAudioFocus = true
                        applyEffectiveVolumeToPreparedPlayersLocked()
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    if (duckedByAudioFocus) {
                        duckedByAudioFocus = false
                        applyEffectiveVolumeToPreparedPlayersLocked()
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS -> {
                    duckedByAudioFocus = false
                    duckedByAppSpeech = false
                    abandonAudioFocusLocked()
                    applyEffectiveVolumeToPreparedPlayersLocked()
                }
            }
        }
    }

    private fun handlePreviewCompleted(handle: BgAudioPlayerHandle, onCompleted: () -> Unit) {
        synchronized(stateLock) {
            if (handle === previewPlayer) {
                try {
                    handle.seekTo(0)
                } catch (_: Throwable) {
                }
                if (!isAnyPlayerActiveLocked()) {
                    clearDuckingAndAbandonFocusLocked()
                }
                mainHandler.post(onCompleted)
            }
        }
    }

    private fun isAnyPlayerActiveLocked(): Boolean {
        val mainActive = prepared && mediaPlayer?.isPlaying == true
        val previewActive = previewPrepared && previewPlayer?.isPlaying == true
        return mainActive || previewActive
    }

    private fun isCurrentlyDuckedLocked(): Boolean =
        duckingEnabled && appInForeground && (duckedByAudioFocus || duckedByAppSpeech)

    private fun clearDuckingAndAbandonFocusLocked() {
        val wasDucked = duckedByAudioFocus || duckedByAppSpeech
        duckedByAudioFocus = false
        duckedByAppSpeech = false
        if (wasDucked) {
            applyEffectiveVolumeToPreparedPlayersLocked()
        }
        abandonAudioFocusLocked()
    }

    private fun requestAudioFocusLocked() {
        if (!duckingEnabled || !appInForeground) return
        val manager = audioManager ?: return
        if (hasAudioFocus) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(musicAudioAttributes())
                    .setWillPauseWhenDucked(true)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                val res = manager.requestAudioFocus(req)
                focusRequest = req
                hasAudioFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                if (!hasAudioFocus) {
                    focusRequest = null
                }
            } else {
                @Suppress("DEPRECATION")
                val res = manager.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
                hasAudioFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (_: Throwable) {
            hasAudioFocus = false
            focusRequest = null
        }
    }

    private fun abandonAudioFocusLocked() {
        val manager = audioManager ?: run {
            hasAudioFocus = false
            focusRequest = null
            return
        }
        if (!hasAudioFocus && focusRequest == null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { manager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(focusChangeListener)
            }
        } catch (_: Throwable) {
        } finally {
            hasAudioFocus = false
            focusRequest = null
        }
    }

    private fun prepareAndStartLocked(uriString: String) {
        releasePlayerOnlyLocked()
        val gen = ++loadGeneration
        if (playerFactory != null) {
            val handle = try {
                createHandle(uriString, looping = true) {
                    synchronized(stateLock) {
                        releasePlayerOnlyLocked()
                        if (!isAnyPlayerActiveLocked()) {
                            clearDuckingAndAbandonFocusLocked()
                        }
                    }
                }
            } catch (_: Throwable) {
                mediaPlayer = null
                loadedUri = null
                prepared = false
                if (!isAnyPlayerActiveLocked()) {
                    clearDuckingAndAbandonFocusLocked()
                }
                return
            } ?: return
            attachAndStartMainLocked(handle, uriString)
            return
        }

        try {
            loadExecutor.execute {
                var handle: BgAudioPlayerHandle? = null
                try {
                    handle = createHandle(uriString, looping = true) {
                        synchronized(stateLock) {
                            releasePlayerOnlyLocked()
                            if (!isAnyPlayerActiveLocked()) {
                                clearDuckingAndAbandonFocusLocked()
                            }
                        }
                    }
                } catch (_: Throwable) {
                    synchronized(stateLock) {
                        if (gen == loadGeneration) {
                            mediaPlayer = null
                            loadedUri = null
                            prepared = false
                            if (!isAnyPlayerActiveLocked()) {
                                clearDuckingAndAbandonFocusLocked()
                            }
                        }
                    }
                    return@execute
                }
                if (handle == null) return@execute
                synchronized(stateLock) {
                    if (gen != loadGeneration || !desiredPlaying) {
                        try {
                            handle.release()
                        } catch (_: Throwable) {
                        }
                        return@execute
                    }
                    attachAndStartMainLocked(handle, uriString)
                }
            }
        } catch (_: Throwable) {
            mediaPlayer = null
            loadedUri = null
            prepared = false
            if (!isAnyPlayerActiveLocked()) {
                clearDuckingAndAbandonFocusLocked()
            }
        }
    }

    private fun attachAndStartMainLocked(handle: BgAudioPlayerHandle, uriString: String) {
        try {
            handle.setOnCompletionListener {
                synchronized(stateLock) {
                    if (desiredPlaying && handle === mediaPlayer) {
                        try {
                            handle.seekTo(0)
                            handle.start()
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
            if (duckingEnabled && appInForeground) {
                requestAudioFocusLocked()
            }
            applyVolumeLocked(handle)
            handle.start()
            mediaPlayer = handle
            loadedUri = uriString
            prepared = true
        } catch (_: Throwable) {
            try {
                handle.release()
            } catch (_: Throwable) {
            }
            mediaPlayer = null
            loadedUri = null
            prepared = false
            if (!isAnyPlayerActiveLocked()) {
                clearDuckingAndAbandonFocusLocked()
            }
        }
    }

    private fun prepareAndStartPreviewLocked(uriString: String, onCompleted: () -> Unit) {
        releasePreviewOnlyLocked()
        val gen = ++previewLoadGeneration
        if (playerFactory != null) {
            val handle = try {
                createHandle(uriString, looping = false) {
                    synchronized(stateLock) {
                        releasePreviewOnlyLocked()
                        if (!isAnyPlayerActiveLocked()) {
                            clearDuckingAndAbandonFocusLocked()
                        }
                        mainHandler.post(onCompleted)
                    }
                }
            } catch (_: Throwable) {
                previewPlayer = null
                previewLoadedUri = null
                previewPrepared = false
                if (!isAnyPlayerActiveLocked()) {
                    clearDuckingAndAbandonFocusLocked()
                }
                mainHandler.post(onCompleted)
                return
            } ?: run {
                mainHandler.post(onCompleted)
                return
            }
            attachAndStartPreviewLocked(handle, uriString, onCompleted)
            return
        }

        try {
            loadExecutor.execute {
                var handle: BgAudioPlayerHandle? = null
                try {
                    handle = createHandle(uriString, looping = false) {
                        synchronized(stateLock) {
                            releasePreviewOnlyLocked()
                            if (!isAnyPlayerActiveLocked()) {
                                clearDuckingAndAbandonFocusLocked()
                            }
                            mainHandler.post(onCompleted)
                        }
                    }
                } catch (_: Throwable) {
                    synchronized(stateLock) {
                        if (gen == previewLoadGeneration) {
                            previewPlayer = null
                            previewLoadedUri = null
                            previewPrepared = false
                            if (!isAnyPlayerActiveLocked()) {
                                clearDuckingAndAbandonFocusLocked()
                            }
                            mainHandler.post(onCompleted)
                        }
                    }
                    return@execute
                }
                if (handle == null) {
                    synchronized(stateLock) {
                        if (gen == previewLoadGeneration) {
                            mainHandler.post(onCompleted)
                        }
                    }
                    return@execute
                }
                synchronized(stateLock) {
                    if (gen != previewLoadGeneration) {
                        try {
                            handle.release()
                        } catch (_: Throwable) {
                        }
                        return@execute
                    }
                    attachAndStartPreviewLocked(handle, uriString, onCompleted)
                }
            }
        } catch (_: Throwable) {
            previewPlayer = null
            previewLoadedUri = null
            previewPrepared = false
            if (!isAnyPlayerActiveLocked()) {
                clearDuckingAndAbandonFocusLocked()
            }
            mainHandler.post(onCompleted)
        }
    }

    private fun attachAndStartPreviewLocked(
        handle: BgAudioPlayerHandle,
        uriString: String,
        onCompleted: () -> Unit
    ) {
        try {
            handle.setOnCompletionListener {
                handlePreviewCompleted(handle, onCompleted)
            }
            if (duckingEnabled && appInForeground) {
                requestAudioFocusLocked()
            }
            applyVolumeLocked(handle)
            handle.start()
            previewPlayer = handle
            previewLoadedUri = uriString
            previewPrepared = true
        } catch (_: Throwable) {
            try {
                handle.release()
            } catch (_: Throwable) {
            }
            previewPlayer = null
            previewLoadedUri = null
            previewPrepared = false
            if (!isAnyPlayerActiveLocked()) {
                clearDuckingAndAbandonFocusLocked()
            }
            mainHandler.post(onCompleted)
        }
    }

    private fun createHandle(
        uriString: String,
        looping: Boolean,
        onError: () -> Unit
    ): BgAudioPlayerHandle? {
        playerFactory?.let { factory ->
            return factory(uriString, looping, onError)
        }
        val uri = Uri.parse(uriString)
        val mp = MediaPlayer().apply {
            setAudioAttributes(musicAudioAttributes())
            setDataSource(appContext, uri)
            isLooping = looping
            setOnErrorListener { _, _, _ ->
                onError()
                true
            }
            prepare()
        }
        return AndroidMediaPlayerHandle(mp)
    }

    private fun applyEffectiveVolumeToPreparedPlayersLocked() {
        val gain = effectiveGain(volumeLevel, isCurrentlyDuckedLocked())
        mediaPlayer?.let { player ->
            if (prepared) {
                player.setVolume(gain, gain)
            }
        }
        previewPlayer?.let { player ->
            if (previewPrepared) {
                player.setVolume(gain, gain)
            }
        }
    }

    private fun applyVolumeLocked(player: BgAudioPlayerHandle) {
        val gain = effectiveGain(volumeLevel, isCurrentlyDuckedLocked())
        player.setVolume(gain, gain)
    }

    private fun releasePlayerOnlyLocked() {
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

    private fun releasePreviewOnlyLocked() {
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

    private fun musicAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

    companion object {
        const val MIN_VOLUME = 1
        const val MAX_VOLUME = 10
        const val DEFAULT_VOLUME = 5
        const val DUCK_VOLUME_MULTIPLIER = 0.20f

        /** Maps user volume steps 1..10 smoothly to Android MediaPlayer gain 0.1..1.0. */
        fun volumeToGain(level: Int): Float =
            level.coerceIn(MIN_VOLUME, MAX_VOLUME) / 10f

        /** Returns 20% of normal gain while ducked (never zero), or exact normal gain when restored. */
        fun effectiveGain(level: Int, ducked: Boolean): Float {
            val normal = volumeToGain(level)
            return if (ducked) normal * DUCK_VOLUME_MULTIPLIER else normal
        }
    }
}
