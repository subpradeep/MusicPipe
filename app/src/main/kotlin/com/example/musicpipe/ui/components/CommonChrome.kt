package com.example.musicpipe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.musicpipe.model.BottomTab
import com.example.musicpipe.model.PlayerState
import com.example.musicpipe.model.ThumbnailResolution
import com.example.musicpipe.model.Track
import com.example.musicpipe.model.resolveThumbnailUrl
import com.example.musicpipe.ui.theme.MonoSmallStyle

@Composable
fun MusicPipeTopBar(
  darkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.surface)
      .statusBarsPadding()
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.GraphicEq,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.size(20.dp),
        )
      }
      Spacer(Modifier.width(10.dp))
      Column {
        Text(
          text = "Music Pipe",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "HI-FI STREAM",
          style = MonoSmallStyle,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      TonalCircleIconButton(
        icon = if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
        contentDescription = if (darkTheme) "Switch to light mode" else "Switch to dark mode",
        onClick = onToggleTheme,
      )
      TonalCircleIconButton(
        icon = Icons.Rounded.Menu,
        contentDescription = "Open settings menu",
        onClick = onOpenSettings,
      )
    }
  }
}

@Composable
fun TonalCircleIconButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerLow,
  contentColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
  IconButton(
    onClick = onClick,
    modifier = modifier
      .size(40.dp)
      .clip(CircleShape)
      .background(containerColor),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = contentColor,
      modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
fun ArtworkImage(
  url: String,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  shape: Shape = RoundedCornerShape(12.dp),
  resolution: ThumbnailResolution = ThumbnailResolution.LOW,
) {
  val context = LocalContext.current
  val preferredUrl = remember(url, resolution) { resolveThumbnailUrl(url, resolution) }
  var useFallbackUrl by remember(url, resolution) { mutableStateOf(false) }
  val activeUrl = if (useFallbackUrl) url else preferredUrl

  val imageRequest = remember(context, activeUrl, resolution) {
    ImageRequest.Builder(context)
      .data(activeUrl)
      .size(resolution.targetSizePx)
      .crossfade(true)
      .build()
  }

  Box(
    modifier = modifier
      .clip(shape)
      .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    contentAlignment = Alignment.Center,
  ) {
    if (url.isBlank()) {
      Icon(
        imageVector = Icons.Rounded.MusicNote,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxSize(0.42f),
      )
    } else {
      SubcomposeAsyncImage(
        model = imageRequest,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
        onError = {
          if (!useFallbackUrl && preferredUrl != url) {
            useFallbackUrl = true
          }
        },
        loading = {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.MusicNote,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxSize(0.35f),
            )
          }
        },
        error = {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.MusicNote,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.fillMaxSize(0.35f),
            )
          }
        },
      )
    }
  }
}

@Composable
fun TrackRow(
  track: Track,
  isCurrentTrack: Boolean = false,
  onPlayClick: () -> Unit,
  onRowClick: () -> Unit = onPlayClick,
  onAddToPlaylist: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(
        if (isCurrentTrack) {
          MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        } else {
          androidx.compose.ui.graphics.Color.Transparent
        },
      )
      .clickable(onClick = onRowClick)
      .padding(horizontal = 8.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ArtworkImage(
      url = track.thumbnailUrl,
      contentDescription = track.title,
      modifier = Modifier.size(48.dp),
      shape = RoundedCornerShape(10.dp),
    )

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = track.title,
        style = MaterialTheme.typography.titleSmall,
        color = if (isCurrentTrack) {
          MaterialTheme.colorScheme.primary
        } else {
          MaterialTheme.colorScheme.onSurface
        },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(2.dp))
      val subtitle = buildString {
        append(track.artist)
        if (track.durationSeconds > 0L) {
          append(" · ")
          append(track.formattedDuration)
        }
      }
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (onAddToPlaylist != null) {
      IconButton(
        onClick = onAddToPlaylist,
        modifier = Modifier.size(34.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.PlaylistAdd,
          contentDescription = "Add ${track.title} to playlist",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )
      }
    }

    Box(
      modifier = Modifier
        .size(36.dp)
        .clip(CircleShape)
        .background(
          if (isCurrentTrack) {
            MaterialTheme.colorScheme.primary
          } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
          },
        )
        .clickable(onClick = onPlayClick),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.PlayArrow,
        contentDescription = "Play ${track.title}",
        tint = if (isCurrentTrack) {
          MaterialTheme.colorScheme.onPrimary
        } else {
          MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@Composable
fun MusicPipeMiniPlayer(
  playerState: PlayerState,
  onClick: () -> Unit,
  onTogglePlayPause: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val track = playerState.currentTrack ?: return
  val progress = if (playerState.durationMs > 0L) {
    (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp)
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(16.dp),
    tonalElevation = 2.dp,
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        ArtworkImage(
          url = track.thumbnailUrl,
          contentDescription = track.title,
          modifier = Modifier.size(44.dp),
          shape = RoundedCornerShape(10.dp),
        )

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.height(2.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = track.artist,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            val badge = playerState.activeQualityBadge.ifBlank { track.qualityBadge }
            if (badge.isNotBlank()) {
              Text(
                text = badge.take(18),
                style = MonoSmallStyle,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
              )
            }
          }
        }

        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onTogglePlayPause),
          contentAlignment = Alignment.Center,
        ) {
          if (playerState.isResolving || playerState.isBuffering) {
            CircularProgressIndicator(
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp),
            )
          } else {
            Icon(
              imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
              contentDescription = if (playerState.isPlaying) "Pause" else "Play",
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }

      Spacer(Modifier.height(8.dp))
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(3.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant),
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth(progress)
            .height(3.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.primary),
        )
      }
    }
  }
}

@Composable
fun MusicPipeBottomBar(
  activeTab: BottomTab,
  onSelectTab: (BottomTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.surfaceContainerLow)
      .navigationBarsPadding(),
  ) {
    HorizontalDivider(
      thickness = 1.dp,
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
      BottomTab.entries.forEach { tab ->
        val selected = tab == activeTab
        val icon = when (tab) {
          BottomTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
          BottomTab.SEARCH -> if (selected) Icons.Rounded.Search else Icons.Outlined.Search
          BottomTab.PLAYLIST -> if (selected) Icons.Rounded.QueueMusic else Icons.Outlined.QueueMusic
          BottomTab.LIBRARY -> if (selected) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic
        }
        Column(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onSelectTab(tab) }
            .padding(vertical = 4.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Box(
            modifier = Modifier
              .width(64.dp)
              .height(32.dp)
              .clip(CircleShape)
              .background(
                if (selected) {
                  MaterialTheme.colorScheme.secondaryContainer
                } else {
                  androidx.compose.ui.graphics.Color.Transparent
                },
              ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = icon,
              contentDescription = tab.label,
              tint = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
              modifier = Modifier.size(22.dp),
            )
          }
          Text(
            text = tab.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
              MaterialTheme.colorScheme.onSurface
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
          )
        }
      }
    }
  }
}
