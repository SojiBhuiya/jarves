package com.sojibhuiya.jarves.youtube

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the popup player shows. The single source of truth for the player UI. */
data class YouTubePlayerState(
    val video: YouTubeVideo? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val audioOnly: Boolean = false,
    val qualityHeight: Int = 0,
    val statusLine: String = "",
    val canToggleAudioOnly: Boolean = false,
    val issue: YouTubePlaybackIssue? = null
)

/**
 * One ExoPlayer for the whole process, shared by the controller and the playback service,
 * so the lock-screen controls and the popup drive the same playback.
 */
object YouTubePlayerHolder {
    @Volatile
    private var playerRef: ExoPlayer? = null

    fun player(context: Context): ExoPlayer = playerRef ?: synchronized(this) {
        playerRef ?: ExoPlayer.Builder(context.applicationContext).build().also { playerRef = it }
    }

    fun release() {
        playerRef?.run { release() }
        playerRef = null
    }
}

/**
 * The next lower muxed option when the network cannot keep up, or null when already at
 * the lowest. Pure, so it is unit-tested without a player.
 */
internal fun nextLowerOption(
    options: List<StreamCandidate>,
    currentHeight: Int
): StreamCandidate? =
    options.filter { it.height in 1 until currentHeight }.maxByOrNull { it.height }

/**
 * Owns playback: one ExoPlayer, adaptive quality, background audio.
 *
 * Quality works like Netflix: the player starts at the best muxed stream (at most 1080p);
 * if it keeps buffering for [BUFFERING_STEP_DOWN_MS], it steps down to the next lower
 * resolution at the same position instead of stalling.
 *
 * Background audio: playback runs in [YouTubePlaybackService] (a foreground media service),
 * so the audio keeps playing when the phone is locked, with controls on the lock screen.
 * [toggleAudioOnly] switches to the audio-only stream to save data.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class YouTubePlayerController(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
    private val player: ExoPlayer = YouTubePlayerHolder.player(context),
    private val mediaSourceFactory: MediaSource.Factory = DefaultMediaSourceFactory(context),
    private val usePlaybackService: Boolean = true
) {

    companion object {
        /** Buffering longer than this steps the quality down instead of stalling. */
        const val BUFFERING_STEP_DOWN_MS = 5_000L
    }

    private val _state = MutableStateFlow(YouTubePlayerState())
    val state: StateFlow<YouTubePlayerState> = _state.asStateFlow()

    private var options: List<StreamCandidate> = emptyList()
    private var currentOptionIndex: Int = -1
    private var activeStreams: YouTubeStreams? = null
    private var bufferingJob: Job? = null
    private var positionJob: Job? = null
    private val controllerJob = SupervisorJob(scope.coroutineContext[Job])
    private val controllerScope = CoroutineScope(scope.coroutineContext + controllerJob)
    private var disposed = false

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _state.value = _state.value.copy(
                isBuffering = buffering,
                durationMs = player.duration.coerceAtLeast(0L)
            )
            bufferingJob?.cancel()
            bufferingJob = null
            if (buffering && _state.value.video != null) {
                bufferingJob = controllerScope.launch {
                    delay(BUFFERING_STEP_DOWN_MS)
                    stepDown()
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(isPlaying = isPlaying)
        }

        override fun onPlayerError(error: PlaybackException) {
            val video = _state.value.video ?: return
            val source = activeStreams?.source ?: return
            // 0.2.34: pass where the video stopped — the 0.2.33 phone test
            // played 12 s then stopped, and the diagnostics could not say where.
            reportPlayerIssue(media3PlaybackIssue(video.videoId, source, error, player.currentPosition))
        }
    }

    init {
        player.addListener(listener)
    }

    /** Null means an item was submitted and prepared; rendering is reported by Media3. */
    fun play(video: YouTubeVideo, streams: YouTubeStreams): YouTubePlaybackIssue? {
        streams.playbackIssue(video.videoId)?.let { return it }
        val source = checkNotNull(streams.playbackSource())
        val nextOptions = streams.videoOptions.filter { it.hasAudio && playableHttpUrl(it.url) != null }
            .sortedByDescending { it.height }
        val nextIndex = nextOptions.indexOfFirst { it.url == source.url }
        val issue = submit(source, video.videoId, streams.source, 0L, playWhenReady = true) {
            activeStreams = streams
            options = nextOptions
            currentOptionIndex = nextIndex
            _state.value = YouTubePlayerState(
                video = video,
                isBuffering = true,
                audioOnly = source.audioOnly,
                qualityHeight = nextOptions.getOrNull(nextIndex)?.height ?: 0,
                canToggleAudioOnly = !source.audioOnly && streams.playbackSource(audioOnly = true) != null
            )
        }
        if (issue == null) {
            startPositionPolling()
            if (usePlaybackService) startService()
        }
        return issue
    }

    fun pause() {
        player.pause()
    }

    fun resume() {
        player.play()
    }

    /** Mutes or unmutes the own player's audio (0.2.36: voice mute/unmute). */
    fun setMuted(muted: Boolean) {
        player.volume = if (muted) 0f else 1f
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
    }

    /** Switches between video (muxed or merged) and audio, keeping position and play intent. */
    fun toggleAudioOnly() {
        val current = _state.value
        val video = current.video ?: return
        val streams = activeStreams ?: return
        if (!current.canToggleAudioOnly) return
        val source = streams.playbackSource(audioOnly = !current.audioOnly) ?: return
        submit(source, video.videoId, streams.source, player.currentPosition, player.playWhenReady) {
            _state.value = _state.value.copy(audioOnly = source.audioOnly, issue = null, statusLine = "")
        }?.let(::reportPlayerIssue)
    }

    /** Stops playback and hides the player. */
    fun stop() {
        bufferingJob?.cancel()
        bufferingJob = null
        positionJob?.cancel()
        positionJob = null
        player.stop()
        activeStreams = null
        _state.value = YouTubePlayerState()
        if (usePlaybackService) runCatching {
            context.stopService(Intent(context, YouTubePlaybackService::class.java))
        }
    }

    /** Detaches controller jobs and its listener without stopping shared playback. */
    fun dispose() {
        if (disposed) return
        disposed = true
        bufferingJob?.cancel()
        bufferingJob = null
        positionJob?.cancel()
        positionJob = null
        controllerJob.cancel()
        player.removeListener(listener)
    }

    private fun stepDown() {
        val video = _state.value.video ?: return
        val streams = activeStreams ?: return
        if (_state.value.audioOnly || !_state.value.isBuffering) return
        val current = options.getOrNull(currentOptionIndex) ?: return
        val lower = nextLowerOption(options, current.height) ?: return
        val nextStreams = streams.copy(videoUrl = lower.url, videoHasAudio = true)
        val source = nextStreams.playbackSource() ?: return
        submit(source, video.videoId, streams.source, player.currentPosition, player.playWhenReady) {
            activeStreams = nextStreams
            currentOptionIndex = options.indexOf(lower)
            _state.value = _state.value.copy(
                statusLine = "নেট slow — কোয়ালিটি কমানো হচ্ছে",
                qualityHeight = lower.height
            )
        }?.let(::reportPlayerIssue)
    }

    private inline fun submit(
        source: YouTubePlaybackSource,
        videoId: String,
        resolverSource: String,
        positionMs: Long,
        playWhenReady: Boolean,
        onSubmitted: () -> Unit
    ): YouTubePlaybackIssue? {
        var submitted = false
        try {
            val item = MediaItem.Builder().setUri(source.url).setMediaId(videoId).build()
            if (source.companionAudioUrl == null) {
                player.setMediaItem(item, positionMs)
            } else {
                // Two sources in one timeline item, not two sequential playlist items.
                player.setMediaSource(MergingMediaSource(
                    true,
                    true,
                    mediaSourceFactory.createMediaSource(item),
                    mediaSourceFactory.createMediaSource(MediaItem.fromUri(source.companionAudioUrl))
                ), positionMs)
            }
            submitted = true
            onSubmitted()
            player.playWhenReady = playWhenReady
            player.prepare()
            return null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val issue = media3PlaybackIssue(videoId, resolverSource, e)
            if (submitted) reportPlayerIssue(issue)
            return issue
        }
    }

    private fun reportPlayerIssue(issue: YouTubePlaybackIssue) {
        bufferingJob?.cancel()
        bufferingJob = null
        _state.value = _state.value.copy(
            isPlaying = false,
            isBuffering = false,
            issue = issue,
            statusLine = ""
        )
    }

    private fun startService() {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, YouTubePlaybackService::class.java)
            )
        }
    }

    private fun startPositionPolling() {
        if (disposed || positionJob?.isActive == true) return
        positionJob = controllerScope.launch {
            while (true) {
                delay(500)
                val current = _state.value
                if (current.video != null) {
                    _state.value = current.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = player.duration.coerceAtLeast(0L),
                        isPlaying = player.isPlaying
                    )
                }
            }
        }
    }
}

/** Media3 supplies a stable code and (for HTTP rejection) a numeric status. No raw messages. */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun media3PlaybackIssue(
    videoId: String,
    source: String,
    error: Throwable,
    positionMs: Long = 0L
): YouTubePlaybackIssue {
    val playback = error as? PlaybackException
    val cause = playback?.cause ?: error
    val http = generateSequence(cause) { it.cause }.take(8)
        .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
    // Media3's fixed error-code table uses ERROR_CODE_* only for recognized codes.
    // Do not echo custom or invalid numbers, exception messages, or response content.
    val code = playback?.let {
        val name = it.errorCodeName
        if (name.startsWith("ERROR_CODE_")) "$name (${it.errorCode})" else "unknown playback error"
    } ?: "submission"
    val status = http?.responseCode?.let(::safeHttpStatus)
    val diagnostic = "Media3 [${safePlaybackSource(source)}]: $code / ${failureClass(cause)}" +
        (status?.let { " / HTTP $it" } ?: "") +
        // 0.2.34: where the video stopped, when known.
        (if (positionMs > 0) " @ ${positionMs / 1000}s" else "")
    return YouTubePlaybackIssue(videoId, YouTubePlaybackIssue.Kind.PLAYER, diagnostic)
}
