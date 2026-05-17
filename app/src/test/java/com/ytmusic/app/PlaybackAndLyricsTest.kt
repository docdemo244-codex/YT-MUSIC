package com.ytmusic.app

import com.ytmusic.app.data.api.LyricsUtils
import com.ytmusic.app.data.model.Artist
import com.ytmusic.app.data.model.LyricsSyncMode
import com.ytmusic.app.data.model.PlaybackRepeatMode
import com.ytmusic.app.data.model.PlaybackSnapshot
import com.ytmusic.app.data.model.Song
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackAndLyricsTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun playbackSnapshotSerializesSongQueueAndPosition() {
        val song = Song(
            videoId = "abc123",
            title = "Track",
            artists = listOf(Artist(name = "Artist")),
            thumbnails = emptyList(),
            durationSeconds = 185
        )
        val snapshot = PlaybackSnapshot(
            currentSong = song,
            queue = listOf(song.copy(videoId = "next456")),
            positionMs = 42_000L,
            durationMs = 185_000L,
            wasPlaying = true,
            shuffle = true,
            repeatMode = PlaybackRepeatMode.ALL,
            updatedAt = 100L
        )

        val restored = json.decodeFromString<PlaybackSnapshot>(json.encodeToString(snapshot))

        assertEquals("abc123", restored.currentSong?.videoId)
        assertEquals("next456", restored.queue.first().videoId)
        assertEquals(42_000L, restored.positionMs)
        assertEquals(PlaybackRepeatMode.ALL, restored.repeatMode)
        assertTrue(restored.wasPlaying)
    }

    @Test
    fun syncedLyricsUseRealTimestamps() {
        val lyrics = LyricsUtils.fromSynced(
            """
            [00:01.50]First line
            [00:05.000]Second line
            """.trimIndent(),
            source = "test"
        )

        requireNotNull(lyrics)
        assertEquals(LyricsSyncMode.Synced, lyrics.syncMode)
        assertEquals(1_500L, lyrics.lines[0].startTimeMs)
        assertEquals(5_000L, lyrics.lines[0].endTimeMs)
        assertEquals(1, LyricsUtils.activeLineIndex(lyrics.lines, 5_100L))
    }

    @Test
    fun plainLyricsStayStaticWithoutInventedTiming() {
        val lyrics = LyricsUtils.fromPlain(
            """
            one
            two
            three
            """.trimIndent(),
            source = "plain",
            durationMs = 90_000L
        )

        requireNotNull(lyrics)
        assertEquals(LyricsSyncMode.PlainUnavailable, lyrics.syncMode)
        assertEquals(-1L, lyrics.lines[0].startTimeMs)
        assertEquals(-1L, lyrics.lines[0].endTimeMs)
        assertEquals(-1, LyricsUtils.activeLineIndex(lyrics.lines, 75_000L))
    }

    @Test
    fun lyricSearchVariantsRemoveVideoNoise() {
        val variants = LyricsUtils.searchVariants(
            "Song Title (Official Lyric Video) [Remastered]",
            "Artist VEVO feat. Someone"
        )

        assertTrue(variants.any { it.first == "Song Title" && it.second == "Artist" })
    }
}
