package com.example.musicpipe.data

import android.util.Log
import com.example.musicpipe.model.AudioQualityPreference
import com.example.musicpipe.model.ResolvedStream
import com.example.musicpipe.model.SearchFilter
import com.example.musicpipe.model.Track
import com.example.musicpipe.model.UserPlaylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale

data class DiscoveryFeedData(
  val featured: List<Track>,
  val studioMasters: List<Track>,
)

data class SearchResults(
  val tracks: List<Track> = emptyList(),
  val playlists: List<UserPlaylist> = emptyList(),
  val artistNames: List<String> = emptyList(),
)

/**
 * Pure NewPipeExtractor data repository. No YouTube Data API key, no Google Play Services.
 */
class NewPipeRepository {

  private val youtube = ServiceList.YouTube

  suspend fun fetchDiscoveryFeed(): Result<DiscoveryFeedData> = withContext(Dispatchers.IO) {
    runCatching {
      val featuredItems = runCatching {
        searchSongsInternal("acoustic studio session music", maxItems = 10)
      }.getOrDefault(emptyList())

      val trendingMusic = runCatching {
        fetchMusicKioskInternal(maxItems = 14)
      }.getOrDefault(emptyList()).ifEmpty {
        searchSongsInternal("official audio music 2026", maxItems = 14)
      }

      val featured = featuredItems.ifEmpty { trendingMusic.take(6) }
      val masters = trendingMusic.ifEmpty { featuredItems }

      if (featured.isEmpty() && masters.isEmpty()) {
        error("No music streams returned. Check your internet connection and try again.")
      }

      DiscoveryFeedData(
        featured = featured.distinctBy { it.id }.take(10),
        studioMasters = masters.distinctBy { it.id }.take(16),
      )
    }.onFailure {
      Log.e(TAG, "Failed to fetch discovery feed", it)
    }
  }

  suspend fun search(query: String, filter: SearchFilter): Result<SearchResults> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@runCatching SearchResults()

        val filters = when (filter) {
          SearchFilter.ALL -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS)
          SearchFilter.SONGS -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS)
          SearchFilter.PLAYLISTS -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS)
          SearchFilter.ARTISTS -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS)
        }

        val extractor = runCatching {
          youtube.getSearchExtractor(trimmed, filters, "")
        }.getOrElse {
          youtube.getSearchExtractor(trimmed, emptyList(), "")
        }
        extractor.fetchPage()

        val items = extractor.initialPage.items.orEmpty()
        val tracks = mutableListOf<Track>()
        val playlists = mutableListOf<UserPlaylist>()
        val artists = mutableListOf<String>()

        for (item in items) {
          when (item) {
            is StreamInfoItem -> tracks.add(item.toTrack())
            is PlaylistInfoItem -> {
              val url = item.url ?: continue
              playlists.add(
                UserPlaylist(
                  id = url,
                  name = item.name.orEmpty().ifBlank { "Untitled playlist" },
                  description = "${item.uploaderName.orEmpty()} · ${item.streamCount.coerceAtLeast(0)} tracks",
                  sourceUrl = url,
                ),
              )
            }
            is ChannelInfoItem -> {
              val name = item.name.orEmpty()
              if (name.isNotBlank()) artists.add(name)
            }
          }
        }

        // If YouTube Music filter returns empty (e.g. niche query), fallback to regular video search
        if (tracks.isEmpty() && playlists.isEmpty() && artists.isEmpty() &&
          (filter == SearchFilter.ALL || filter == SearchFilter.SONGS)
        ) {
          val fallback = youtube.getSearchExtractor(trimmed, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), "")
          fallback.fetchPage()
          for (item in fallback.initialPage.items.orEmpty()) {
            if (item is StreamInfoItem) tracks.add(item.toTrack())
          }
        }

        SearchResults(
          tracks = tracks.distinctBy { it.id },
          playlists = playlists.distinctBy { it.id },
          artistNames = artists.distinct(),
        )
      }.onFailure {
        Log.e(TAG, "Search failed for '$query'", it)
      }
    }

  suspend fun resolveAudioStream(
    trackUrl: String,
    qualityPref: AudioQualityPreference,
  ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
    runCatching {
      val info = StreamInfo.getInfo(youtube, trackUrl)
      val audioStreams = info.audioStreams.orEmpty()
        .filter { !it.content.isNullOrBlank() }

      if (audioStreams.isEmpty()) {
        error("No playable audio streams found for this track.")
      }

      val selected = selectBestAudioStream(audioStreams, qualityPref)
      val kbps = resolveKbps(selected)
      val codec = (selected.codec ?: selected.format?.name ?: "AUDIO")
        .substringBefore(".")
        .uppercase(Locale.ROOT)
        .let {
          when {
            it.contains("OPUS") -> "OPUS"
            it.contains("MP4A") || it.contains("M4A") || it.contains("AAC") -> "AAC"
            it.contains("VORBIS") -> "VORBIS"
            it.contains("WEB") -> "WEBM"
            else -> it.take(6)
          }
        }
      val container = (selected.format?.suffix ?: "m4a").uppercase(Locale.ROOT)
      val badge = if (kbps > 0) "$kbps KBPS · $codec · $container" else "$codec · $container"

      ResolvedStream(
        streamUrl = selected.content,
        mimeType = selected.format?.mimeType ?: "audio/mp4",
        qualityBadge = badge,
        averageBitrateKbps = kbps,
        codec = codec,
        fileExtension = selected.format?.suffix ?: "m4a",
      )
    }.onFailure {
      Log.e(TAG, "Stream resolution failed for '$trackUrl'", it)
    }
  }

  suspend fun fetchPlaylist(playlistUrl: String): Result<UserPlaylist> = withContext(Dispatchers.IO) {
    runCatching {
      val info = PlaylistInfo.getInfo(youtube, playlistUrl)
      val tracks = info.relatedItems.orEmpty()
        .filterIsInstance<StreamInfoItem>()
        .map { it.toTrack() }

      UserPlaylist(
        id = playlistUrl,
        name = info.name.orEmpty().ifBlank { "Imported playlist" },
        description = info.uploaderName.orEmpty(),
        tracks = tracks,
        sourceUrl = playlistUrl,
      )
    }.onFailure {
      Log.e(TAG, "Playlist import failed for '$playlistUrl'", it)
    }
  }

  suspend fun fetchRelatedTracks(trackUrl: String): Result<List<Track>> = withContext(Dispatchers.IO) {
    runCatching {
      val info = StreamInfo.getInfo(youtube, trackUrl)
      info.relatedItems.orEmpty()
        .filterIsInstance<StreamInfoItem>()
        .filter { it.duration in 30..900 } // prefer music-length tracks (30s–15m)
        .map { it.toTrack() }
        .take(10)
    }.onFailure {
      Log.e(TAG, "Related tracks fetch failed for '$trackUrl'", it)
    }
  }

  private fun fetchMusicKioskInternal(maxItems: Int): List<Track> {
    val kioskList = youtube.kioskList
    val musicKioskId = kioskList.availableKiosks.firstOrNull {
      it.contains("music", ignoreCase = true)
    } ?: kioskList.defaultKioskId

    val extractor = kioskList.getExtractorById(musicKioskId, null)
    extractor.fetchPage()
    return extractor.initialPage.items.orEmpty()
      .filterIsInstance<StreamInfoItem>()
      .filter { it.duration in 30..900 }
      .take(maxItems)
      .map { it.toTrack() }
  }

  private fun searchSongsInternal(query: String, maxItems: Int): List<Track> {
    val extractor = youtube.getSearchExtractor(
      query,
      listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
      "",
    )
    extractor.fetchPage()
    return extractor.initialPage.items.orEmpty()
      .filterIsInstance<StreamInfoItem>()
      .take(maxItems)
      .map { it.toTrack() }
  }

  private fun selectBestAudioStream(
    streams: List<AudioStream>,
    pref: AudioQualityPreference,
  ): AudioStream {
    // Sort by proximity to user's preferred bitrate target; prefer Opus/M4A for efficiency
    val sorted = streams.sortedWith(
      compareByDescending<AudioStream> { s ->
        val kbps = resolveKbps(s)
        val fitsBudget = kbps <= pref.maxBitrateKbps
        if (fitsBudget) 1 else 0
      }.thenByDescending { s ->
        val kbps = resolveKbps(s)
        when (pref) {
          AudioQualityPreference.BEST -> kbps
          AudioQualityPreference.BALANCED -> -kotlin.math.abs(kbps - 128)
          AudioQualityPreference.DATA_SAVER -> -kbps
        }
      }.thenByDescending { s ->
        val mime = s.format?.mimeType.orEmpty()
        when {
          mime.contains("webm", ignoreCase = true) || mime.contains("opus", ignoreCase = true) -> 2
          mime.contains("mp4", ignoreCase = true) || mime.contains("m4a", ignoreCase = true) -> 1
          else -> 0
        }
      },
    )
    return sorted.first()
  }

  private fun resolveKbps(stream: AudioStream): Int {
    if (stream.averageBitrate > 0) return stream.averageBitrate
    if (stream.bitrate > 0) return stream.bitrate / 1000
    return 0
  }

  private fun StreamInfoItem.toTrack(): Track {
    val bestThumb = bestThumbnailUrl(thumbnails.orEmpty())
    val artistName = uploaderName.orEmpty().ifBlank { "Unknown artist" }
    val watchUrl = url.orEmpty()
    val durationSec = duration.coerceAtLeast(0L)
    return Track(
      id = watchUrl.ifBlank { "${artistName}_${name.orEmpty()}" },
      title = name.orEmpty().ifBlank { "Untitled track" },
      artist = artistName,
      thumbnailUrl = bestThumb,
      durationSeconds = durationSec,
      qualityBadge = "OPUS · STREAM",
      streamUrl = watchUrl,
      sourceType = "YouTube",
    )
  }

  private fun bestThumbnailUrl(images: List<Image>): String =
    images.maxByOrNull { it.width }?.url ?: images.firstOrNull()?.url.orEmpty()

  companion object {
    private const val TAG = "NewPipeRepository"
  }
}
