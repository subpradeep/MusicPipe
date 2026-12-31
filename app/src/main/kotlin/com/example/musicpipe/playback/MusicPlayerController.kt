package com.example.musicpipe.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.musicpipe.data.NewPipeRepository
import com.example.musicpipe.model.AudioQualityPreference
import com.example.musicpipe.model.DownloadedTrack
import com.example.musicpipe.model.PlayerState
import com.example.musicpipe.model.RepeatMode
import com.example.musicpipe.model.Track
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * Coordinates Media3 MediaController with lazy NewPipeExtractor audio stream resolution.
 */
class MusicPlayerController(
  private val context: Context,
  private val repository: NewPipeRepository,
  private val getQualityPreference: () -> AudioQualityPreference,
  private val isAutoplayEnabled: () -> Boolean,
  private val getDownloadedTrack: (String) -> DownloadedTrack?,
  private val onTrackStarted: (Track) -> Unit,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _state = MutableStateFlow(PlayerState())
  val state: StateFlow<PlayerState> = _state.asStateFlow()

  private var controllerFuture: ListenableFuture<MediaController>? = null
  private var controller: MediaController? = null
  private var resolveJob: Job? = null
  private var progressJob: Job? = null

  private val playerListener = object : Player.Listener {
    override fun onIsPlayingChanged(isPlaying: Boolean) {
      _state.update { it.copy(isPlaying = isPlaying) }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
      val buffering = playbackState == Player.STATE_BUFFERING
      _state.update {
        it.copy(
          isBuffering = buffering,
          durationMs = (controller?.duration ?: 0L).coerceAtLeast(0L).let { d ->
            if (d > 0L) d else (it.currentTrack?.durationSeconds ?: 0L) * 1000L
          },
        )
      }
      if (playbackState == Player.STATE_ENDED) {
        handleTrackEnded()
      }
    }

    override fun onPlayerError(error: PlaybackException) {
      Log.e(TAG, "ExoPlayer error: ${error.errorCodeName}", error)
      _state.update {
        it.copy(
          isPlaying = false,
          isBuffering = false,
          errorMessage = "Playback failed (${error.errorCodeName}). Tap play to retry.",
        )
      }
    }
  }

  fun connect() {
    if (controllerFuture != null) return
    val token = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
    val future = MediaController.Builder(context, token).buildAsync()
    controllerFuture = future
    future.addListener(
      {
        runCatching {
          val mc = future.get()
          controller = mc
          mc.addListener(playerListener)
          startProgressUpdates()
        }.onFailure {
          Log.e(TAG, "Failed to connect MediaController", it)
        }
      },
      ContextCompat.getMainExecutor(context),
    )
  }

  fun release() {
    resolveJob?.cancel()
    progressJob?.cancel()
    controller?.removeListener(playerListener)
    controllerFuture?.let { MediaController.releaseFuture(it) }
    controllerFuture = null
    controller = null
  }

  fun playSingleTrack(track: Track) {
    playQueue(
      tracks = listOf(track),
      startIndex = 0,
      contextTitle = "Single track",
      isPlaylist = false,
    )
  }

  fun playQueue(
    tracks: List<Track>,
    startIndex: Int,
    contextTitle: String = "Queue",
    isPlaylist: Boolean = tracks.size > 1,
  ) {
    if (tracks.isEmpty()) return
    val clampedIndex = startIndex.coerceIn(0, tracks.lastIndex)
    val track = tracks[clampedIndex]

    _state.update {
      it.copy(
        currentTrack = track,
        queue = tracks,
        currentIndex = clampedIndex,
        contextTitle = contextTitle,
        isPlaylistContext = isPlaylist,
        isResolving = true,
        isPlaying = false,
        positionMs = 0L,
        durationMs = track.durationSeconds * 1000L,
        activeQualityBadge = track.qualityBadge,
        errorMessage = null,
      )
    }

    onTrackStarted(track)
    resolveAndPlay(track)
  }

  fun togglePlayPause() {
    val current = _state.value
    val mc = controller
    if (current.currentTrack == null) return

    if (current.errorMessage != null && !current.isResolving) {
      resolveAndPlay(current.currentTrack)
      return
    }

    if (mc != null && mc.mediaItemCount > 0) {
      if (mc.isPlaying) mc.pause() else mc.play()
    } else if (!current.isResolving) {
      resolveAndPlay(current.currentTrack)
    }
  }

  fun seekTo(positionMs: Long) {
    val clamped = positionMs.coerceAtLeast(0L)
    controller?.seekTo(clamped)
    _state.update { it.copy(positionMs = clamped) }
  }

  fun skipNext() {
    val s = _state.value
    if (s.queue.isEmpty()) return
    val nextIndex = if (s.shuffleEnabled && s.queue.size > 1) {
      (s.queue.indices - s.currentIndex).random()
    } else if (s.currentIndex + 1 < s.queue.size) {
      s.currentIndex + 1
    } else if (s.repeatMode == RepeatMode.ALL) {
      0
    } else {
      return
    }
    playQueue(s.queue, nextIndex, s.contextTitle, s.isPlaylistContext)
  }

  fun skipPrevious() {
    val s = _state.value
    if (s.positionMs > 4000L) {
      seekTo(0L)
      return
    }
    if (s.queue.isEmpty()) return
    val prevIndex = if (s.currentIndex > 0) {
      s.currentIndex - 1
    } else if (s.repeatMode == RepeatMode.ALL) {
      s.queue.lastIndex
    } else {
      0
    }
    playQueue(s.queue, prevIndex, s.contextTitle, s.isPlaylistContext)
  }

  fun toggleShuffle() {
    _state.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
  }

  fun cycleRepeat() {
    _state.update {
      val next = when (it.repeatMode) {
        RepeatMode.OFF -> RepeatMode.ALL
        RepeatMode.ALL -> RepeatMode.ONE
        RepeatMode.ONE -> RepeatMode.OFF
      }
      it.copy(repeatMode = next)
    }
  }

  fun dismissError() {
    _state.update { it.copy(errorMessage = null) }
  }

  private fun resolveAndPlay(track: Track) {
    resolveJob?.cancel()
    resolveJob = scope.launch {
      // Check offline download first!
      val downloaded = getDownloadedTrack(track.id)
      if (downloaded != null && File(downloaded.filePath).exists()) {
        startPlayback(
          track = track,
          mediaUri = Uri.fromFile(File(downloaded.filePath)),
          mimeType = null,
          qualityBadge = "${downloaded.qualityLabel} · OFFLINE",
        )
        return@launch
      }

      if (track.streamUrl.isBlank()) {
        _state.update {
          it.copy(
            isResolving = false,
            errorMessage = "No stream source available for this track.",
          )
        }
        return@launch
      }

      val result = repository.resolveAudioStream(track.streamUrl, getQualityPreference())
      result.onSuccess { resolved ->
        startPlayback(
          track = track,
          mediaUri = Uri.parse(resolved.streamUrl),
          mimeType = resolved.mimeType,
          qualityBadge = resolved.qualityBadge,
        )
      }.onFailure { err ->
        _state.update {
          it.copy(
            isResolving = false,
            isBuffering = false,
            isPlaying = false,
            errorMessage = err.message ?: "Could not extract audio stream.",
          )
        }
      }
    }
  }

  private fun startPlayback(
    track: Track,
    mediaUri: Uri,
    mimeType: String?,
    qualityBadge: String,
  ) {
    val mc = controller
    if (mc == null) {
      connect()
      _state.update {
        it.copy(
          isResolving = false,
          errorMessage = "Audio engine is starting — tap play in a moment.",
        )
      }
      return
    }

    val metadata = MediaMetadata.Builder()
      .setTitle(track.title)
      .setArtist(track.artist)
      .setArtworkUri(track.thumbnailUrl.takeIf { it.isNotBlank() }?.let(Uri::parse))
      .build()

    val itemBuilder = MediaItem.Builder()
      .setMediaId(track.id)
      .setUri(mediaUri)
      .setMediaMetadata(metadata)

    if (!mimeType.isNullOrBlank()) {
      itemBuilder.setMimeType(mimeType)
    }

    mc.setMediaItem(itemBuilder.build())
    mc.prepare()
    mc.play()

    _state.update {
      it.copy(
        isResolving = false,
        isBuffering = true,
        activeQualityBadge = qualityBadge,
        errorMessage = null,
      )
    }
  }

  private fun handleTrackEnded() {
    val s = _state.value
    when (s.repeatMode) {
      RepeatMode.ONE -> {
        seekTo(0L)
        controller?.play()
      }
      else -> {
        if (s.currentIndex + 1 < s.queue.size || s.repeatMode == RepeatMode.ALL) {
          skipNext()
        } else if (isAutoplayEnabled() && s.currentTrack?.streamUrl?.isNotBlank() == true) {
          scope.launch {
            val related = repository.fetchRelatedTracks(s.currentTrack.streamUrl)
              .getOrDefault(emptyList())
              .filter { r -> s.queue.none { q -> q.id == r.id } }
            if (related.isNotEmpty()) {
              val extended = s.queue + related
              playQueue(extended, s.currentIndex + 1, "Autoplay radio", isPlaylist = true)
            }
          }
        }
      }
    }
  }

  private fun startProgressUpdates() {
    progressJob?.cancel()
    progressJob = scope.launch {
      while (true) {
        val mc = controller
        if (mc != null && mc.mediaItemCount > 0) {
          val pos = mc.currentPosition.coerceAtLeast(0L)
          val dur = mc.duration.coerceAtLeast(0L)
          _state.update {
            it.copy(
              positionMs = pos,
              durationMs = if (dur > 0L) dur else it.durationMs,
              isPlaying = mc.isPlaying,
            )
          }
        }
        delay(500L)
      }
    }
  }

  companion object {
    private const val TAG = "MusicPlayerController"
  }
}
