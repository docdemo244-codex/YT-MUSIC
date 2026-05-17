package com.ytmusic.app.data.api

import com.ytmusic.app.data.model.LyricLine
import com.ytmusic.app.data.model.LyricsInfo
import com.ytmusic.app.data.model.LyricsSyncMode
import java.util.Locale

object LyricsUtils {
    private val syncedLineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{2,3}))?]\s*(.*)""")
    private val noiseRegex = Regex("(?i)\\b(official|video|audio|lyrics?|lyric video|visualizer|remaster(?:ed)?|remix|clean|explicit)\\b")
    private val bracketRegex = Regex("\\s*[\\[(].*?[\\])]\\s*")

    fun fromSynced(raw: String, source: String): LyricsInfo? {
        val parsed = raw.lines().mapNotNull { line ->
            val match = syncedLineRegex.matchEntire(line.trim()) ?: return@mapNotNull null
            val minutes = match.groupValues[1].toLongOrNull() ?: 0L
            val seconds = match.groupValues[2].toLongOrNull() ?: 0L
            val fraction = match.groupValues[3]
            val millis = when (fraction.length) {
                0 -> 0L
                2 -> fraction.toLongOrNull()?.times(10) ?: 0L
                else -> fraction.toLongOrNull() ?: 0L
            }
            val text = match.groupValues[4].trim()
            minutes * 60_000L + seconds * 1_000L + millis to text
        }

        if (parsed.isEmpty()) return null

        return LyricsInfo(
            lines = parsed.mapIndexed { index, (startMs, text) ->
                LyricLine(
                    text = text,
                    startTimeMs = startMs,
                    endTimeMs = parsed.getOrNull(index + 1)?.first ?: (startMs + 4_000L)
                )
            },
            source = source,
            syncMode = LyricsSyncMode.Synced
        )
    }

    fun fromPlain(raw: String, source: String, durationMs: Long = 0L): LyricsInfo? {
        val lines = raw.lines()
            .map { it.trimEnd() }
            .dropWhile { it.isBlank() }
            .dropLastWhile { it.isBlank() }

        if (lines.none { it.isNotBlank() }) return null

        return LyricsInfo(
            lines = lines.map { line ->
                LyricLine(line, startTimeMs = -1L, endTimeMs = -1L)
            },
            source = source,
            syncMode = LyricsSyncMode.PlainUnavailable
        )
    }

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        val timedLines = lines.withIndex().filter { it.value.startTimeMs >= 0L }
        if (timedLines.isEmpty()) return -1
        return timedLines.lastOrNull { positionMs >= it.value.startTimeMs }?.index ?: timedLines.first().index
    }

    fun searchVariants(title: String, artistName: String): List<Pair<String, String>> {
        val cleanTitle = cleanSongTitle(title)
        val cleanArtist = cleanArtistName(artistName)
        val titleWithoutFeat = cleanTitle
            .replace(Regex("(?i)\\s+(feat\\.|ft\\.|featuring)\\s+.*$"), "")
            .trim()
        val artistPrimary = cleanArtist
            .split(",", "&", " x ", " X ", " y ", " and ")
            .firstOrNull()
            ?.trim()
            .orEmpty()

        return listOf(
            cleanTitle to cleanArtist,
            titleWithoutFeat to cleanArtist,
            cleanTitle to artistPrimary,
            titleWithoutFeat to artistPrimary
        )
            .filter { (track, artist) -> track.isNotBlank() && artist.isNotBlank() }
            .distinctBy { (track, artist) ->
                "${track.lowercase(Locale.ROOT)}|${artist.lowercase(Locale.ROOT)}"
            }
    }

    fun cleanSongTitle(title: String): String {
        return title
            .replace(bracketRegex, " ")
            .replace(noiseRegex, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun cleanArtistName(artistName: String): String {
        return artistName
            .substringBefore(" - Topic")
            .substringBefore("VEVO")
            .replace(Regex("(?i)\\s+(feat\\.|ft\\.|featuring)\\s+.*$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
