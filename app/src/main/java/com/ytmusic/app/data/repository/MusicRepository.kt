package com.ytmusic.app.data.repository

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ytmusic.app.data.api.InnerTubeClient
import com.ytmusic.app.data.api.SearchFilter
import com.ytmusic.app.data.api.SearchResultItem
import com.ytmusic.app.data.api.YTMusicDownloader
import com.ytmusic.app.data.db.SongDao
import com.ytmusic.app.data.db.SongEntity
import com.ytmusic.app.data.model.AccountLibrary
import com.ytmusic.app.data.model.Artist
import com.ytmusic.app.data.model.ArtistDetails
import com.ytmusic.app.data.model.HomeSection
import com.ytmusic.app.data.model.LikeStatus
import com.ytmusic.app.data.model.LyricsInfo
import com.ytmusic.app.data.model.PlaybackSnapshot
import com.ytmusic.app.data.model.Result
import com.ytmusic.app.data.model.SearchResults
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.data.model.StreamResolvePolicy
import com.ytmusic.app.data.model.Thumbnail
import com.ytmusic.app.utils.ErrorReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Repositorio principal de musica.
 * Coordina NewPipeExtractor, InnerTube, cache local y biblioteca offline.
 */
class MusicRepository(
    private val client: InnerTubeClient,
    private val dataStore: DataStore<Preferences>,
    private val songDao: SongDao,
    private val context: Context
) {
    companion object {
        val PREF_COOKIES = stringPreferencesKey("yt_cookies")
        private val PREF_PLAYBACK_SNAPSHOT = stringPreferencesKey("playback_snapshot")
        private const val STREAM_CACHE_TTL_MS = 25 * 60 * 1000L
    }

    private data class CachedStreamUrl(val url: String, val expiresAt: Long)

    private val snapshotJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val streamCache = ConcurrentHashMap<String, CachedStreamUrl>()
    private val lyricsCache = ConcurrentHashMap<String, LyricsInfo>()
    private val cookies: Flow<String?> = dataStore.data.map { it[PREF_COOKIES] }

    suspend fun search(query: String, filter: SearchFilter = SearchFilter.SONGS): Result<SearchResults> {
        return withContext(Dispatchers.IO) {
            try {
                val session = activeCookies()
                val searchQuery = queryForFilter(query, filter)
                val items = client.searchSongs(searchQuery, session)
                val songs = items.map { it.toSong() }
                Result.Success(SearchResults(songs = songs))
            } catch (it: CancellationException) {
                throw it
            } catch (it: Throwable) {
                Log.e("MusicRepository", "Search error: ${it.message}", it)
                ErrorReporter.reportError(context, "Error de busqueda", it)
                Result.Error(it.message ?: "Error de busqueda", it)
            }
        }
    }

    suspend fun getHome(): Result<List<HomeSection>> {
        return withContext(Dispatchers.IO) {
            try {
                val session = activeCookies()
                val history = songDao.getRecentHistory(25)
                val favorites = songDao.getFavoriteSnapshot(25)
                val downloads = songDao.getDownloadSnapshot(12)
                val sections = mutableListOf<HomeSection>()

                client.getHomeFeed(session).forEach { feedSection ->
                    val songs = feedSection.items.map { it.toSong() }
                    if (songs.isNotEmpty()) sections.add(HomeSection(feedSection.title, songs))
                }

                if (favorites.isNotEmpty()) {
                    sections.add(0, HomeSection("Tus me gusta", favorites.map { it.toSong() }))
                }
                if (history.isNotEmpty()) {
                    sections.add(0, HomeSection("Vuelve a escuchar", history.map { it.toSong() }))
                }
                if (downloads.isNotEmpty()) {
                    sections.add(HomeSection("Disponible sin conexion", downloads.map { it.toSong() }))
                }

                val seedArtists = extractSeedArtists((favorites + history).map { it.artistName })
                val historyTitles = history.take(4).map { it.title }
                val queries = buildPersonalizedQueries(seedArtists, historyTitles, hasSession = !session.isNullOrBlank())

                val querySections = coroutineScope {
                    queries.distinct().take(10).map { query ->
                        async {
                            query to client.searchSongs(query, session).take(24)
                        }
                    }.awaitAll()
                }

                querySections.forEach { (query, items) ->
                    if (items.isNotEmpty()) {
                        sections.add(HomeSection(titleForQuery(query, seedArtists), items.map { it.toSong() }))
                    }
                }

                Result.Success(cleanSections(sections))
            } catch (it: CancellationException) {
                throw it
            } catch (it: Throwable) {
                Log.e("MusicRepository", "Home error: ${it.message}", it)
                ErrorReporter.reportError(context, "Error al cargar inicio", it)
                Result.Error(it.message ?: "Error al cargar inicio", it)
            }
        }
    }

    suspend fun getExploreSections(): Result<List<HomeSection>> {
        return withContext(Dispatchers.IO) {
            try {
                val session = activeCookies()
                val queries = listOf(
                    "top canciones chile",
                    "top canciones global",
                    "nuevos lanzamientos musica",
                    "reggaeton chile",
                    "pop hits",
                    "rock latino"
                )
                val sections = coroutineScope {
                    queries.map { query ->
                        async {
                            val songs = client.searchSongs(query, session).take(18).map { it.toSong() }
                            HomeSection(titleForQuery(query, emptyList()), songs)
                        }
                    }.awaitAll()
                }
                Result.Success(cleanSections(sections))
            } catch (it: CancellationException) {
                throw it
            } catch (it: Throwable) {
                Result.Error(it.message ?: "Error al cargar explorar", it)
            }
        }
    }

    suspend fun getSongsForMood(query: String): Result<List<Song>> {
        return withContext(Dispatchers.IO) {
            try {
                val session = activeCookies()
                Result.Success(client.searchSongs(query, session).take(30).map { it.toSong() })
            } catch (it: CancellationException) {
                throw it
            } catch (it: Throwable) {
                Result.Error(it.message ?: "Error al cargar musica", it)
            }
        }
    }

    suspend fun syncAccountLibrary(): Result<AccountLibrary> {
        return withContext(Dispatchers.IO) {
            try {
                val session = activeCookies()
                    ?: return@withContext Result.Error("No hay sesion activa")
                val library = client.getAccountLibrary(session)

                library.likedSongs.forEach { song ->
                    val likedSong = song.copy(likeStatus = LikeStatus.LIKE)
                    songDao.upsert(SongEntity.fromSong(likedSong))
                    songDao.updateFavorite(song.videoId, true)
                }

                val now = System.currentTimeMillis()
                library.historySongs.forEachIndexed { index, song ->
                    songDao.upsert(SongEntity.fromSong(song))
                    songDao.importPlayHistory(song.videoId, now - index * 60_000L)
                }

                Result.Success(
                    library.copy(
                        likedSongs = library.likedSongs.map { decorateSong(it).copy(likeStatus = LikeStatus.LIKE) },
                        historySongs = library.historySongs.map { decorateSong(it) }
                    )
                )
            } catch (it: CancellationException) {
                throw it
            } catch (it: Throwable) {
                Log.e("MusicRepository", "Account sync error: ${it.message}", it)
                Result.Error(it.message ?: "Error sincronizando cuenta", it)
            }
        }
    }

    suspend fun getArtistDetails(artistId: String): Result<com.ytmusic.app.data.model.ArtistDetails> {
        return withContext(Dispatchers.IO) {
            try {
                val session = activeCookies()
                val details = client.getArtistDetails(artistId, session)
                    ?: return@withContext Result.Error("No se pudieron obtener los detalles del artista")
                Result.Success(details)
            } catch (it: CancellationException) {
                throw it
            } catch (it: Throwable) {
                Log.e("MusicRepository", "Error fetching artist details: ${it.message}", it)
                Result.Error("Error al cargar perfil del artista", it)
            }
        }
    }

    suspend fun getArtistBrowseId(artistName: String): String? {
        return withContext(Dispatchers.IO) {
            val session = activeCookies()
            client.getArtistBrowseId(artistName, session)
        }
    }

    suspend fun getPlaylistSongs(playlistId: String): Result<List<Song>> {
        return withContext(Dispatchers.IO) {
            try {
                val session = activeCookies()
                val songs = client.getPlaylistSongs(playlistId, session)
                    .map { decorateSong(it) }
                Result.Success(songs)
            } catch (it: CancellationException) {
                throw it
            } catch (it: Throwable) {
                Result.Error(it.message ?: "Error cargando playlist", it)
            }
        }
    }

    suspend fun getStreamUrl(
        videoId: String,
        policy: StreamResolvePolicy = StreamResolvePolicy.Normal
    ): Result<String> {
        return withContext(Dispatchers.IO) {
            try {
                val dbSong = songDao.getSong(videoId)
                if (dbSong?.isDownloaded == true && dbSong.localFilePath != null) {
                    val file = File(dbSong.localFilePath)
                    if (file.exists() && file.length() > 0L) {
                        return@withContext Result.Success(file.toURI().toString())
                    }
                }

                val now = System.currentTimeMillis()
                if (policy == StreamResolvePolicy.Normal) {
                    streamCache[videoId]?.takeIf { it.expiresAt > now }?.let {
                        return@withContext Result.Success(it.url)
                    }
                }

                val session = activeCookies()
                val fastUrl = runCatching {
                    client.getFastAudioUrl(
                        videoId = videoId,
                        cookies = session,
                        preferDownload = policy == StreamResolvePolicy.Download
                    )
                }
                    .onFailure {
                        it.throwIfCancellation()
                        Log.w("MusicRepository", "Fast stream failed for $videoId: ${it.message}")
                    }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }

                val url = fastUrl ?: runCatching {
                    val streamInfo = client.getStreamInfo(videoId, session)
                    client.getBestAudioUrl(streamInfo)
                }.onFailure {
                    it.throwIfCancellation()
                    Log.w("MusicRepository", "NewPipe fallback failed for $videoId: ${it.message}")
                }.getOrNull()
                    ?: return@withContext Result.Error("No se encontro stream reproducible para $videoId")

                if (policy != StreamResolvePolicy.Download) {
                    streamCache[videoId] = CachedStreamUrl(url, now + STREAM_CACHE_TTL_MS)
                }
                Result.Success(url)
            } catch (it: CancellationException) {
                throw it
            } catch (it: Throwable) {
                Log.e("MusicRepository", "Stream error for $videoId: ${it.message}", it)
                Result.Error(it.message ?: "Error obteniendo stream", it)
            }
        }
    }

    fun invalidateStreamUrl(videoId: String) {
        streamCache.remove(videoId)
    }

    suspend fun prefetchStreamUrls(songs: List<Song>, limit: Int = 2) {
        withContext(Dispatchers.IO) {
            songs.take(limit).forEach { song ->
                if (!streamCache.containsKey(song.videoId)) {
                    runCatching { getStreamUrl(song.videoId) }
                        .onFailure { it.throwIfCancellation() }
                }
            }
        }
    }

    suspend fun getLyrics(song: Song, durationMs: Long = song.durationSeconds * 1_000L): Result<LyricsInfo> {
        return withContext(Dispatchers.IO) {
            try {
                lyricsCache[song.videoId]?.let { return@withContext Result.Success(it) }
                val session = activeCookies()
                val lyrics = client.getLyrics(song.videoId, song.title, song.artistsText, durationMs, session)
                    ?: return@withContext Result.Error("Letra no disponible")
                lyricsCache[song.videoId] = lyrics
                Result.Success(lyrics)
            } catch (it: CancellationException) {
                throw it
            } catch (it: Throwable) {
                Result.Error(it.message ?: "Error cargando letra", it)
            }
        }
    }

    suspend fun addToHistory(song: Song) {
        withContext(Dispatchers.IO) {
            songDao.upsert(SongEntity.fromSong(song))
            songDao.updatePlayHistory(song.videoId, System.currentTimeMillis())
        }
    }

    suspend fun toggleFavorite(song: Song): Boolean {
        return withContext(Dispatchers.IO) {
            val isFav = song.likeStatus != LikeStatus.LIKE
            songDao.upsert(SongEntity.fromSong(song))
            songDao.updateFavorite(song.videoId, isFav)
            isFav
        }
    }

    fun getFavorites(): Flow<List<Song>> = songDao.getFavorites().map { list -> list.map { it.toSong() } }
    fun getHistory(): Flow<List<Song>> = songDao.getHistory().map { list -> list.map { it.toSong() } }
    fun getDownloads(): Flow<List<Song>> = songDao.getDownloads().map { list -> list.map { it.toSong() } }

    fun observePlaybackSnapshot(): Flow<PlaybackSnapshot?> {
        return dataStore.data.map { preferences ->
            preferences[PREF_PLAYBACK_SNAPSHOT]?.let { raw ->
                runCatching { snapshotJson.decodeFromString<PlaybackSnapshot>(raw) }.getOrNull()
            }
        }
    }

    suspend fun playbackSnapshotOnce(): PlaybackSnapshot? {
        return observePlaybackSnapshot().first()
    }

    suspend fun savePlaybackSnapshot(snapshot: PlaybackSnapshot) {
        dataStore.edit { preferences ->
            preferences[PREF_PLAYBACK_SNAPSHOT] = snapshotJson.encodeToString(snapshot)
        }
    }

    suspend fun getRelatedSongs(videoId: String): Result<List<Song>> {
        return withContext(Dispatchers.IO) {
            try {
                val session = activeCookies()
                val seedSong = songDao.getSong(videoId)?.toSong()
                val collected = mutableListOf<Song>()

                collected += client.getWatchNextSongs(videoId, session)
                if (collected.size < 12) {
                    collected += client.getRelatedVideos(videoId, session).map { it.toSong() }
                }
                if (collected.size < 12 && seedSong != null) {
                    fallbackRadioQueries(seedSong).forEach { query ->
                        if (collected.size >= 36) return@forEach
                        collected += client.searchSongs(query, session).take(18).map { it.toSong() }
                    }
                }

                Result.Success(
                    collected
                        .filter { it.videoId.isNotBlank() && it.videoId != videoId }
                        .distinctBy { it.videoId }
                        .map { decorateSong(it) }
                        .take(60)
                )
            } catch (it: CancellationException) {
                throw it
            } catch (it: Throwable) {
                Result.Error("Error obteniendo videos relacionados", it)
            }
        }
    }

    suspend fun saveCookies(cookiesString: String) {
        val normalized = normalizeCookies(cookiesString)
        dataStore.edit { it[PREF_COOKIES] = normalized }
        YTMusicDownloader.setCookies(normalized)
    }

    suspend fun clearCookies() {
        dataStore.edit { it.remove(PREF_COOKIES) }
        YTMusicDownloader.setCookies(null)
    }

    fun isLoggedIn(): Flow<Boolean> = cookies.map { looksAuthenticated(it) }

    private suspend fun activeCookies(): String? {
        val current = dataStore.data.first()[PREF_COOKIES]
            ?.let { normalizeCookies(it) }
            ?.takeIf { it.isNotBlank() }
        YTMusicDownloader.setCookies(current)
        return current
    }

    private suspend fun SearchResultItem.toSong(): Song {
        val dbSong = songDao.getSong(videoId)
        return Song(
            videoId = videoId,
            title = title,
            artists = listOf(Artist(name = artistName.ifBlank { "Artista desconocido" })),
            thumbnails = if (thumbnailUrl.isNotEmpty()) {
                listOf(Thumbnail(thumbnailUrl, 500, 500))
            } else {
                emptyList()
            },
            durationSeconds = durationSeconds,
            isDownloaded = dbSong?.isDownloaded == true,
            localPath = dbSong?.localFilePath,
            likeStatus = if (dbSong?.isFavorite == true) LikeStatus.LIKE else LikeStatus.INDIFFERENT
        )
    }

    private suspend fun decorateSong(song: Song): Song {
        val dbSong = songDao.getSong(song.videoId)
        return song.copy(
            isDownloaded = dbSong?.isDownloaded == true,
            localPath = dbSong?.localFilePath,
            likeStatus = if (dbSong?.isFavorite == true || song.likeStatus == LikeStatus.LIKE) {
                LikeStatus.LIKE
            } else {
                LikeStatus.INDIFFERENT
            }
        )
    }

    private fun cleanSections(sections: List<HomeSection>): List<HomeSection> {
        val seenSectionTitles = mutableSetOf<String>()
        return sections.mapNotNull { section ->
            val songs = section.contents.filterIsInstance<Song>()
                .filter { it.videoId.isNotBlank() && !it.videoId.startsWith("demo_") }
                .distinctBy { it.videoId }
                .take(24)
            val normalizedTitle = section.title.trim().lowercase(Locale.getDefault())
            if (songs.isEmpty() || !seenSectionTitles.add(normalizedTitle)) {
                null
            } else {
                HomeSection(section.title, songs)
            }
        }.take(12)
    }

    private fun buildPersonalizedQueries(
        seedArtists: List<String>,
        historyTitles: List<String>,
        hasSession: Boolean
    ): List<String> {
        val queries = mutableListOf<String>()
        seedArtists.take(4).forEach { artist ->
            queries += "$artist mix"
            queries += "canciones de $artist"
        }
        historyTitles.take(2).forEach { title ->
            queries += "$title radio"
        }
        if (hasSession) {
            queries += "recomendaciones para mi"
        }
        queries += listOf(
            "top canciones chile",
            "nuevos lanzamientos musica latina",
            "descubrimiento semanal musica",
            "top canciones global",
            "reggaeton 2026",
            "pop latino hits"
        )
        return queries
    }

    private fun extractSeedArtists(artistNames: List<String>): List<String> {
        return artistNames
            .flatMap { raw ->
                raw.split("\u2022", ",", "&", "feat.", "ft.", " y ", " and ")
            }
            .map { it.trim() }
            .filter { it.length >= 2 && !it.equals("Artista desconocido", ignoreCase = true) }
            .distinctBy { it.lowercase(Locale.getDefault()) }
            .take(5)
    }

    private fun queryForFilter(query: String, filter: SearchFilter): String {
        return when (filter) {
            SearchFilter.ALBUMS -> "$query album"
            SearchFilter.ARTISTS -> "$query artista"
            SearchFilter.PLAYLISTS -> "$query playlist"
            SearchFilter.VIDEOS -> "$query video"
            else -> query
        }
    }

    private fun fallbackRadioQueries(song: Song): List<String> {
        val artist = song.artistsText.substringBefore("\u2022").trim()
        return listOf(
            "${song.title} radio",
            "$artist mix",
            "$artist canciones populares",
            "musica similar a ${song.title}"
        ).filter { it.isNotBlank() }
    }

    private fun titleForQuery(query: String, seedArtists: List<String>): String {
        val lower = query.lowercase(Locale.getDefault())
        return when {
            lower.contains("mix") && seedArtists.isNotEmpty() -> "Mix para ti"
            lower.contains("radio") -> "Radio segun tu historial"
            lower.contains("chile") -> "Exitos de Chile"
            lower.contains("nuevos") -> "Nuevos lanzamientos"
            lower.contains("descubrimiento") -> "Descubrimiento"
            lower.contains("global") -> "Top global"
            lower.contains("reggaeton") -> "Reggaeton"
            lower.contains("pop") -> "Pop latino"
            lower.contains("rock") -> "Rock latino"
            else -> query.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }
    }

    private fun normalizeCookies(raw: String): String {
        return raw
            .trim()
            .removePrefix("Cookie:")
            .trim()
            .lines()
            .joinToString("; ") { it.trim().trimEnd(';') }
            .replace(Regex(";\\s*;"), ";")
    }

    private fun looksAuthenticated(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val normalized = normalizeCookies(raw)
        return listOf("SID=", "HSID=", "SAPISID=", "__Secure-3PSID=", "__Secure-3PAPISID=")
            .any { normalized.contains(it) }
    }
}

private fun Throwable.throwIfCancellation() {
    if (this is CancellationException) throw this
}
