package com.ytmusic.app.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Song(
    val videoId: String,
    val title: String,
    val artists: List<Artist>,
    val album: Album? = null,
    val thumbnails: List<Thumbnail>,
    val durationSeconds: Int = 0,
    val isExplicit: Boolean = false,
    val streamUrl: String? = null,
    val isDownloaded: Boolean = false,
    val localPath: String? = null,
    val likeStatus: LikeStatus = LikeStatus.INDIFFERENT
) {
    val durationFormatted: String
        get() {
            val m = durationSeconds / 60
            val s = durationSeconds % 60
            return "%d:%02d".format(m, s)
        }
    val artistsText: String get() = artists.joinToString(" • ") { it.name }
    val thumbnailUrl: String get() = thumbnails.maxByOrNull { it.width * it.height }?.url ?: ""
}

@Serializable
data class Artist(
    val id: String? = null,
    val name: String,
    val thumbnails: List<Thumbnail> = emptyList()
) {
    val thumbnailUrl: String get() = thumbnails.maxByOrNull { it.width * it.height }?.url ?: ""
}

@Serializable
data class ArtistDetails(
    val id: String,
    val name: String,
    val thumbnailUrl: String,
    val bannerUrl: String? = null,
    val description: String? = null,
    val topSongs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val singles: List<Album> = emptyList(),
    val similarArtists: List<Artist> = emptyList()
)


@Serializable
data class Album(
    val id: String? = null,
    val name: String,
    val year: String? = null,
    val thumbnails: List<Thumbnail> = emptyList(),
    val songs: List<Song> = emptyList(),
    val artist: Artist? = null
) {
    val thumbnailUrl: String get() = thumbnails.maxByOrNull { it.width * it.height }?.url ?: ""
}

@Serializable
data class Playlist(
    val id: String,
    val title: String,
    val description: String? = null,
    val author: String? = null,
    val thumbnails: List<Thumbnail> = emptyList(),
    val songs: List<Song> = emptyList(),
    val songCount: Int = 0
) {
    val thumbnailUrl: String get() = thumbnails.maxByOrNull { it.width * it.height }?.url ?: ""
}

@Serializable
data class Thumbnail(
    val url: String,
    val width: Int = 0,
    val height: Int = 0
)

@Serializable
enum class LikeStatus { LIKE, DISLIKE, INDIFFERENT }

@Serializable
data class MusicVideo(
    val videoId: String,
    val title: String,
    val artist: String,
    val views: String,
    val thumbnail: String
)

data class HomeSection(
    val title: String,
    val contents: List<Any>
)

data class AccountLibrary(
    val likedSongs: List<Song> = emptyList(),
    val historySongs: List<Song> = emptyList(),
    val playlists: List<Playlist> = emptyList()
)

data class SearchResults(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val videos: List<Song> = emptyList()
)

@Serializable
data class PlaybackSnapshot(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val wasPlaying: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: PlaybackRepeatMode = PlaybackRepeatMode.OFF,
    val updatedAt: Long = 0L
)

@Serializable
enum class PlaybackRepeatMode { OFF, ALL, ONE }

enum class StreamResolvePolicy { Normal, ForceRefresh, Download }

data class StreamInfo(
    val videoId: String,
    val streamUrl: String,
    val mimeType: String,
    val bitrate: Int,
    val quality: String
)

data class LyricsInfo(
    val lines: List<LyricLine>,
    val source: String = "YouTube",
    val syncMode: LyricsSyncMode = LyricsSyncMode.Estimated
)

data class LyricLine(
    val text: String,
    val startTimeMs: Long,
    val endTimeMs: Long
)

enum class LyricsSyncMode { Synced, Estimated, PlainUnavailable }

sealed interface DownloadStatus {
    data object Idle : DownloadStatus
    data object Queued : DownloadStatus
    data class Running(val progress: Int?) : DownloadStatus
    data class Completed(val path: String) : DownloadStatus
    data class Failed(val message: String) : DownloadStatus
}

data class UserAccount(
    val name: String,
    val email: String,
    val avatarUrl: String,
    val channelHandle: String
)

sealed class Result<out T> {
    data class Success<T>(val data: T) : Result<T>()
    data class Error(val message: String, val cause: Throwable? = null) : Result<Nothing>()
    object Loading : Result<Nothing>()
}
