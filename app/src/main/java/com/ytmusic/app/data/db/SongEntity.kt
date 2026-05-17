package com.ytmusic.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.data.model.Artist
import com.ytmusic.app.data.model.Thumbnail

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val artistName: String,
    val thumbnailUrl: String,
    val durationSeconds: Int,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0,
    val isDownloaded: Boolean = false,
    val localFilePath: String? = null
) {
    fun toSong() = Song(
        videoId = videoId,
        title = title,
        artists = listOf(Artist(name = artistName)),
        thumbnails = if (thumbnailUrl.isNotEmpty()) listOf(Thumbnail(thumbnailUrl, 500, 500)) else emptyList(),
        durationSeconds = durationSeconds,
        isDownloaded = isDownloaded,
        localPath = localFilePath,
        likeStatus = if (isFavorite) com.ytmusic.app.data.model.LikeStatus.LIKE else com.ytmusic.app.data.model.LikeStatus.INDIFFERENT
    )
    
    companion object {
        fun fromSong(song: Song) = SongEntity(
            videoId = song.videoId,
            title = song.title,
            artistName = song.artistsText,
            thumbnailUrl = song.thumbnailUrl,
            durationSeconds = song.durationSeconds,
            isFavorite = song.likeStatus == com.ytmusic.app.data.model.LikeStatus.LIKE,
            isDownloaded = song.isDownloaded,
            localFilePath = song.localPath
        )
    }
}
