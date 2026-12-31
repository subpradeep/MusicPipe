package com.example.musicpipe.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.musicpipe.model.Track
import com.example.musicpipe.ui.MusicPipeUiState
import com.example.musicpipe.ui.components.ArtworkImage
import com.example.musicpipe.ui.components.TrackRow
import com.example.musicpipe.ui.theme.MonoSmallStyle

@Composable
fun HomeScreen(
  uiState: MusicPipeUiState,
  currentTrackId: String?,
  onPlayTrackInQueue: (List<Track>, Int, String) -> Unit,
  onAddToPlaylist: (Track) -> Unit,
  onRetryFeed: () -> Unit,
  onSeeAllSearch: () -> Unit,
  bottomPadding: androidx.compose.ui.unit.Dp,
  modifier: Modifier = Modifier,
) {
  val carouselTracks = uiState.recentlyPlayed.ifEmpty { uiState.featuredTracks }
  val carouselTitle = if (uiState.recentlyPlayed.isNotEmpty()) "Recently played" else "Featured sessions"

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface),
    contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding + 16.dp),
    verticalArrangement = Arrangement.spacedBy(24.dp),
  ) {
    // Loading state
    if (uiState.isLoadingFeed && uiState.featuredTracks.isEmpty() && uiState.studioMasters.isEmpty()) {
      item {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 64.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
          Text(
            text = "Loading music streams…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      return@LazyColumn
    }

    // Error state when nothing loaded
    if (uiState.feedError != null && uiState.featuredTracks.isEmpty() && uiState.studioMasters.isEmpty()) {
      item {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(16.dp),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.WifiOff,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "Could not load feed",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = uiState.feedError,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Button(
              onClick = onRetryFeed,
              colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
              shape = RoundedCornerShape(999.dp),
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = null)
              Spacer(Modifier.width(6.dp))
              Text("Retry")
            }
          }
        }
      }
      return@LazyColumn
    }

    // Carousel shelf matching Stitch "Recently played"
    if (carouselTracks.isNotEmpty()) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = carouselTitle,
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            TextButton(onClick = onSeeAllSearch) {
              Text(
                text = "See all",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }

          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            itemsIndexed(carouselTracks, key = { _, t -> "car_${t.id}" }) { idx, track ->
              FeaturedAlbumCard(
                track = track,
                onClick = { onPlayTrackInQueue(carouselTracks, idx, carouselTitle) },
              )
            }
          }
        }
      }
    }

    // Vertical list matching Stitch "New studio masters"
    if (uiState.studioMasters.isNotEmpty()) {
      item {
        Column(
          modifier = Modifier.padding(horizontal = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Trending music",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            TextButton(onClick = onRetryFeed) {
              Text(
                text = if (uiState.isLoadingFeed) "Refreshing…" else "Refresh",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }

          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(16.dp),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              uiState.studioMasters.forEachIndexed { idx, track ->
                TrackRow(
                  track = track,
                  isCurrentTrack = track.id == currentTrackId,
                  onPlayClick = { onPlayTrackInQueue(uiState.studioMasters, idx, "Trending music") },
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
private fun FeaturedAlbumCard(
  track: Track,
  onClick: () -> Unit,
) {
  Surface(
    modifier = Modifier
      .width(156.dp)
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(16.dp),
  ) {
    Column(
      modifier = Modifier.padding(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ArtworkImage(
        url = track.thumbnailUrl,
        contentDescription = track.title,
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(1f),
        shape = RoundedCornerShape(12.dp),
      )

      Column(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = track.title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = track.artist,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Box(modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) {
        Text(
          text = if (track.durationSeconds > 0L) "${track.formattedDuration} · OPUS" else track.qualityBadge,
          style = MonoSmallStyle,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
        )
      }
    }
  }
}
