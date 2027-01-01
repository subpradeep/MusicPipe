package com.example.musicpipe.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Track(
  val id: String,
  val title: String,
  val artist: String,
  val thumbnailUrl: String = "",
  val durationSeconds: Long = 0L,
  val qualityBadge: String = "AUDIO STREAM",
  val streamUrl: String = "", // Original YouTube watch URL used for extraction
  val sourceType: String = "YouTube",
) {
  val formattedDuration: String
    get() = formatTime(durationSeconds * 1000L)
}

@Serializable
data class UserPlaylist(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val description: String = "",
  val tracks: List<Track> = emptyList(),
  val sourceUrl: String? = null,
) {
  val totalMinutes: Long
    get() = (tracks.sumOf { it.durationSeconds } / 60L).coerceAtLeast(if (tracks.isEmpty()) 0L else 1L)

  val coverUrl: String
    get() = tracks.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl ?: ""
}

@Serializable
data class DownloadedTrack(
  val track: Track,
  val filePath: String,
  val fileSizeBytes: Long,
  val qualityLabel: String,
  val downloadedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
enum class AudioQualityPreference(val label: String, val badge: String, val maxBitrateKbps: Int) {
  BEST("Best available", "HIGH · OPUS", 320),
  BALANCED("Balanced", "128 KBPS", 140),
  DATA_SAVER("Data saver", "64 KBPS", 80),
}

@Serializable
enum class ThumbnailResolution(
  val label: String,
  val targetSizePx: Int,
  val ytImgFile: String,
) {
  LOW("Low", 240, "mqdefault.jpg"),
  MEDIUM("Medium", 544, "hqdefault.jpg"),
  HIGH("High", 1200, "maxresdefault.jpg"),
}

enum class SearchFilter(val label: String) {
  ALL("All"),
  SONGS("Songs"),
  PLAYLISTS("Playlists"),
  ARTISTS("Artists"),
}

@Serializable
data class AppSettings(
  val darkTheme: Boolean = false,
  val wifiOnlyDownloads: Boolean = true,
  val autoplaySimilar: Boolean = true,
  val preferredQuality: AudioQualityPreference = AudioQualityPreference.BEST,
  val playerThumbnailResolution: ThumbnailResolution = ThumbnailResolution.HIGH,
  val downloadLocationLabel: String = "Internal / Music Pipe / Audio",
)

enum class RepeatMode {
  OFF, ALL, ONE
}

enum class BottomTab(val label: String) {
  HOME("Home"),
  SEARCH("Search"),
  PLAYLIST("Playlist"),
  LIBRARY("Library"),
}

data class ResolvedStream(
  val streamUrl: String,
  val mimeType: String,
  val qualityBadge: String,
  val averageBitrateKbps: Int,
  val codec: String,
  val fileExtension: String,
)

data class PlayerState(
  val currentTrack: Track? = null,
  val queue: List<Track> = emptyList(),
  val currentIndex: Int = -1,
  val contextTitle: String = "Now playing",
  val isPlaylistContext: Boolean = false,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val isResolving: Boolean = false,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val shuffleEnabled: Boolean = false,
  val repeatMode: RepeatMode = RepeatMode.OFF,
  val activeQualityBadge: String = "",
  val errorMessage: String? = null,
)

fun formatTime(ms: Long): String {
  if (ms <= 0L) return "00:00"
  val totalSeconds = ms / 1000L
  val hours = totalSeconds / 3600L
  val minutes = (totalSeconds % 3600L) / 60L
  val seconds = totalSeconds % 60L
  return if (hours > 0) {
    String.format("%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format("%02d:%02d", minutes, seconds)
  }
}

fun formatBytes(bytes: Long): String {
  if (bytes <= 0L) return "0.0 MB"
  val mb = bytes.toDouble() / (1024.0 * 1024.0)
  return if (mb >= 1024.0) {
    String.format("%.2f GB", mb / 1024.0)
  } else {
    String.format("%.1f MB", mb)
  }
}

private val GOOGLE_USER_CONTENT_WH_REGEX = Regex("=w\\d+-h\\d+")
private val GOOGLE_USER_CONTENT_S_REGEX = Regex("=s\\d+")
private val YTIMG_FILE_REGEX = Regex("(default|mqdefault|hqdefault|sddefault|maxresdefault|hq720)\\.(jpg|webp)", RegexOption.IGNORE_CASE)

/**
 * Rewrites known YouTube / YouTube Music thumbnail URLs to match the requested resolution.
 */
fun resolveThumbnailUrl(rawUrl: String, resolution: ThumbnailResolution): String {
  if (rawUrl.isBlank()) return rawUrl
  val size = resolution.targetSizePx
  return when {
    rawUrl.contains("googleusercontent.com", ignoreCase = true) ||
      rawUrl.contains("ggpht.com", ignoreCase = true) -> {
      when {
        GOOGLE_USER_CONTENT_WH_REGEX.containsMatchIn(rawUrl) ->
          rawUrl.replace(GOOGLE_USER_CONTENT_WH_REGEX, "=w$size-h$size")
        GOOGLE_USER_CONTENT_S_REGEX.containsMatchIn(rawUrl) ->
          rawUrl.replace(GOOGLE_USER_CONTENT_S_REGEX, "=s$size")
        else -> rawUrl
      }
    }
    rawUrl.contains("ytimg.com/vi", ignoreCase = true) -> {
      if (YTIMG_FILE_REGEX.containsMatchIn(rawUrl)) {
        rawUrl.replace(YTIMG_FILE_REGEX, resolution.ytImgFile)
      } else {
        rawUrl
      }
    }
    else -> rawUrl
  }
}
