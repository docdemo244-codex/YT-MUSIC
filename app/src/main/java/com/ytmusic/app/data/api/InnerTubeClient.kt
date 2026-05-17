package com.ytmusic.app.data.api

import android.util.Log
import com.ytmusic.app.BuildConfig
import com.ytmusic.app.data.model.AccountLibrary
import com.ytmusic.app.data.model.Artist
import com.ytmusic.app.data.model.ArtistDetails
import com.ytmusic.app.data.model.HomeSection
import com.ytmusic.app.data.model.LyricsInfo
import com.ytmusic.app.data.model.Playlist
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.data.model.Thumbnail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NPERequest
import org.schabi.newpipe.extractor.downloader.Response as NPEResponse
import org.schabi.newpipe.extractor.services.youtube.YoutubeService
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeStreamLinkHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Downloader personalizado que conecta NewPipeExtractor con OkHttp.
 * Tambien permite inyectar la sesion de YouTube Music capturada por la app.
 */
class YTMusicDownloader private constructor() : Downloader() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    override fun execute(request: NPERequest): NPEResponse {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBuilder = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("X-Youtube-Client-Name", "67")
            .header("X-Youtube-Client-Version", CLIENT_VERSION)

        val cookies = cookieHeader
        if (!cookies.isNullOrBlank()) {
            requestBuilder.header("Cookie", cookies)
            createSapisidHash(cookies)?.let { requestBuilder.header("Authorization", it) }
        }

        headers.forEach { (key, values) ->
            values.forEach { value -> requestBuilder.header(key, value) }
        }

        @Suppress("DEPRECATION")
        val body = if (dataToSend != null) {
            okhttp3.RequestBody.create(null, dataToSend)
        } else {
            null
        }

        @Suppress("DEPRECATION")
        val req = when (httpMethod) {
            "POST" -> requestBuilder.post(body ?: okhttp3.RequestBody.create(null, ByteArray(0))).build()
            "DELETE" -> requestBuilder.delete(body).build()
            else -> requestBuilder.get().build()
        }

        val response: Response = client.newCall(req).execute()
        val responseBody = response.body?.string() ?: ""
        val responseHeaders = mutableMapOf<String, List<String>>()
        response.headers.names().forEach { name ->
            responseHeaders[name] = response.headers.values(name)
        }

        return NPEResponse(
            response.code,
            response.message,
            responseHeaders,
            responseBody,
            response.request.url.toString()
        )
    }

    companion object {
        const val ORIGIN = "https://music.youtube.com"
        const val CLIENT_VERSION = "1.20240702.01.00"
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

        @Volatile
        private var INSTANCE: YTMusicDownloader? = null

        @Volatile
        private var cookieHeader: String? = null

        fun setCookies(cookies: String?) {
            cookieHeader = cookies?.takeIf { it.isNotBlank() }
        }

        fun getInstance(): YTMusicDownloader {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: YTMusicDownloader().also { INSTANCE = it }
            }
        }

        fun createSapisidHash(cookies: String): String? {
            val sapisid = cookies.split(";")
                .map { it.trim() }
                .firstNotNullOfOrNull { cookie ->
                    val key = cookie.substringBefore("=", "")
                    val value = cookie.substringAfter("=", "")
                    when (key) {
                        "SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID" -> value.takeIf { it.isNotBlank() }
                        else -> null
                    }
                } ?: return null

            val timestamp = System.currentTimeMillis() / 1000
            val input = "$timestamp $sapisid $ORIGIN"
            val digest = MessageDigest.getInstance("SHA-1")
                .digest(input.toByteArray())
                .joinToString("") { "%02x".format(it) }
            return "SAPISIDHASH ${timestamp}_$digest"
        }
    }
}

enum class SearchFilter(val value: String) {
    ALL("all"),
    SONGS("songs"),
    VIDEOS("videos"),
    ALBUMS("albums"),
    ARTISTS("artists"),
    PLAYLISTS("playlists")
}

/**
 * Cliente principal de YouTube Music.
 * NewPipeExtractor cubre busqueda/streams; InnerTube directo cubre home y letras.
 */
class InnerTubeClient {

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val youtubeService: YoutubeService
        get() = NewPipe.getService(ServiceList.YouTube.serviceId) as YoutubeService

    suspend fun getStreamInfo(videoId: String, cookies: String? = null): StreamInfo {
        return withContext(Dispatchers.IO) {
            YTMusicDownloader.setCookies(cookies)
            val url = "https://www.youtube.com/watch?v=$videoId"
            val linkHandler = YoutubeStreamLinkHandlerFactory.getInstance().fromUrl(url)
            val extractor = youtubeService.getStreamExtractor(linkHandler) as YoutubeStreamExtractor
            extractor.fetchPage()
            StreamInfo.getInfo(extractor)
        }
    }

    suspend fun getFastAudioUrl(
        videoId: String,
        cookies: String? = null,
        preferDownload: Boolean = false
    ): String? {
        return withContext(Dispatchers.IO) {
            streamClientProfiles.firstNotNullOfOrNull { profile ->
                val body = buildInnerTubeBody(
                    payload = buildJsonObject {
                        put("videoId", videoId)
                        put("contentCheckOk", true)
                        put("racyCheckOk", true)
                        put(
                            "playbackContext",
                            buildJsonObject {
                                put(
                                    "contentPlaybackContext",
                                    buildJsonObject {
                                        put("html5Preference", "HTML5_PREF_WANTS")
                                    }
                                )
                            }
                        )
                    },
                    profile = profile
                )
                val response = postInnerTube("player", body, cookies, profile) ?: return@firstNotNullOfOrNull null
                val candidates = InnerTubeParser.parsePlayableStreamCandidates(response)
                val audioOnly = candidates.filter { it.isAudioOnly }
                val playablePool = audioOnly.ifEmpty { candidates }
                val selected = if (preferDownload) {
                    val downloadPool = audioOnly.ifEmpty {
                        candidates.filter { candidate ->
                            candidate.qualityLabel.startsWith("144") ||
                                candidate.qualityLabel.startsWith("240") ||
                                candidate.qualityLabel.startsWith("360") ||
                                candidate.qualityLabel.isBlank()
                        }
                    }
                    downloadPool
                        .filter { it.mimeType.contains("webm") || it.mimeType.contains("opus") }
                        .filter { it.bitrate in 96_000..170_000 }
                        .maxByOrNull { it.bitrate }
                        ?: downloadPool
                            .filter { it.bitrate <= 170_000 }
                            .maxByOrNull { it.bitrate }
                        ?: downloadPool.minByOrNull { it.contentLength.takeIf { size -> size > 0L } ?: Long.MAX_VALUE }
                } else {
                    playablePool.maxWithOrNull(compareBy({ if (it.isAudioOnly) 1 else 0 }, { it.bitrate }, { it.contentLength }))
                }
                selected?.url ?: if (!preferDownload) InnerTubeParser.parseHlsManifestUrl(response) else null
            }
        }
    }

    private data class InnerTubeClientProfile(
        val clientName: String,
        val clientVersion: String,
        val clientHeader: String,
        val extraClientFields: JsonObject = buildJsonObject {}
    )

    private val streamClientProfiles = listOf(
        InnerTubeClientProfile(
            clientName = "ANDROID_MUSIC",
            clientVersion = "7.27.52",
            clientHeader = "21",
            extraClientFields = buildJsonObject {
                put("androidSdkVersion", 34)
                put("osName", "Android")
                put("osVersion", "14")
                put("platform", "MOBILE")
                put("userAgent", "com.google.android.apps.youtube.music/7.27.52 (Linux; U; Android 14)")
            }
        ),
        InnerTubeClientProfile(
            clientName = "ANDROID",
            clientVersion = "19.09.37",
            clientHeader = "3",
            extraClientFields = buildJsonObject {
                put("androidSdkVersion", 34)
                put("osName", "Android")
                put("osVersion", "14")
                put("platform", "MOBILE")
                put("userAgent", "com.google.android.youtube/19.09.37 (Linux; U; Android 14)")
            }
        ),
        InnerTubeClientProfile(
            clientName = "IOS",
            clientVersion = "19.09.3",
            clientHeader = "5",
            extraClientFields = buildJsonObject {
                put("deviceMake", "Apple")
                put("deviceModel", "iPhone16,2")
                put("osName", "iOS")
                put("osVersion", "17.5.1.21F90")
                put("platform", "MOBILE")
            }
        ),
        InnerTubeClientProfile(
            clientName = "WEB",
            clientVersion = YTMusicDownloader.CLIENT_VERSION,
            clientHeader = "1"
        ),
        InnerTubeClientProfile(
            clientName = "MWEB",
            clientVersion = "2.20240702.01.00",
            clientHeader = "2"
        ),
        InnerTubeClientProfile(
            clientName = "WEB_REMIX",
            clientVersion = YTMusicDownloader.CLIENT_VERSION,
            clientHeader = "67"
        )
    )

    suspend fun getWebAudioUrl(videoId: String, cookies: String? = null): String? {
        return withContext(Dispatchers.IO) {
            val profile = streamClientProfiles.last()
            val body = buildInnerTubeBody(
                payload = buildJsonObject {
                    put("videoId", videoId)
                    put("contentCheckOk", true)
                    put("racyCheckOk", true)
                    put(
                        "playbackContext",
                        buildJsonObject {
                            put(
                                "contentPlaybackContext",
                                buildJsonObject {
                                    put("html5Preference", "HTML5_PREF_WANTS")
                                }
                            )
                        }
                    )
                },
                profile = profile
            )
            val response = postInnerTube("player", body, cookies, profile) ?: return@withContext null
            InnerTubeParser.parseStreamUrl(response)
        }
    }

    fun getBestAudioUrl(streamInfo: StreamInfo): String? {
        val audioStreams = streamInfo.audioStreams
        if (audioStreams.isNullOrEmpty()) return null

        val opusStream = audioStreams
            .filter {
                it.format?.mimeType?.contains("webm") == true ||
                    it.format?.name?.contains("OPUS", ignoreCase = true) == true
            }
            .maxByOrNull { it.averageBitrate }

        if (opusStream != null) {
            Log.d("InnerTubeClient", "Using Opus stream: ${opusStream.averageBitrate}kbps")
            return opusStream.content
        }

        val aacStream = audioStreams
            .filter {
                it.format?.mimeType?.contains("mp4") == true ||
                    it.format?.name?.contains("M4A", ignoreCase = true) == true
            }
            .maxByOrNull { it.averageBitrate }

        if (aacStream != null) {
            Log.d("InnerTubeClient", "Using AAC stream: ${aacStream.averageBitrate}kbps")
            return aacStream.content
        }

        val best = audioStreams.maxByOrNull { it.averageBitrate }
        Log.d("InnerTubeClient", "Using fallback stream: ${best?.averageBitrate}kbps")
        return best?.content
    }

    suspend fun searchSongs(query: String, cookies: String? = null): List<SearchResultItem> {
        return withContext(Dispatchers.IO) {
            try {
                YTMusicDownloader.setCookies(cookies)
                val linkHandler = youtubeService.searchQHFactory.fromQuery(
                    query,
                    listOf("music_songs"),
                    ""
                )
                val extractor = youtubeService.getSearchExtractor(linkHandler)
                extractor.fetchPage()

                extractor.initialPage.items.mapNotNull { item ->
                    when (item) {
                        is org.schabi.newpipe.extractor.stream.StreamInfoItem -> {
                            val videoId = extractVideoId(item.url).takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            SearchResultItem(
                                videoId = videoId,
                                title = item.name,
                                artistName = item.uploaderName ?: "",
                                thumbnailUrl = getHighResThumbnailUrl(item.thumbnails.maxByOrNull { it.width }?.url ?: ""),
                                durationSeconds = item.duration.toInt()
                            )
                        }
                        else -> null
                    }
                }.distinctBy { it.videoId }
            } catch (e: Exception) {
                Log.e("InnerTubeClient", "Search error: ${e.message}", e)
                emptyList()
            }
        }
    }

    suspend fun getArtistDetails(artistId: String, cookies: String? = null): ArtistDetails? {
        return withContext(Dispatchers.IO) {
            val response = getBrowseJson(artistId, cookies) ?: return@withContext null
            InnerTubeParser.parseArtistDetails(response, artistId)
        }
    }

    suspend fun getArtistBrowseId(artistName: String, cookies: String? = null): String? {
        return withContext(Dispatchers.IO) {
            val body = buildInnerTubeBody(
                buildJsonObject {
                    put("query", artistName)
                }
            )
            val response = postInnerTube("search", body, cookies) ?: return@withContext null
            InnerTubeParser.findArtistBrowseId(response, artistName)
        }
    }

    suspend fun getHomeFeed(cookies: String? = null): List<HomeFeedSection> {
        return withContext(Dispatchers.IO) {
            val innerTubeSections = runCatching {
                getBrowseSections("FEmusic_home", cookies)
            }.getOrElse {
                Log.e("InnerTubeClient", "InnerTube home error: ${it.message}", it)
                emptyList()
            }

            if (innerTubeSections.isNotEmpty()) {
                return@withContext innerTubeSections
            }

            val fallbackQueries = listOf(
                "top canciones chile",
                "nuevos lanzamientos musica latina",
                "top canciones global",
                "reggaeton hits",
                "pop hits"
            )

            fallbackQueries.mapNotNull { query ->
                val items = searchSongs(query, cookies).take(18)
                if (items.isNotEmpty()) {
                    HomeFeedSection(titleForQuery(query), items)
                } else {
                    null
                }
            }
        }
    }

    suspend fun getRelatedVideos(videoId: String, cookies: String? = null): List<SearchResultItem> {
        return withContext(Dispatchers.IO) {
            try {
                YTMusicDownloader.setCookies(cookies)
                val url = "https://www.youtube.com/watch?v=$videoId"
                val linkHandler = YoutubeStreamLinkHandlerFactory.getInstance().fromUrl(url)
                val extractor = youtubeService.getStreamExtractor(linkHandler) as YoutubeStreamExtractor
                extractor.fetchPage()

                extractor.relatedItems?.items.orEmpty().mapNotNull { item ->
                    when (item) {
                        is org.schabi.newpipe.extractor.stream.StreamInfoItem -> {
                            val id = extractVideoId(item.url).takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            SearchResultItem(
                                videoId = id,
                                title = item.name,
                                artistName = item.uploaderName ?: "",
                                thumbnailUrl = getHighResThumbnailUrl(item.thumbnails.maxByOrNull { it.width }?.url ?: ""),
                                durationSeconds = item.duration.toInt()
                            )
                        }
                        else -> null
                    }
                }.distinctBy { it.videoId }
            } catch (e: Exception) {
                Log.e("InnerTubeClient", "Related error: ${e.message}", e)
                emptyList()
            }
        }
    }

    suspend fun getWatchNextSongs(videoId: String, cookies: String? = null): List<Song> {
        return withContext(Dispatchers.IO) {
            val body = buildInnerTubeBody(
                buildJsonObject {
                    put("videoId", videoId)
                    put("isAudioOnly", true)
                    put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL")
                    put(
                        "watchEndpointMusicSupportedConfigs",
                        buildJsonObject {
                            put(
                                "watchEndpointMusicConfig",
                                buildJsonObject {
                                    put("musicVideoType", "MUSIC_VIDEO_TYPE_ATV")
                                }
                            )
                        }
                    )
                }
            )
            val response = postInnerTube("next", body, cookies) ?: return@withContext emptyList()
            InnerTubeParser.parseNextSongs(response)
        }
    }

    suspend fun getAccountLibrary(cookies: String): AccountLibrary {
        return withContext(Dispatchers.IO) {
            if (cookies.isBlank()) return@withContext AccountLibrary()

            val likedSongs = listOf("VLLM", "FEmusic_liked_videos")
                .flatMap { browseId -> getBrowseSongs(browseId, cookies) }
                .distinctBy { it.videoId }

            val historySongs = getBrowseSongs("FEmusic_history", cookies)
                .distinctBy { it.videoId }

            val playlists = listOf("FEmusic_library_playlists", "FEmusic_library_landing")
                .flatMap { browseId -> getBrowsePlaylists(browseId, cookies) }
                .filterNot { it.title.equals("Liked Music", ignoreCase = true) }
                .distinctBy { it.id }

            AccountLibrary(
                likedSongs = likedSongs,
                historySongs = historySongs,
                playlists = playlists
            )
        }
    }

    suspend fun getPlaylistSongs(playlistId: String, cookies: String? = null): List<Song> {
        return withContext(Dispatchers.IO) {
            val browseId = if (playlistId.startsWith("VL")) playlistId else "VL$playlistId"
            getBrowseSongs(browseId, cookies).take(200)
        }
    }

    suspend fun getLyrics(
        videoId: String,
        title: String,
        artistName: String,
        durationMs: Long = 0L,
        cookies: String? = null
    ): LyricsInfo? {
        return withContext(Dispatchers.IO) {
            getYouTubeMusicLyrics(videoId, cookies)
                ?: getLrclibLyrics(title, artistName, durationMs)
        }
    }

    private fun getBrowseSections(browseId: String, cookies: String?): List<HomeFeedSection> {
        val body = buildInnerTubeBody(
            buildJsonObject {
                put("browseId", browseId)
            }
        )
        val response = postInnerTube("browse", body, cookies) ?: return emptyList()
        val sections = InnerTubeParser.parseHomeSections(response)
        return sections.mapNotNull { it.toFeedSection() }.distinctBy { it.title }
    }

    private fun getBrowseSongs(browseId: String, cookies: String?): List<Song> {
        val response = getBrowseJson(browseId, cookies) ?: return emptyList()
        return InnerTubeParser.parseSongsDeep(response)
    }

    private fun getBrowsePlaylists(browseId: String, cookies: String?): List<Playlist> {
        val response = getBrowseJson(browseId, cookies) ?: return emptyList()
        return InnerTubeParser.parsePlaylistsDeep(response)
    }

    private fun getBrowseJson(browseId: String, cookies: String?): JsonObject? {
        val body = buildInnerTubeBody(
            buildJsonObject {
                put("browseId", browseId)
            }
        )
        return postInnerTube("browse", body, cookies)
    }

    private fun getYouTubeMusicLyrics(videoId: String, cookies: String?): LyricsInfo? {
        val nextBody = buildInnerTubeBody(
            buildJsonObject {
                put("videoId", videoId)
            }
        )
        val nextJson = postInnerTube("next", nextBody, cookies) ?: return null
        val lyricsBrowseId = InnerTubeParser.findLyricsBrowseId(nextJson) ?: return null
        val lyricsBody = buildInnerTubeBody(
            buildJsonObject {
                put("browseId", lyricsBrowseId)
            }
        )
        val lyricsJson = postInnerTube("browse", lyricsBody, cookies) ?: return null
        return InnerTubeParser.parseLyrics(lyricsJson)
    }

    private fun postInnerTube(
        endpoint: String,
        body: String,
        cookies: String?,
        profile: InnerTubeClientProfile = streamClientProfiles.last()
    ): JsonObject? {
        val requestBuilder = Request.Builder()
            .url("${BuildConfig.INNERTUBE_BASE_URL}$endpoint?key=${BuildConfig.INNERTUBE_API_KEY}")
            .post(body.toRequestBody(jsonMediaType))
            .header("User-Agent", YTMusicDownloader.USER_AGENT)
            .header("Origin", YTMusicDownloader.ORIGIN)
            .header("Referer", "${YTMusicDownloader.ORIGIN}/")
            .header("Content-Type", "application/json")
            .header("X-Goog-Visitor-Id", "")
            .header("X-Youtube-Client-Name", profile.clientHeader)
            .header("X-Youtube-Client-Version", profile.clientVersion)

        if (!cookies.isNullOrBlank()) {
            requestBuilder.header("Cookie", cookies)
            YTMusicDownloader.createSapisidHash(cookies)?.let { auth ->
                requestBuilder.header("Authorization", auth)
            }
        }

        return try {
            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val raw = response.body?.string().orEmpty()
                json.parseToJsonElement(raw).jsonObject
            }
        } catch (e: Exception) {
            Log.e("InnerTubeClient", "InnerTube $endpoint failed: ${e.message}", e)
            null
        }
    }

    private fun buildInnerTubeBody(
        payload: JsonObject,
        profile: InnerTubeClientProfile = streamClientProfiles.last()
    ): String {
        return buildJsonObject {
            put(
                "context",
                buildJsonObject {
                    put(
                        "client",
                        buildJsonObject {
                            put("clientName", profile.clientName)
                            put("clientVersion", profile.clientVersion)
                            put("hl", "es")
                            put("gl", "CL")
                            profile.extraClientFields.entries.forEach { (key, value) -> put(key, value) }
                        }
                    )
                    put(
                        "user",
                        buildJsonObject {
                            put("lockedSafetyMode", false)
                        }
                    )
                }
            )
            payload.entries.forEach { (key, value) -> put(key, value) }
        }.toString()
    }

    private fun getLrclibLyrics(title: String, artistName: String, durationMs: Long): LyricsInfo? {
        return LyricsUtils.searchVariants(title, artistName).firstNotNullOfOrNull { (track, artist) ->
            val encodedTitle = URLEncoder.encode(track, "UTF-8")
            val encodedArtist = URLEncoder.encode(artist, "UTF-8")
            val request = Request.Builder()
                .url("https://lrclib.net/api/search?track_name=$encodedTitle&artist_name=$encodedArtist")
                .header("User-Agent", "YTMusicApp/1.1.0")
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@firstNotNullOfOrNull null
                    val raw = response.body?.string().orEmpty()
                    val results = json.parseToJsonElement(raw).jsonArray
                    val best = results.firstOrNull()?.jsonObject ?: return@firstNotNullOfOrNull null
                    val synced = best["syncedLyrics"]?.jsonPrimitive?.contentOrNull
                    val plain = best["plainLyrics"]?.jsonPrimitive?.contentOrNull
                    when {
                        !synced.isNullOrBlank() -> LyricsUtils.fromSynced(synced, source = "LRCLIB")
                        !plain.isNullOrBlank() -> LyricsUtils.fromPlain(plain, source = "LRCLIB", durationMs = durationMs)
                        else -> null
                    }
                }
            } catch (e: Exception) {
                Log.e("InnerTubeClient", "LRCLIB lyrics failed: ${e.message}", e)
                null
            }
        }
    }

    private fun HomeSection.toFeedSection(): HomeFeedSection? {
        val items = contents.filterIsInstance<Song>()
            .map { song ->
                SearchResultItem(
                    videoId = song.videoId,
                    title = song.title,
                    artistName = song.artistsText,
                    thumbnailUrl = song.thumbnailUrl,
                    durationSeconds = song.durationSeconds
                )
            }
            .distinctBy { it.videoId }
            .take(24)
        return if (items.isNotEmpty()) HomeFeedSection(title, items) else null
    }

    private fun getHighResThumbnailUrl(url: String): String {
        if (url.isEmpty()) return url

        if (url.contains("googleusercontent.com")) {
            return url.replace(Regex("=w\\d+-h\\d+"), "=w500-h500")
                .replace(Regex("=s\\d+"), "=s500")
        }

        if (url.contains("ytimg.com")) {
            val videoId = url.substringAfter("/vi/").substringBefore("/")
            if (videoId.isNotEmpty() && !videoId.contains("?")) {
                return "https://i.ytimg.com/vi/$videoId/hq720.jpg"
            }
        }
        return url
    }

    private fun extractVideoId(url: String): String {
        val fromQuery = url.substringAfter("v=", "").substringBefore("&")
        if (fromQuery.isNotBlank()) return fromQuery
        val fromShort = url.substringAfter("youtu.be/", "").substringBefore("?")
        if (fromShort.isNotBlank()) return fromShort
        return url.substringAfterLast("/").substringBefore("?")
    }

    private fun titleForQuery(query: String): String {
        return when {
            query.contains("chile", ignoreCase = true) -> "Exitos de Chile"
            query.contains("nuevos", ignoreCase = true) -> "Nuevos lanzamientos"
            query.contains("global", ignoreCase = true) -> "Top global"
            query.contains("reggaeton", ignoreCase = true) -> "Reggaeton"
            query.contains("pop", ignoreCase = true) -> "Pop"
            else -> query.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }
    }

}

data class SearchResultItem(
    val videoId: String,
    val title: String,
    val artistName: String,
    val thumbnailUrl: String,
    val durationSeconds: Int = 0
)

data class HomeFeedSection(
    val title: String,
    val items: List<SearchResultItem>
)
