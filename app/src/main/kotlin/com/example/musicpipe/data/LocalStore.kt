package com.example.musicpipe.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.musicpipe.model.AppSettings
import com.example.musicpipe.model.DownloadedTrack
import com.example.musicpipe.model.Track
import com.example.musicpipe.model.UserPlaylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File

@Serializable
data class PersistedAppState(
  val likedTracks: List<Track> = emptyList(),
  val playlists: List<UserPlaylist> = emptyList(),
  val recentSearches: List<String> = emptyList(),
  val recentlyPlayed: List<Track> = emptyList(),
  val downloads: List<DownloadedTrack> = emptyList(),
  val settings: AppSettings = AppSettings(),
)

/**
 * Local JSON-backed persistence + offline audio download storage (zero Play Services).
 */
class LocalStore(private val context: Context) {

  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = false
    encodeDefaults = true
  }

  private val stateFile: File
    get() = File(context.filesDir, "musicpipe_state.json")

  val downloadsDir: File
    get() = File(context.filesDir, "downloads").apply { mkdirs() }

  fun load(): PersistedAppState {
    return runCatching {
      if (!stateFile.exists()) return PersistedAppState()
      val text = stateFile.readText()
      json.decodeFromString<PersistedAppState>(text)
    }.getOrDefault(PersistedAppState())
  }

  fun save(state: PersistedAppState) {
    runCatching {
      stateFile.writeText(json.encodeToString(PersistedAppState.serializer(), state))
    }
  }

  fun isOnWifi(): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
      ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
      caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
  }

  suspend fun downloadAudioFile(
    track: Track,
    streamUrl: String,
    extension: String,
    qualityLabel: String,
  ): Result<DownloadedTrack> = withContext(Dispatchers.IO) {
    runCatching {
      val safeName = track.id.hashCode().toUInt().toString(16)
      val outFile = File(downloadsDir, "track_$safeName.$extension")

      val request = Request.Builder()
        .url(streamUrl)
        .header("User-Agent", DownloaderImpl.USER_AGENT)
        .build()

      DownloaderImpl.getInstance().client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          error("Download failed (HTTP ${response.code})")
        }
        val body = response.body ?: error("Empty download response")
        outFile.outputStream().use { out ->
          body.byteStream().copyTo(out)
        }
      }

      DownloadedTrack(
        track = track.copy(qualityBadge = qualityLabel),
        filePath = outFile.absolutePath,
        fileSizeBytes = outFile.length(),
        qualityLabel = qualityLabel,
      )
    }
  }

  fun deleteDownload(download: DownloadedTrack) {
    runCatching {
      val f = File(download.filePath)
      if (f.exists()) f.delete()
    }
  }

  fun computeCacheSizeBytes(): Long {
    val imageCache = File(context.cacheDir, "image_cache").let(::dirSize)
    val exoCache = File(context.cacheDir, "exoplayer").let(::dirSize)
    val downloads = dirSize(downloadsDir)
    return imageCache + exoCache + downloads
  }

  fun computeTempCacheSizeBytes(): Long {
    return dirSize(context.cacheDir)
  }

  fun clearTempCache() {
    runCatching {
      context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }
  }

  private fun dirSize(dir: File): Long {
    if (!dir.exists()) return 0L
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
  }
}
