package com.ytmusic.app.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    @Query("SELECT * FROM songs WHERE isFavorite = 1 ORDER BY title ASC")
    fun getFavorites(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isFavorite = 1 ORDER BY title ASC LIMIT :limit")
    suspend fun getFavoriteSnapshot(limit: Int): List<SongEntity>

    @Query("SELECT * FROM songs WHERE playCount > 0 ORDER BY lastPlayedAt DESC")
    fun getHistory(): Flow<List<SongEntity>>
    
    @Query("SELECT * FROM songs WHERE playCount > 0 ORDER BY lastPlayedAt DESC LIMIT :limit")
    suspend fun getRecentHistory(limit: Int): List<SongEntity>

    @Query("SELECT * FROM songs WHERE videoId = :videoId")
    suspend fun getSong(videoId: String): SongEntity?

    @Query("SELECT * FROM songs WHERE videoId = :videoId")
    fun getSongFlow(videoId: String): Flow<SongEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(song: SongEntity): Long

    @Update
    suspend fun update(song: SongEntity)
    
    @Transaction
    suspend fun upsert(song: SongEntity) {
        val id = insert(song)
        if (id == -1L) {
            val existing = getSong(song.videoId)
            if (existing != null) {
                // Preservar datos locales que no vienen en el nuevo objeto Song
                val updated = song.copy(
                    isFavorite = existing.isFavorite,
                    playCount = existing.playCount,
                    lastPlayedAt = existing.lastPlayedAt,
                    isDownloaded = existing.isDownloaded,
                    localFilePath = existing.localFilePath
                )
                update(updated)
            } else {
                update(song)
            }
        }
    }
    
    @Query("UPDATE songs SET isFavorite = :isFavorite WHERE videoId = :videoId")
    suspend fun updateFavorite(videoId: String, isFavorite: Boolean)
    
    @Query("UPDATE songs SET playCount = playCount + 1, lastPlayedAt = :timestamp WHERE videoId = :videoId")
    suspend fun updatePlayHistory(videoId: String, timestamp: Long)

    @Query(
        """
        UPDATE songs
        SET playCount = CASE WHEN playCount = 0 THEN 1 ELSE playCount END,
            lastPlayedAt = CASE WHEN lastPlayedAt < :timestamp THEN :timestamp ELSE lastPlayedAt END
        WHERE videoId = :videoId
        """
    )
    suspend fun importPlayHistory(videoId: String, timestamp: Long)
    
    @Query("UPDATE songs SET isDownloaded = :isDownloaded, localFilePath = :path WHERE videoId = :videoId")
    suspend fun updateDownloadStatus(videoId: String, isDownloaded: Boolean, path: String?)
    
    @Query("SELECT * FROM songs WHERE isDownloaded = 1")
    fun getDownloads(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isDownloaded = 1 ORDER BY title ASC LIMIT :limit")
    suspend fun getDownloadSnapshot(limit: Int): List<SongEntity>
}
