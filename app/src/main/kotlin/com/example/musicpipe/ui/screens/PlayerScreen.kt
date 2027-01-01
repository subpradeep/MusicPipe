package com.example.musicpipe.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.example.musicpipe.model.PlayerState
import com.example.musicpipe.model.RepeatMode
import com.example.musicpipe.model.ThumbnailResolution
import com.example.musicpipe.model.Track
import com.example.musicpipe.model.formatTime
import com.example.musicpipe.ui.components.ArtworkImage
import com.example.musicpipe.ui.components.TonalCircleIconButton
import com.example.musicpipe.ui.components.TrackRow
import com.example.musicpipe.ui.theme.MonoSmallStyle

@Composable
fun PlayerScreen(
  playerState: PlayerState,
  darkTheme: Boolean,
  thumbnailResolution: ThumbnailResolution,
  isLiked: Boolean,
  isDownloaded: Boolean,
  isDownloading: Boolean,
  onMinimize: () -> Unit,
  onToggleTheme: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onSkipNext: () -> Unit,
  onSkipPrevious: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onToggleShuffle: () -> Unit,
  onCycleRepeat: () -> Unit,
  onToggleLike: (Track) -> Unit,
  onDownload: (Track) -> Unit,
  onAddToPlaylist: (Track) -> Unit,
  onSelectQueueIndex: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val track = playerState.currentTrack ?: return
  var isDraggingSlider by remember { mutableStateOf(false) }
  var dragProgress by remember { mutableFloatStateOf(0f) }

  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()
  val dismissOffsetY = remember { Animatable(0f) }
  val density = LocalDensity.current
  val dismissThresholdPx = with(density) { 120.dp.toPx() }
  val currentOnMinimize by rememberUpdatedState(onMinimize)
  var hasMinimized by remember(track.id) { mutableStateOf(false) }

  fun triggerMinimize() {
    if (!hasMinimized) {
      hasMinimized = true
      currentOnMinimize()
    }
  }

  fun settleDismissDrag(velocityY: Float = 0f) {
    if (dismissOffsetY.value > dismissThresholdPx || (dismissOffsetY.value > 0f && velocityY > 1200f)) {
      triggerMinimize()
    } else if (dismissOffsetY.value > 0f) {
      scope.launch {
        dismissOffsetY.animateTo(
          targetValue = 0f,
          animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        )
      }
    }
  }

  val swipeToMinimizeConnection = remember(dismissThresholdPx) {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && available.y < 0f && dismissOffsetY.value > 0f) {
          val consumedY = available.y.coerceAtLeast(-dismissOffsetY.value)
          scope.launch { dismissOffsetY.snapTo(dismissOffsetY.value + consumedY) }
          return Offset(0f, consumedY)
        }
        return Offset.Zero
      }

      override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
      ): Offset {
        if (source == NestedScrollSource.UserInput && available.y > 0f) {
          val target = (dismissOffsetY.value + available.y).coerceAtLeast(0f)
          scope.launch { dismissOffsetY.snapTo(target) }
          return Offset(0f, available.y)
        }
        return Offset.Zero
      }

      override suspend fun onPreFling(available: Velocity): Velocity {
        if (dismissOffsetY.value > 0f) {
          settleDismissDrag(available.y)
          return available
        }
        return Velocity.Zero
      }
    }
  }

  val liveProgress = if (playerState.durationMs > 0L) {
    (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }
  val displayedProgress = if (isDraggingSlider) dragProgress else liveProgress
  val displayedPositionMs = if (isDraggingSlider) {
    (dragProgress * playerState.durationMs).toLong()
  } else {
    playerState.positionMs
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .graphicsLayer { translationY = dismissOffsetY.value }
      .nestedScroll(swipeToMinimizeConnection)
      .background(MaterialTheme.colorScheme.surface)
      .statusBarsPadding()
      .navigationBarsPadding(),
  ) {
    // Contextual Top App Bar matching Stitch MusicPlayer.html
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .pointerInput(dismissThresholdPx) {
          val velocityTracker = VelocityTracker()
          var totalDragY = 0f
          detectVerticalDragGestures(
            onDragStart = {
              velocityTracker.resetTracking()
              totalDragY = dismissOffsetY.value
            },
            onVerticalDrag = { change, dragAmount ->
              if (dragAmount > 0f || dismissOffsetY.value > 0f) {
                change.consume()
                totalDragY = (totalDragY + dragAmount).coerceAtLeast(0f)
                velocityTracker.addPosition(change.uptimeMillis, Offset(0f, totalDragY))
                scope.launch { dismissOffsetY.snapTo(totalDragY) }
              }
            },
            onDragEnd = {
              settleDismissDrag(velocityTracker.calculateVelocity().y)
            },
            onDragCancel = { settleDismissDrag() },
          )
        }
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      TonalCircleIconButton(
        icon = Icons.Rounded.KeyboardArrowDown,
        contentDescription = "Minimize player",
        onClick = onMinimize,
      )

      Column(
        modifier = Modifier
          .weight(1f)
          .padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = "NOW PLAYING",
          style = MonoSmallStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = playerState.contextTitle,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center,
        )
      }

      TonalCircleIconButton(
        icon = if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
        contentDescription = "Toggle theme",
        onClick = onToggleTheme,
      )
    }

    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      // Album Artwork Frame
      item {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(24.dp),
        ) {
          ArtworkImage(
            url = track.thumbnailUrl,
            contentDescription = track.title,
            modifier = Modifier
              .fillMaxSize()
              .padding(8.dp),
            shape = RoundedCornerShape(16.dp),
            resolution = thumbnailResolution,
          )
        }
      }

      // Title, Artist, Like & Quality Badge
      item {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(
              modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = track.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            TonalCircleIconButton(
              icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
              contentDescription = if (isLiked) "Remove from liked" else "Save to liked",
              onClick = { onToggleLike(track) },
              contentColor = if (isLiked) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            val badge = playerState.activeQualityBadge.ifBlank { track.qualityBadge }
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
              Text(
                text = if (playerState.isResolving) "EXTRACTING STREAM…" else badge,
                style = MonoSmallStyle,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              IconButton(
                onClick = { onAddToPlaylist(track) },
                modifier = Modifier.size(36.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.PlaylistAdd,
                  contentDescription = "Add to playlist",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(
                onClick = { onDownload(track) },
                modifier = Modifier.size(36.dp),
              ) {
                if (isDownloading) {
                  CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                    color = MaterialTheme.colorScheme.primary,
                  )
                } else {
                  Icon(
                    imageVector = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                    contentDescription = if (isDownloaded) "Downloaded" else "Download audio offline",
                    tint = if (isDownloaded) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant
                    },
                  )
                }
              }
            }
          }

          if (playerState.errorMessage != null) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(12.dp),
            ) {
              Text(
                text = playerState.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
          }
        }
      }

      // Scrubber & Timestamps
      item {
        Column {
          Slider(
            value = displayedProgress,
            onValueChange = {
              isDraggingSlider = true
              dragProgress = it
            },
            onValueChangeFinished = {
              isDraggingSlider = false
              if (playerState.durationMs > 0L) {
                onSeekTo((dragProgress * playerState.durationMs).toLong())
              }
            },
            colors = SliderDefaults.colors(
              thumbColor = MaterialTheme.colorScheme.primary,
              activeTrackColor = MaterialTheme.colorScheme.primary,
              inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = formatTime(displayedPositionMs),
              style = MonoSmallStyle,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = formatTime(playerState.durationMs),
              style = MonoSmallStyle,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // Primary Transport Controls
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          IconButton(onClick = onToggleShuffle) {
            Icon(
              imageVector = Icons.Rounded.Shuffle,
              contentDescription = "Shuffle",
              tint = if (playerState.shuffleEnabled) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            )
          }

          TonalCircleIconButton(
            icon = Icons.Rounded.SkipPrevious,
            contentDescription = "Previous track",
            onClick = onSkipPrevious,
            modifier = Modifier.size(52.dp),
          )

          Box(
            modifier = Modifier
              .size(68.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primary)
              .clickable(onClick = onTogglePlayPause),
            contentAlignment = Alignment.Center,
          ) {
            if (playerState.isResolving || playerState.isBuffering) {
              CircularProgressIndicator(
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(28.dp),
              )
            } else {
              Icon(
                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(34.dp),
              )
            }
          }

          TonalCircleIconButton(
            icon = Icons.Rounded.SkipNext,
            contentDescription = "Next track",
            onClick = onSkipNext,
            modifier = Modifier.size(52.dp),
          )

          IconButton(onClick = onCycleRepeat) {
            Icon(
              imageVector = if (playerState.repeatMode == RepeatMode.ONE) {
                Icons.Rounded.RepeatOne
              } else {
                Icons.Rounded.Repeat
              },
              contentDescription = "Repeat mode",
              tint = if (playerState.repeatMode != RepeatMode.OFF) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            )
          }
        }
      }

      // Queue & Other Songs in Playlist (matches Stitch MusicPlayer.html!)
      if (playerState.isPlaylistContext && playerState.queue.size > 1) {
        val nextIndex = playerState.currentIndex + 1
        if (nextIndex in playerState.queue.indices) {
          val upNext = playerState.queue[nextIndex]
          item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Up next",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "QUEUE · 1",
                  style = MonoSmallStyle,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
              ) {
                Box(modifier = Modifier.padding(8.dp)) {
                  TrackRow(
                    track = upNext,
                    onPlayClick = { onSelectQueueIndex(nextIndex) },
                  )
                }
              }
            }
          }
        }

        val otherIndices = playerState.queue.indices.filter {
          it != playerState.currentIndex && it != playerState.currentIndex + 1
        }
        if (otherIndices.isNotEmpty()) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Other songs in playlist",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "${otherIndices.size} TRACKS",
                  style = MonoSmallStyle,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
              ) {
                Column(
                  modifier = Modifier.padding(8.dp),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  otherIndices.forEach { idx ->
                    TrackRow(
                      track = playerState.queue[idx],
                      onPlayClick = { onSelectQueueIndex(idx) },
                    )
                  }
                }
              }
            }
          }
        }
      }

      item { Spacer(Modifier.height(16.dp)) }
    }
  }
}
