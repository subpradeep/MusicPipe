package com.example.musicpipe

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.musicpipe.model.BottomTab
import com.example.musicpipe.ui.ActiveOverlay
import com.example.musicpipe.ui.MusicPipeViewModel
import com.example.musicpipe.ui.components.MusicPipeBottomBar
import com.example.musicpipe.ui.components.MusicPipeMiniPlayer
import com.example.musicpipe.ui.components.MusicPipeTopBar
import com.example.musicpipe.ui.screens.AddToPlaylistDialog
import com.example.musicpipe.ui.screens.HomeScreen
import com.example.musicpipe.ui.screens.LibraryScreen
import com.example.musicpipe.ui.screens.LikedTracksScreen
import com.example.musicpipe.ui.screens.OfflineDownloadsScreen
import com.example.musicpipe.ui.screens.PlayerScreen
import com.example.musicpipe.ui.screens.PlaylistDetailScreen
import com.example.musicpipe.ui.screens.PlaylistScreen
import com.example.musicpipe.ui.screens.SearchScreen
import com.example.musicpipe.ui.screens.SettingsScreen
import com.example.musicpipe.ui.theme.MusicPipeTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MusicPipeRoot()
    }
  }
}

@Composable
fun MusicPipeRoot(
  vm: MusicPipeViewModel = viewModel(),
) {
  val uiState by vm.uiState.collectAsState()
  val playerState by vm.playerState.collectAsState()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current

  // Request POST_NOTIFICATIONS on Android 13+ for background media notification controls
  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { /* handled gracefully regardless of result */ }

  LaunchedEffect(Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      vm.clearStatusMessage()
    }
  }

  BackHandler(enabled = uiState.overlay != ActiveOverlay.NONE) {
    vm.closeOverlay()
  }

  MusicPipeTheme(darkTheme = uiState.settings.darkTheme) {
    Scaffold(
      snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { _ ->
      Box(modifier = Modifier.fillMaxSize()) {
        // Primary tabbed shell (Home, Search, Playlist, Library)
        Column(modifier = Modifier.fillMaxSize()) {
          MusicPipeTopBar(
            darkTheme = uiState.settings.darkTheme,
            onToggleTheme = vm::toggleDarkTheme,
            onOpenSettings = vm::openSettings,
          )

          val bottomDockPadding = if (playerState.currentTrack != null) 168.dp else 88.dp

          Box(modifier = Modifier.weight(1f)) {
            when (uiState.activeTab) {
              BottomTab.HOME -> HomeScreen(
                uiState = uiState,
                currentTrackId = playerState.currentTrack?.id,
                onPlayTrackInQueue = { list, idx, ctx ->
                  vm.playTrackInQueue(list, idx, ctx, isPlaylist = true)
                },
                onAddToPlaylist = vm::requestAddToPlaylist,
                onRetryFeed = vm::loadDiscoveryFeed,
                onSeeAllSearch = { vm.selectTab(BottomTab.SEARCH) },
                bottomPadding = bottomDockPadding,
              )

              BottomTab.SEARCH -> SearchScreen(
                uiState = uiState,
                currentTrackId = playerState.currentTrack?.id,
                onQueryChange = vm::updateSearchQuery,
                onSubmitSearch = vm::performSearch,
                onClearSearch = vm::clearSearch,
                onSelectFilter = vm::selectSearchFilter,
                onRemoveRecent = vm::removeRecentSearch,
                onClearRecents = vm::clearRecentSearches,
                onPlayTrackInQueue = { list, idx, ctx ->
                  vm.playTrackInQueue(list, idx, ctx, isPlaylist = true)
                },
                onOpenRemotePlaylist = vm::openRemotePlaylist,
                onAddToPlaylist = vm::requestAddToPlaylist,
                bottomPadding = bottomDockPadding,
              )

              BottomTab.PLAYLIST -> PlaylistScreen(
                uiState = uiState,
                onCreatePlaylist = vm::createPlaylist,
                onImportPlaylistUrl = vm::importPlaylistFromUrl,
                onOpenPlaylist = { vm.openPlaylistDetail(it.id) },
                onPlayPlaylist = { pl ->
                  if (pl.tracks.isNotEmpty()) {
                    vm.playTrackInQueue(pl.tracks, 0, pl.name, isPlaylist = true, openPlayerAfter = true)
                  }
                },
                bottomPadding = bottomDockPadding,
              )

              BottomTab.LIBRARY -> LibraryScreen(
                uiState = uiState,
                currentTrackId = playerState.currentTrack?.id,
                onOpenLikedTracks = vm::openLikedTracks,
                onOpenOfflineDownloads = vm::openOfflineDownloads,
                onPlayTrackInQueue = { list, idx, ctx ->
                  vm.playTrackInQueue(list, idx, ctx, isPlaylist = true)
                },
                onAddToPlaylist = vm::requestAddToPlaylist,
                bottomPadding = bottomDockPadding,
              )
            }
          }
        }

        // Floating Mini-Player + Bottom Navigation Bar
        Column(modifier = Modifier.align(Alignment.BottomCenter)) {
          MusicPipeMiniPlayer(
            playerState = playerState,
            onClick = vm::openPlayer,
            onTogglePlayPause = vm.playerController::togglePlayPause,
          )
          MusicPipeBottomBar(
            activeTab = uiState.activeTab,
            onSelectTab = vm::selectTab,
          )
        }

        // Overlays (Full Player, Settings, Playlist Detail, Liked Tracks, Downloads)
        AnimatedContent(
          targetState = uiState.overlay,
          transitionSpec = {
            if (targetState == ActiveOverlay.PLAYER) {
              (slideInVertically { it / 2 } + fadeIn()) togetherWith fadeOut()
            } else if (initialState == ActiveOverlay.PLAYER) {
              fadeIn() togetherWith (slideOutVertically { it / 2 } + fadeOut())
            } else {
              fadeIn() togetherWith fadeOut()
            }
          },
          label = "overlay_transition",
        ) { overlay ->
          when (overlay) {
            ActiveOverlay.NONE -> Unit

            ActiveOverlay.PLAYER -> {
              val currentTrack = playerState.currentTrack
              PlayerScreen(
                playerState = playerState,
                darkTheme = uiState.settings.darkTheme,
                thumbnailResolution = uiState.settings.playerThumbnailResolution,
                isLiked = currentTrack != null && uiState.likedTracks.any { it.id == currentTrack.id },
                isDownloaded = currentTrack != null && uiState.downloads.any { it.track.id == currentTrack.id },
                isDownloading = currentTrack != null && uiState.downloadingIds.contains(currentTrack.id),
                onMinimize = vm::closeOverlay,
                onToggleTheme = vm::toggleDarkTheme,
                onTogglePlayPause = vm.playerController::togglePlayPause,
                onSkipNext = vm.playerController::skipNext,
                onSkipPrevious = vm.playerController::skipPrevious,
                onSeekTo = vm.playerController::seekTo,
                onToggleShuffle = vm.playerController::toggleShuffle,
                onCycleRepeat = vm.playerController::cycleRepeat,
                onToggleLike = vm::toggleLike,
                onDownload = vm::downloadTrack,
                onAddToPlaylist = vm::requestAddToPlaylist,
                onSelectQueueIndex = { idx ->
                  vm.playTrackInQueue(
                    playerState.queue,
                    idx,
                    playerState.contextTitle,
                    playerState.isPlaylistContext,
                  )
                },
              )
            }

            ActiveOverlay.SETTINGS -> SettingsScreen(
              settings = uiState.settings,
              cacheSizeBytes = uiState.cacheSizeBytes,
              onBack = vm::closeOverlay,
              onToggleDarkTheme = vm::toggleDarkTheme,
              onSetDarkTheme = vm::setDarkTheme,
              onSetWifiOnly = vm::setWifiOnlyDownloads,
              onSetAutoplay = vm::setAutoplaySimilar,
              onSetPreferredQuality = vm::setPreferredQuality,
              onSetThumbnailResolution = vm::setPlayerThumbnailResolution,
              onClearCache = vm::clearCache,
            )

            ActiveOverlay.LIKED_TRACKS -> LikedTracksScreen(
              tracks = uiState.likedTracks,
              currentTrackId = playerState.currentTrack?.id,
              onBack = vm::closeOverlay,
              onPlayTrack = { idx ->
                vm.playTrackInQueue(uiState.likedTracks, idx, "Liked tracks", isPlaylist = true, openPlayerAfter = true)
              },
              onUnlike = vm::toggleLike,
            )

            ActiveOverlay.OFFLINE_DOWNLOADS -> OfflineDownloadsScreen(
              downloads = uiState.downloads,
              currentTrackId = playerState.currentTrack?.id,
              onBack = vm::closeOverlay,
              onPlayDownload = { idx ->
                val tracks = uiState.downloads.map { it.track }
                vm.playTrackInQueue(tracks, idx, "Offline downloads", isPlaylist = true, openPlayerAfter = true)
              },
              onDeleteDownload = vm::deleteDownload,
            )

            ActiveOverlay.PLAYLIST_DETAIL -> {
              val playlist = uiState.playlists.firstOrNull { it.id == uiState.selectedPlaylistId }
              if (playlist != null) {
                PlaylistDetailScreen(
                  playlist = playlist,
                  currentTrackId = playerState.currentTrack?.id,
                  onBack = vm::closeOverlay,
                  onPlayTrack = { idx ->
                    vm.playTrackInQueue(playlist.tracks, idx, playlist.name, isPlaylist = true, openPlayerAfter = true)
                  },
                  onRemoveTrack = { trackId -> vm.removeTrackFromPlaylist(playlist.id, trackId) },
                  onDeletePlaylist = { vm.deletePlaylist(playlist.id) },
                )
              } else {
                vm.closeOverlay()
              }
            }
          }
        }

        // Add-to-playlist modal dialog
        uiState.trackToAddToPlaylist?.let { track ->
          AddToPlaylistDialog(
            track = track,
            playlists = uiState.playlists,
            onSelectPlaylist = { plId -> vm.addTrackToPlaylist(plId, track) },
            onCreateAndAdd = { name ->
              vm.createPlaylist(name)
              val created = vm.uiState.value.playlists.firstOrNull { it.name == name.trim() }
              if (created != null) vm.addTrackToPlaylist(created.id, track)
            },
            onDismiss = vm::dismissAddToPlaylist,
          )
        }
      }
    }
  }
}
