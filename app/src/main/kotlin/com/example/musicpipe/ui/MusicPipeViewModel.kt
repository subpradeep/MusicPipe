package com.example.musicpipe.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.musicpipe.data.LocalStore
import com.example.musicpipe.data.NewPipeRepository
import com.example.musicpipe.data.PersistedAppState
import com.example.musicpipe.data.SearchResults
import com.example.musicpipe.model.AppSettings
import com.example.musicpipe.model.AudioQualityPreference
import com.example.musicpipe.model.BottomTab
import com.example.musicpipe.model.DownloadedTrack
import com.example.musicpipe.model.PlayerState
import com.example.musicpipe.model.SearchFilter
import com.example.musicpipe.model.ThumbnailResolution
import com.example.musicpipe.model.Track
import com.example.musicpipe.model.UserPlaylist
import com.example.musicpipe.playback.MusicPlayerController
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ActiveOverlay {
  NONE,
  PLAYER,
  SETTINGS,
  LIKED_TRACKS,
  OFFLINE_DOWNLOADS,
  PLAYLIST_DETAIL,
}

data class MusicPipeUiState(
  val activeTab: BottomTab = BottomTab.HOME,
  val overlay: ActiveOverlay = ActiveOverlay.NONE,
  val selectedPlaylistId: String? = null,
  val settings: AppSettings = AppSettings(),
  // Discovery Feed
  val featuredTracks: List<Track> = emptyList(),
  val studioMasters: List<Track> = emptyList(),
  val isLoadingFeed: Boolean = false,
  val feedError: String? = null,
  // Search
  val searchQuery: String = "",
  val searchFilter: SearchFilter = SearchFilter.ALL,
  val searchResults: SearchResults = SearchResults(),
  val isSearching: Boolean = false,
  val searchError: String? = null,
  val hasSearched: Boolean = false,
  val recentSearches: List<String> = emptyList(),
  // Library & Playlists
  val recentlyPlayed: List<Track> = emptyList(),
  val likedTracks: List<Track> = emptyList(),
  val playlists: List<UserPlaylist> = emptyList(),
  val downloads: List<DownloadedTrack> = emptyList(),
  val downloadingIds: Set<String> = emptySet(),
  val isImportingPlaylist: Boolean = false,
  val cacheSizeBytes: Long = 0L,
  val statusMessage: String? = null,
  // Add-to-playlist picker
  val trackToAddToPlaylist: Track? = null,
)

class MusicPipeViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = NewPipeRepository()
  private val store = LocalStore(application)

  private val _uiState = MutableStateFlow(MusicPipeUiState())
  val uiState: StateFlow<MusicPipeUiState> = _uiState.asStateFlow()

  private var searchJob: Job? = null

  val playerController = MusicPlayerController(
    context = application,
    repository = repository,
    getQualityPreference = { _uiState.value.settings.preferredQuality },
    isAutoplayEnabled = { _uiState.value.settings.autoplaySimilar },
    getDownloadedTrack = { id -> _uiState.value.downloads.firstOrNull { it.track.id == id } },
    onTrackStarted = { track -> recordRecentlyPlayed(track) },
  )

  val playerState: StateFlow<PlayerState> = playerController.state

  init {
    val persisted = store.load()
    _uiState.update {
      it.copy(
        settings = persisted.settings,
        likedTracks = persisted.likedTracks,
        playlists = persisted.playlists,
        recentSearches = persisted.recentSearches,
        recentlyPlayed = persisted.recentlyPlayed,
        downloads = persisted.downloads,
        cacheSizeBytes = store.computeTempCacheSizeBytes(),
      )
    }
    playerController.connect()
    loadDiscoveryFeed()
  }

  override fun onCleared() {
    playerController.release()
    super.onCleared()
  }

  // --- Navigation ---

  fun selectTab(tab: BottomTab) {
    _uiState.update { it.copy(activeTab = tab, overlay = ActiveOverlay.NONE) }
  }

  fun openPlayer() {
    if (playerState.value.currentTrack != null) {
      _uiState.update { it.copy(overlay = ActiveOverlay.PLAYER) }
    }
  }

  fun openSettings() {
    _uiState.update {
      it.copy(
        overlay = ActiveOverlay.SETTINGS,
        cacheSizeBytes = store.computeTempCacheSizeBytes(),
      )
    }
  }

  fun openLikedTracks() {
    _uiState.update { it.copy(overlay = ActiveOverlay.LIKED_TRACKS) }
  }

  fun openOfflineDownloads() {
    _uiState.update { it.copy(overlay = ActiveOverlay.OFFLINE_DOWNLOADS) }
  }

  fun openPlaylistDetail(playlistId: String) {
    _uiState.update {
      it.copy(selectedPlaylistId = playlistId, overlay = ActiveOverlay.PLAYLIST_DETAIL)
    }
  }

  fun openRemotePlaylist(playlist: UserPlaylist) {
    val url = playlist.sourceUrl ?: return
    val existing = _uiState.value.playlists.firstOrNull { it.sourceUrl == url }
    if (existing != null) {
      openPlaylistDetail(existing.id)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isImportingPlaylist = true, statusMessage = "Loading playlist…") }
      repository.fetchPlaylist(url).onSuccess { loaded ->
        _uiState.update {
          it.copy(
            playlists = listOf(loaded) + it.playlists,
            selectedPlaylistId = loaded.id,
            overlay = ActiveOverlay.PLAYLIST_DETAIL,
            isImportingPlaylist = false,
            statusMessage = "Loaded ${loaded.tracks.size} tracks",
          )
        }
        persist()
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            isImportingPlaylist = false,
            statusMessage = err.message ?: "Could not load playlist",
          )
        }
      }
    }
  }

  fun closeOverlay() {
    _uiState.update { it.copy(overlay = ActiveOverlay.NONE) }
  }

  // --- Discovery Feed ---

  fun loadDiscoveryFeed() {
    if (_uiState.value.isLoadingFeed) return
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingFeed = true, feedError = null) }
      repository.fetchDiscoveryFeed()
        .onSuccess { data ->
          _uiState.update {
            it.copy(
              featuredTracks = data.featured,
              studioMasters = data.studioMasters,
              isLoadingFeed = false,
              feedError = null,
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingFeed = false,
              feedError = err.message ?: "Could not load music feed. Check connection.",
            )
          }
        }
    }
  }

  // --- Search ---

  fun updateSearchQuery(query: String) {
    _uiState.update {
      it.copy(
        searchQuery = query,
        hasSearched = if (query.isBlank()) false else it.hasSearched,
        searchError = if (query.isBlank()) null else it.searchError,
      )
    }
  }

  fun selectSearchFilter(filter: SearchFilter) {
    _uiState.update { it.copy(searchFilter = filter) }
    if (_uiState.value.searchQuery.isNotBlank()) {
      performSearch(_uiState.value.searchQuery)
    }
  }

  fun performSearch(rawQuery: String = _uiState.value.searchQuery) {
    val query = rawQuery.trim()
    if (query.isEmpty()) return

    searchJob?.cancel()
    _uiState.update { s ->
      val recents = (listOf(query) + s.recentSearches.filterNot { it.equals(query, ignoreCase = true) }).take(10)
      s.copy(
        searchQuery = query,
        isSearching = true,
        searchError = null,
        hasSearched = true,
        recentSearches = recents,
      )
    }
    persist()

    searchJob = viewModelScope.launch {
      val filter = _uiState.value.searchFilter
      repository.search(query, filter)
        .onSuccess { results ->
          _uiState.update {
            it.copy(
              searchResults = results,
              isSearching = false,
              searchError = null,
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isSearching = false,
              searchError = err.message ?: "Search failed. Check your connection.",
            )
          }
        }
    }
  }

  fun clearSearch() {
    searchJob?.cancel()
    _uiState.update {
      it.copy(
        searchQuery = "",
        searchResults = SearchResults(),
        isSearching = false,
        searchError = null,
        hasSearched = false,
      )
    }
  }

  fun removeRecentSearch(query: String) {
    _uiState.update { s ->
      s.copy(recentSearches = s.recentSearches.filterNot { it == query })
    }
    persist()
  }

  fun clearRecentSearches() {
    _uiState.update { it.copy(recentSearches = emptyList()) }
    persist()
  }

  // --- Playback ---

  fun playTrack(track: Track, openPlayerAfter: Boolean = false) {
    playerController.playSingleTrack(track)
    if (openPlayerAfter) {
      _uiState.update { it.copy(overlay = ActiveOverlay.PLAYER) }
    }
  }

  fun playTrackInQueue(
    tracks: List<Track>,
    index: Int,
    contextTitle: String,
    isPlaylist: Boolean = tracks.size > 1,
    openPlayerAfter: Boolean = false,
  ) {
    playerController.playQueue(tracks, index, contextTitle, isPlaylist)
    if (openPlayerAfter) {
      _uiState.update { it.copy(overlay = ActiveOverlay.PLAYER) }
    }
  }

  private fun recordRecentlyPlayed(track: Track) {
    _uiState.update { s ->
      val updated = (listOf(track) + s.recentlyPlayed.filterNot { it.id == track.id }).take(20)
      s.copy(recentlyPlayed = updated)
    }
    persist()
  }

  // --- Likes & Playlists ---

  fun toggleLike(track: Track) {
    _uiState.update { s ->
      val exists = s.likedTracks.any { it.id == track.id }
      val updated = if (exists) {
        s.likedTracks.filterNot { it.id == track.id }
      } else {
        listOf(track) + s.likedTracks
      }
      s.copy(
        likedTracks = updated,
        statusMessage = if (exists) "Removed from liked tracks" else "Saved to liked tracks",
      )
    }
    persist()
  }

  fun isLiked(trackId: String): Boolean =
    _uiState.value.likedTracks.any { it.id == trackId }

  fun createPlaylist(name: String, description: String = "") {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return
    val newPlaylist = UserPlaylist(name = trimmed, description = description.trim())
    _uiState.update {
      it.copy(
        playlists = listOf(newPlaylist) + it.playlists,
        statusMessage = "Created \"$trimmed\"",
      )
    }
    persist()
  }

  fun importPlaylistFromUrl(url: String) {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      _uiState.update { it.copy(isImportingPlaylist = true) }
      repository.fetchPlaylist(trimmed)
        .onSuccess { imported ->
          _uiState.update { s ->
            val filtered = s.playlists.filterNot { it.id == imported.id }
            s.copy(
              playlists = listOf(imported) + filtered,
              isImportingPlaylist = false,
              statusMessage = "Imported \"${imported.name}\" (${imported.tracks.size} tracks)",
            )
          }
          persist()
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isImportingPlaylist = false,
              statusMessage = err.message ?: "Failed to import playlist URL",
            )
          }
        }
    }
  }

  fun deletePlaylist(playlistId: String) {
    _uiState.update { s ->
      s.copy(
        playlists = s.playlists.filterNot { it.id == playlistId },
        overlay = if (s.selectedPlaylistId == playlistId) ActiveOverlay.NONE else s.overlay,
        selectedPlaylistId = if (s.selectedPlaylistId == playlistId) null else s.selectedPlaylistId,
        statusMessage = "Playlist deleted",
      )
    }
    persist()
  }

  fun requestAddToPlaylist(track: Track) {
    _uiState.update { it.copy(trackToAddToPlaylist = track) }
  }

  fun dismissAddToPlaylist() {
    _uiState.update { it.copy(trackToAddToPlaylist = null) }
  }

  fun addTrackToPlaylist(playlistId: String, track: Track) {
    _uiState.update { s ->
      val updated = s.playlists.map { pl ->
        if (pl.id == playlistId && pl.tracks.none { it.id == track.id }) {
          pl.copy(tracks = pl.tracks + track)
        } else {
          pl
        }
      }
      val name = s.playlists.firstOrNull { it.id == playlistId }?.name ?: "playlist"
      s.copy(
        playlists = updated,
        trackToAddToPlaylist = null,
        statusMessage = "Added to $name",
      )
    }
    persist()
  }

  fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
    _uiState.update { s ->
      val updated = s.playlists.map { pl ->
        if (pl.id == playlistId) {
          pl.copy(tracks = pl.tracks.filterNot { it.id == trackId })
        } else {
          pl
        }
      }
      s.copy(playlists = updated)
    }
    persist()
  }

  // --- Downloads ---

  fun downloadTrack(track: Track) {
    val s = _uiState.value
    if (s.downloads.any { it.track.id == track.id }) {
      _uiState.update { it.copy(statusMessage = "Already downloaded for offline listening") }
      return
    }
    if (s.downloadingIds.contains(track.id)) return
    if (s.settings.wifiOnlyDownloads && !store.isOnWifi()) {
      _uiState.update {
        it.copy(statusMessage = "Wi-Fi only downloads enabled in Settings")
      }
      return
    }
    if (track.streamUrl.isBlank()) return

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          downloadingIds = it.downloadingIds + track.id,
          statusMessage = "Downloading \"${track.title}\"…",
        )
      }
      val resolved = repository.resolveAudioStream(track.streamUrl, s.settings.preferredQuality)
        .getOrElse { err ->
          _uiState.update {
            it.copy(
              downloadingIds = it.downloadingIds - track.id,
              statusMessage = err.message ?: "Could not extract audio for download",
            )
          }
          return@launch
        }

      store.downloadAudioFile(
        track = track,
        streamUrl = resolved.streamUrl,
        extension = resolved.fileExtension,
        qualityLabel = resolved.qualityBadge,
      ).onSuccess { downloaded ->
        _uiState.update {
          it.copy(
            downloads = listOf(downloaded) + it.downloads.filterNot { d -> d.track.id == track.id },
            downloadingIds = it.downloadingIds - track.id,
            statusMessage = "Saved \"${track.title}\" offline",
          )
        }
        persist()
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            downloadingIds = it.downloadingIds - track.id,
            statusMessage = err.message ?: "Download failed",
          )
        }
      }
    }
  }

  fun deleteDownload(download: DownloadedTrack) {
    store.deleteDownload(download)
    _uiState.update { s ->
      s.copy(
        downloads = s.downloads.filterNot { it.track.id == download.track.id },
        statusMessage = "Removed offline copy",
      )
    }
    persist()
  }

  // --- Settings ---

  fun toggleDarkTheme() {
    _uiState.update { it.copy(settings = it.settings.copy(darkTheme = !it.settings.darkTheme)) }
    persist()
  }

  fun setDarkTheme(enabled: Boolean) {
    _uiState.update { it.copy(settings = it.settings.copy(darkTheme = enabled)) }
    persist()
  }

  fun setWifiOnlyDownloads(enabled: Boolean) {
    _uiState.update { it.copy(settings = it.settings.copy(wifiOnlyDownloads = enabled)) }
    persist()
  }

  fun setAutoplaySimilar(enabled: Boolean) {
    _uiState.update { it.copy(settings = it.settings.copy(autoplaySimilar = enabled)) }
    persist()
  }

  fun setPreferredQuality(quality: AudioQualityPreference) {
    _uiState.update { it.copy(settings = it.settings.copy(preferredQuality = quality)) }
    persist()
  }

  fun setPlayerThumbnailResolution(resolution: ThumbnailResolution) {
    _uiState.update {
      it.copy(settings = it.settings.copy(playerThumbnailResolution = resolution))
    }
    persist()
  }

  fun clearCache() {
    store.clearTempCache()
    _uiState.update {
      it.copy(
        cacheSizeBytes = store.computeTempCacheSizeBytes(),
        statusMessage = "Cache cleared",
      )
    }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  private fun persist() {
    val s = _uiState.value
    store.save(
      PersistedAppState(
        likedTracks = s.likedTracks,
        playlists = s.playlists,
        recentSearches = s.recentSearches,
        recentlyPlayed = s.recentlyPlayed,
        downloads = s.downloads,
        settings = s.settings,
      ),
    )
  }
}
