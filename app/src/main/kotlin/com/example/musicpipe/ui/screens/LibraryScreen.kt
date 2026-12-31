package com.example.musicpipe.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.musicpipe.model.DownloadedTrack
import com.example.musicpipe.model.Track
import com.example.musicpipe.model.formatBytes
import com.example.musicpipe.ui.MusicPipeUiState
import com.example.musicpipe.ui.components.TonalCircleIconButton
import com.example.musicpipe.ui.components.TrackRow
import com.example.musicpipe.ui.theme.MonoSmallStyle

@Composable
fun LibraryScreen(
  uiState: MusicPipeUiState,
  currentTrackId: String?,
  onOpenLikedTracks: () -> Unit,
  onOpenOfflineDownloads: () -> Unit,
  onPlayTrackInQueue: (List<Track>, Int, String) -> Unit,
  onAddToPlaylist: (Track) -> Unit,
  bottomPadding: Dp,
  modifier: Modifier = Modifier,
) {
  val totalDownloadBytes = uiState.downloads.sumOf { it.fileSizeBytes }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface),
    contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding + 16.dp, start = 16.dp, end = 16.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    // Page Header
    item {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Library",
          style = MaterialTheme.typography.displaySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "Saved tracks & offline downloads",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Quick Access: Liked tracks & Offline downloads (matches Stitch Library.html)
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
      ) {
        Column(
          modifier = Modifier.padding(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          QuickAccessRow(
            icon = Icons.Rounded.Favorite,
            iconBg = MaterialTheme.colorScheme.secondaryContainer,
            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
            title = "Liked tracks",
            subtitle = "${uiState.likedTracks.size} saved ${if (uiState.likedTracks.size == 1) "track" else "tracks"}",
            onClick = onOpenLikedTracks,
          )
          QuickAccessRow(
            icon = Icons.Rounded.DownloadDone,
            iconBg = MaterialTheme.colorScheme.surfaceContainerHigh,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "Offline downloads",
            subtitle = "${uiState.downloads.size} files · ${formatBytes(totalDownloadBytes)}",
            onClick = onOpenOfflineDownloads,
          )
        }
      }
    }

    // Recently played / Saved history
    item {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Recently played",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${uiState.recentlyPlayed.size} TRACKS",
            style = MonoSmallStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        if (uiState.recentlyPlayed.isEmpty()) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(16.dp),
          ) {
            Text(
              text = "No listening history yet — play any track from Home or Search to build your library.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(20.dp),
            )
          }
        } else {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(16.dp),
          ) {
            Column(
              modifier = Modifier.padding(8.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              uiState.recentlyPlayed.forEachIndexed { idx, track ->
                TrackRow(
                  track = track,
                  isCurrentTrack = track.id == currentTrackId,
                  onPlayClick = { onPlayTrackInQueue(uiState.recentlyPlayed, idx, "Recently played") },
                  onAddToPlaylist = { onAddToPlaylist(track) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun QuickAccessRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  iconBg: androidx.compose.ui.graphics.Color,
  iconTint: androidx.compose.ui.graphics.Color,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier
        .size(40.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(iconBg),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(20.dp),
      )
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Icon(
      imageVector = Icons.Rounded.ChevronRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
fun LikedTracksScreen(
  tracks: List<Track>,
  currentTrackId: String?,
  onBack: () -> Unit,
  onPlayTrack: (Int) -> Unit,
  onUnlike: (Track) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface)
      .statusBarsPadding(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      TonalCircleIconButton(
        icon = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = "Back",
        onClick = onBack,
      )
      Text(
        text = "Liked tracks",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (tracks.isEmpty()) {
        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(16.dp),
          ) {
            Text(
              text = "No liked tracks yet — tap the heart icon on the player to save favorites here.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(20.dp),
            )
          }
        }
      } else {
        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(16.dp),
          ) {
            Column(
              modifier = Modifier.padding(8.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              tracks.forEachIndexed { idx, track ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(modifier = Modifier.weight(1f)) {
                    TrackRow(
                      track = track,
                      isCurrentTrack = track.id == currentTrackId,
                      onPlayClick = { onPlayTrack(idx) },
                    )
                  }
                  IconButton(
                    onClick = { onUnlike(track) },
                    modifier = Modifier.size(34.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = "Remove from liked",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun OfflineDownloadsScreen(
  downloads: List<DownloadedTrack>,
  currentTrackId: String?,
  onBack: () -> Unit,
  onPlayDownload: (Int) -> Unit,
  onDeleteDownload: (DownloadedTrack) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface)
      .statusBarsPadding(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      TonalCircleIconButton(
        icon = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = "Back",
        onClick = onBack,
      )
      Text(
        text = "Offline downloads",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (downloads.isEmpty()) {
        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(16.dp),
          ) {
            Text(
              text = "No offline tracks yet — open the player and tap Download to listen without a connection.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(20.dp),
            )
          }
        }
      } else {
        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(16.dp),
          ) {
            Column(
              modifier = Modifier.padding(8.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              downloads.forEachIndexed { idx, dl ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(modifier = Modifier.weight(1f)) {
                    TrackRow(
                      track = dl.track.copy(
                        artist = "${dl.track.artist} · ${formatBytes(dl.fileSizeBytes)}",
                      ),
                      isCurrentTrack = dl.track.id == currentTrackId,
                      onPlayClick = { onPlayDownload(idx) },
                    )
                  }
                  IconButton(
                    onClick = { onDeleteDownload(dl) },
                    modifier = Modifier.size(34.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = "Delete offline file",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
