package com.ytmusic.app.data.api

import com.ytmusic.app.data.model.*
import kotlinx.serialization.json.*

/**
 * Convierte respuestas crudas de InnerTube a modelos de datos limpios.
 */
object InnerTubeParser {

    fun parseSongsDeep(json: JsonObject): List<Song> {
        val songs = mutableListOf<Song>()

        fun visit(element: JsonElement) {
            when (element) {
                is JsonObject -> {
                    parseSongFromMusicResponsiveListItem(element)?.let { songs.add(it) }
                    parseSongFromMusicTwoRowItem(element)?.let { songs.add(it) }
                    parseSongFromPlaylistPanelVideo(element)?.let { songs.add(it) }

                    element["musicListItemRenderer"]?.jsonObject?.let { renderer ->
                        parseSongFromMusicResponsiveListItem(
                            buildJsonObject { put("musicResponsiveListItemRenderer", renderer) }
                        )?.let { songs.add(it) }
                    }

                    element.values.forEach { visit(it) }
                }
                is JsonArray -> element.forEach { visit(it) }
                else -> Unit
            }
        }

        visit(json)
        return songs
            .filter { it.videoId.isNotBlank() }
            .distinctBy { it.videoId }
    }

    fun parsePlaylistsDeep(json: JsonObject): List<Playlist> {
        val playlists = mutableListOf<Playlist>()

        fun visit(element: JsonElement) {
            when (element) {
                is JsonObject -> {
                    element["musicTwoRowItemRenderer"]?.jsonObject?.let { renderer ->
                        parsePlaylistFromTwoRow(renderer)?.let { playlists.add(it) }
                    }
                    element["musicResponsiveListItemRenderer"]?.jsonObject?.let { renderer ->
                        parsePlaylistFromResponsive(renderer)?.let { playlists.add(it) }
                    }
                    element.values.forEach { visit(it) }
                }
                is JsonArray -> element.forEach { visit(it) }
                else -> Unit
            }
        }

        visit(json)
        return playlists.distinctBy { it.id }
    }

    fun parseSongFromMusicResponsiveListItem(item: JsonObject): Song? {
        return try {
            val renderer = item["musicResponsiveListItemRenderer"]?.jsonObject ?: return null
            val flexColumns = renderer["flexColumns"]?.jsonArray ?: return null

            // Título (primera columna)
            val titleRuns = flexColumns.getOrNull(0)
                ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
                ?.jsonObject?.get("text")?.jsonObject?.get("runs")?.jsonArray
            val title = titleRuns?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: return null

            // VideoId - Búsqueda exhaustiva
            val videoId = renderer["playlistItemData"]?.jsonObject?.get("videoId")?.jsonPrimitive?.content
                ?: renderer["navigationEndpoint"]?.jsonObject?.get("watchEndpoint")?.jsonObject?.get("videoId")?.jsonPrimitive?.content
                ?: renderer["overlay"]?.jsonObject?.get("musicItemThumbnailOverlayRenderer")?.jsonObject
                    ?.get("content")?.jsonObject?.get("musicPlayButtonRenderer")?.jsonObject
                    ?.get("playNavigationEndpoint")?.jsonObject?.get("watchEndpoint")?.jsonObject?.get("videoId")?.jsonPrimitive?.content
                ?: titleRuns?.firstOrNull()?.jsonObject?.get("navigationEndpoint")?.jsonObject
                    ?.get("watchEndpoint")?.jsonObject?.get("videoId")?.jsonPrimitive?.content
                ?: return null

            // Artistas y álbum (segunda columna)
            val subtitleRuns = flexColumns.getOrNull(1)
                ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
                ?.jsonObject?.get("text")?.jsonObject?.get("runs")?.jsonArray ?: JsonArray(emptyList())

            val artists = mutableListOf<Artist>()
            var albumName: String? = null
            var albumId: String? = null
            var duration = 0

            subtitleRuns.forEach { run ->
                val text = run.jsonObject["text"]?.jsonPrimitive?.content ?: return@forEach
                val nav = run.jsonObject["navigationEndpoint"]?.jsonObject
                when {
                    nav?.get("browseEndpoint")?.jsonObject?.get("browseEndpointContextSupportedConfigs")
                        ?.jsonObject?.get("browseEndpointContextMusicConfig")?.jsonObject
                        ?.get("pageType")?.jsonPrimitive?.content == "MUSIC_PAGE_TYPE_ARTIST" -> {
                        val id = nav["browseEndpoint"]?.jsonObject?.get("browseId")?.jsonPrimitive?.content
                        artists.add(Artist(id = id, name = text))
                    }
                    nav?.get("browseEndpoint")?.jsonObject?.get("browseEndpointContextSupportedConfigs")
                        ?.jsonObject?.get("browseEndpointContextMusicConfig")?.jsonObject
                        ?.get("pageType")?.jsonPrimitive?.content == "MUSIC_PAGE_TYPE_ALBUM" -> {
                        albumName = text
                        albumId = nav["browseEndpoint"]?.jsonObject?.get("browseId")?.jsonPrimitive?.content
                    }
                    text.matches(Regex("\\d+:\\d+")) -> {
                        val parts = text.split(":")
                        duration = parts[0].toIntOrNull()?.times(60)?.plus(parts[1].toIntOrNull() ?: 0) ?: 0
                    }
                }
            }

            // Thumbnails
            val thumbnails = parseThumbnails(renderer["thumbnail"])

            Song(
                videoId = videoId,
                title = title,
                artists = artists.ifEmpty { listOf(Artist(name = "Artista desconocido")) },
                album = albumName?.let { Album(id = albumId, name = it) },
                thumbnails = thumbnails,
                durationSeconds = duration
            )
        } catch (e: Exception) { null }
    }

    fun parseSearchResults(json: JsonObject): SearchResults {
        val songs = mutableListOf<Song>()
        val albums = mutableListOf<Album>()
        val artists = mutableListOf<Artist>()
        val playlists = mutableListOf<Playlist>()

        try {
            val contents = json["contents"]?.jsonObject
                ?.get("tabbedSearchResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("tabRenderer")?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("sectionListRenderer")?.jsonObject
                ?.get("contents")?.jsonArray ?: return SearchResults()

            contents.forEach { section ->
                val items = section.jsonObject
                    .get("musicShelfRenderer")?.jsonObject
                    ?.get("contents")?.jsonArray ?: return@forEach

                items.forEach { item ->
                    parseSongFromMusicResponsiveListItem(item.jsonObject)?.let { songs.add(it) }
                }
            }
        } catch (e: Exception) { /* log */ }

        return SearchResults(songs = songs, albums = albums, artists = artists, playlists = playlists)
    }

    fun parseHomeSections(json: JsonObject): List<HomeSection> {
        val sections = mutableListOf<HomeSection>()
        
        fun findSections(element: JsonElement) {
            when (element) {
                is JsonObject -> {
                    // Buscar carruseles
                    element["musicCarouselShelfRenderer"]?.jsonObject?.let { carousel ->
                        val title = (carousel["header"]?.jsonObject
                            ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject ?: carousel["header"]?.jsonObject)
                            ?.get("title")?.jsonObject
                            ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("text")?.jsonPrimitive?.content ?: "Recomendado"

                        val items = carousel["contents"]?.jsonArray
                        val songs = mutableListOf<Song>()
                        items?.forEach { item ->
                            parseSongFromMusicTwoRowItem(item.jsonObject)?.let { songs.add(it) }
                            parseSongFromMusicResponsiveListItem(item.jsonObject)?.let { songs.add(it) }
                            // Soporte para musicListItemRenderer
                            item.jsonObject["musicListItemRenderer"]?.jsonObject?.let { 
                                parseSongFromMusicResponsiveListItem(buildJsonObject { put("musicResponsiveListItemRenderer", it) })?.let { songs.add(it) }
                            }
                        }
                        if (songs.isNotEmpty()) {
                            sections.add(HomeSection(title, songs.distinctBy { it.videoId }))
                        }
                    }

                    // Buscar estantes (shelves)
                    element["musicShelfRenderer"]?.jsonObject?.let { shelf ->
                        val title = shelf["title"]?.jsonObject?.get("runs")?.jsonArray
                            ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: "Sugerencias"
                        val items = shelf["contents"]?.jsonArray
                        val songs = mutableListOf<Song>()
                        items?.forEach { item ->
                            parseSongFromMusicResponsiveListItem(item.jsonObject)?.let { songs.add(it) }
                            // Soporte para musicListItemRenderer
                            item.jsonObject["musicListItemRenderer"]?.jsonObject?.let { 
                                parseSongFromMusicResponsiveListItem(buildJsonObject { put("musicResponsiveListItemRenderer", it) })?.let { songs.add(it) }
                            }
                        }
                        if (songs.isNotEmpty()) {
                            sections.add(HomeSection(title, songs.distinctBy { it.videoId }))
                        }
                    }

                    // Seguir buscando en el resto de propiedades
                    element.values.forEach { findSections(it) }
                }
                is JsonArray -> {
                    element.forEach { findSections(it) }
                }
                else -> {}
            }
        }

        try {
            findSections(json)
        } catch (e: Exception) { 
            android.util.Log.e("InnerTubeParser", "Error parsing home sections: \${e.message}", e)
        }
        
        return sections.distinctBy { it.title }
    }

    fun parseSongFromMusicTwoRowItem(item: JsonObject): Song? {
        return try {
            val renderer = item["musicTwoRowItemRenderer"]?.jsonObject ?: return null
            val title = renderer["title"]?.jsonObject?.get("runs")?.jsonArray
                ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: return null
            val videoId = renderer["navigationEndpoint"]?.jsonObject
                ?.get("watchEndpoint")?.jsonObject
                ?.get("videoId")?.jsonPrimitive?.content ?: return null
            val subtitle = renderer["subtitle"]?.jsonObject?.get("runs")?.jsonArray
            val artistName = subtitle?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: ""
            val thumbnails = parseThumbnails(renderer["thumbnailRenderer"]?.jsonObject?.get("musicThumbnailRenderer"))
            Song(
                videoId = videoId,
                title = title,
                artists = listOf(Artist(name = artistName)),
                thumbnails = thumbnails
            )
        } catch (e: Exception) { null }
    }

    private fun parseSongFromPlaylistPanelVideo(item: JsonObject): Song? {
        return try {
            val renderer = item["playlistPanelVideoRenderer"]?.jsonObject ?: return null
            val videoId = renderer["videoId"]?.jsonPrimitive?.content ?: return null
            val title = firstRunText(renderer["title"]) ?: return null
            val artistName = firstRunText(renderer["longBylineText"])
                ?: firstRunText(renderer["shortBylineText"])
                ?: ""
            val duration = renderer["lengthText"]?.jsonObject
                ?.get("runs")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull
                ?.let { parseDurationSeconds(it) } ?: 0
            val thumbs = parseThumbnails(renderer["thumbnail"])
            Song(
                videoId = videoId,
                title = title,
                artists = listOf(Artist(name = artistName)),
                thumbnails = thumbs,
                durationSeconds = duration
            )
        } catch (e: Exception) { null }
    }

    private fun parsePlaylistFromTwoRow(renderer: JsonObject): Playlist? {
        return try {
            val browseId = renderer["navigationEndpoint"]?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull
                ?: return null

            if (!looksLikePlaylistId(browseId)) return null

            val title = firstRunText(renderer["title"]) ?: return null
            val subtitle = firstRunText(renderer["subtitle"])
            val thumbnails = parseThumbnails(renderer["thumbnailRenderer"]?.jsonObject?.get("musicThumbnailRenderer"))
            Playlist(
                id = browseId,
                title = title,
                author = subtitle,
                thumbnails = thumbnails
            )
        } catch (e: Exception) { null }
    }

    private fun parsePlaylistFromResponsive(renderer: JsonObject): Playlist? {
        return try {
            val titleRuns = renderer["flexColumns"]?.jsonArray
                ?.getOrNull(0)?.jsonObject
                ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                ?.get("text")?.jsonObject
                ?.get("runs")?.jsonArray
            val firstRun = titleRuns?.firstOrNull()?.jsonObject ?: return null
            val browseId = firstRun["navigationEndpoint"]?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull
                ?: renderer["navigationEndpoint"]?.jsonObject
                    ?.get("browseEndpoint")?.jsonObject
                    ?.get("browseId")?.jsonPrimitive?.contentOrNull
                ?: return null

            if (!looksLikePlaylistId(browseId)) return null

            val title = firstRun["text"]?.jsonPrimitive?.contentOrNull ?: return null
            val subtitle = renderer["flexColumns"]?.jsonArray
                ?.getOrNull(1)?.jsonObject
                ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                ?.get("text")?.let { firstRunText(it) }
            val thumbnails = parseThumbnails(renderer["thumbnail"])
            Playlist(
                id = browseId,
                title = title,
                author = subtitle,
                thumbnails = thumbnails
            )
        } catch (e: Exception) { null }
    }

    fun parseStreamUrl(json: JsonObject): String? {
        return try {
            val streamingData = json["streamingData"]?.jsonObject ?: return null
            val formats = streamingData["adaptiveFormats"]?.jsonArray ?: return null
            
            // Buscar primero formatos que tengan URL y sean de audio
            val audioFormats = formats.filter { fmt ->
                val mimeType = fmt.jsonObject["mimeType"]?.jsonPrimitive?.content ?: ""
                mimeType.startsWith("audio/")
            }

            // Intentar obtener el de mejor calidad con URL directa
            val bestUrl = audioFormats.filter { it.jsonObject.containsKey("url") }
                .maxByOrNull { it.jsonObject["bitrate"]?.jsonPrimitive?.intOrNull ?: 0 }
                ?.jsonObject?.get("url")?.jsonPrimitive?.content

            if (bestUrl != null) return bestUrl

            // Si no hay URL directa, puede estar cifrado en signatureCipher (esto requiere más lógica)
            // Por ahora intentamos buscar en 'formats' normales si adaptive falló
            val commonFormats = streamingData["formats"]?.jsonArray ?: JsonArray(emptyList())
            commonFormats.firstOrNull { it.jsonObject.containsKey("url") }
                ?.jsonObject?.get("url")?.jsonPrimitive?.content
        } catch (e: Exception) { null }
    }

    fun parseAudioStreamCandidates(json: JsonObject): List<AudioStreamCandidate> {
        return parsePlayableStreamCandidates(json).filter { it.isAudioOnly }
    }

    fun parsePlayableStreamCandidates(json: JsonObject): List<AudioStreamCandidate> {
        return try {
            val streamingData = json["streamingData"]?.jsonObject ?: return emptyList()
            val adaptiveFormats = streamingData["adaptiveFormats"]?.jsonArray ?: JsonArray(emptyList())
            val commonFormats = streamingData["formats"]?.jsonArray ?: JsonArray(emptyList())

            fun parseFormat(fmt: JsonElement, fromCommonFormats: Boolean): AudioStreamCandidate? {
                val obj = fmt.jsonObject
                val mimeType = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val audioOnly = mimeType.startsWith("audio/")
                val muxedVideo = mimeType.startsWith("video/") &&
                    (fromCommonFormats || obj["audioQuality"] != null)
                if ((!audioOnly && !muxedVideo) || !url.startsWith("http")) return null
                return AudioStreamCandidate(
                    url = url,
                    bitrate = obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 0,
                    contentLength = obj["contentLength"]?.jsonPrimitive?.longOrNull ?: 0L,
                    mimeType = mimeType,
                    isAudioOnly = audioOnly,
                    qualityLabel = obj["qualityLabel"]?.jsonPrimitive?.contentOrNull.orEmpty()
                )
            }

            (adaptiveFormats.mapNotNull { parseFormat(it, fromCommonFormats = false) } +
                commonFormats.mapNotNull { parseFormat(it, fromCommonFormats = true) })
                .distinctBy { it.url }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun parseHlsManifestUrl(json: JsonObject): String? {
        return try {
            json["streamingData"]?.jsonObject
                ?.get("hlsManifestUrl")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.startsWith("http") }
        } catch (e: Exception) {
            null
        }
    }

    fun parseLyrics(json: JsonObject): LyricsInfo? {
        return try {
            val lyricsText = json["contents"]?.jsonObject
                ?.get("sectionListRenderer")?.jsonObject
                ?.get("contents")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("musicDescriptionShelfRenderer")?.jsonObject
                ?.get("description")?.jsonObject
                ?.get("runs")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content ?: return null

            LyricsUtils.fromPlain(lyricsText, source = "YouTube")
        } catch (e: Exception) { null }
    }

    fun findLyricsBrowseId(json: JsonObject): String? {
        fun visit(element: JsonElement): String? {
            return when (element) {
                is JsonObject -> {
                    val browse = element["browseEndpoint"]?.jsonObject
                    val pageType = browse
                        ?.get("browseEndpointContextSupportedConfigs")?.jsonObject
                        ?.get("browseEndpointContextMusicConfig")?.jsonObject
                        ?.get("pageType")?.jsonPrimitive?.contentOrNull
                    val browseId = browse?.get("browseId")?.jsonPrimitive?.contentOrNull

                    if (
                        !browseId.isNullOrBlank() &&
                        (pageType == "MUSIC_PAGE_TYPE_TRACK_LYRICS" ||
                            browseId.startsWith("MPLYt_", ignoreCase = true) ||
                            browseId.contains("lyrics", ignoreCase = true))
                    ) {
                        return browseId
                    }

                    element.values.firstNotNullOfOrNull { visit(it) }
                }
                is JsonArray -> element.firstNotNullOfOrNull { visit(it) }
                else -> null
            }
        }

        return visit(json)
    }

    private fun parseThumbnails(node: JsonElement?): List<Thumbnail> {
        return try {
            val thumbs = node?.jsonObject?.get("thumbnail")?.jsonObject
                ?.get("thumbnails")?.jsonArray
                ?: node?.jsonObject?.get("thumbnails")?.jsonArray
                ?: return emptyList()
            thumbs.map { t ->
                var url = t.jsonObject["url"]?.jsonPrimitive?.content ?: ""
                if (url.startsWith("//")) {
                    url = "https:$url"
                } else if (url.startsWith("/")) {
                    url = "https://www.youtube.com$url"
                }
                Thumbnail(
                    url = url,
                    width = t.jsonObject["width"]?.jsonPrimitive?.intOrNull ?: 0,
                    height = t.jsonObject["height"]?.jsonPrimitive?.intOrNull ?: 0
                )
            }
        } catch (e: Exception) { emptyList() }
    }

    fun parseNextSongs(json: JsonObject): List<Song> {
        val songs = mutableListOf<Song>()
        try {
            val contents = json["contents"]?.jsonObject
                ?.get("singleColumnMusicWatchNextResultsRenderer")?.jsonObject
                ?.get("tabbedRenderer")?.jsonObject
                ?.get("watchNextTabbedResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("tabRenderer")?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("musicQueueRenderer")?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("playlistPanelRenderer")?.jsonObject
                ?.get("contents")?.jsonArray ?: return songs

            contents.forEach { item ->
                val renderer = item.jsonObject["playlistPanelVideoRenderer"]?.jsonObject ?: return@forEach
                val videoId = renderer["videoId"]?.jsonPrimitive?.content ?: return@forEach
                val title = renderer["title"]?.jsonObject?.get("runs")?.jsonArray
                    ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: return@forEach
                val longBylineText = renderer["longBylineText"]?.jsonObject?.get("runs")?.jsonArray
                val artistName = longBylineText?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: ""
                val thumbs = parseThumbnails(renderer["thumbnail"])
                songs.add(Song(videoId = videoId, title = title, artists = listOf(Artist(name = artistName)), thumbnails = thumbs))
            }
        } catch (e: Exception) { /* ignore */ }
        return songs
    }

    private fun firstRunText(node: JsonElement?): String? {
        return try {
            node?.jsonObject
                ?.get("runs")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull
        } catch (e: Exception) {
            null
        }
    }

    private fun parseDurationSeconds(text: String): Int {
        val parts = text.split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }

    private fun looksLikePlaylistId(id: String): Boolean {
        return id.startsWith("VL") ||
            id.startsWith("PL") ||
            id.startsWith("RD") ||
            id == "FEmusic_liked_videos"
    }

    fun parseAlbumFromTwoRow(item: JsonObject): Album? {
        return try {
            val renderer = item["musicTwoRowItemRenderer"]?.jsonObject ?: return null
            val title = renderer["title"]?.jsonObject?.get("runs")?.jsonArray
                ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: return null
            val browseId = renderer["navigationEndpoint"]?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull ?: return null
            val subtitle = renderer["subtitle"]?.jsonObject?.get("runs")?.jsonArray
            val year = subtitle?.lastOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            val thumbnails = parseThumbnails(renderer["thumbnailRenderer"]?.jsonObject?.get("musicThumbnailRenderer"))
            Album(
                id = browseId,
                name = title,
                year = year,
                thumbnails = thumbnails
            )
        } catch (e: Exception) { null }
    }

    fun parseArtistFromTwoRow(item: JsonObject): Artist? {
        return try {
            val renderer = item["musicTwoRowItemRenderer"]?.jsonObject ?: return null
            val title = renderer["title"]?.jsonObject?.get("runs")?.jsonArray
                ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: return null
            val browseId = renderer["navigationEndpoint"]?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull ?: return null
            val thumbnails = parseThumbnails(renderer["thumbnailRenderer"]?.jsonObject?.get("musicThumbnailRenderer"))
            Artist(
                id = browseId,
                name = title,
                thumbnails = thumbnails
            )
        } catch (e: Exception) { null }
    }

    fun findArtistBrowseId(json: JsonElement, artistName: String): String? {
        fun visit(element: JsonElement): String? {
            when (element) {
                is JsonObject -> {
                    val browse = element["browseEndpoint"]?.jsonObject
                    val pageType = browse
                        ?.get("browseEndpointContextSupportedConfigs")?.jsonObject
                        ?.get("browseEndpointContextMusicConfig")?.jsonObject
                        ?.get("pageType")?.jsonPrimitive?.contentOrNull
                    val browseId = browse?.get("browseId")?.jsonPrimitive?.contentOrNull

                    if (!browseId.isNullOrBlank() && pageType == "MUSIC_PAGE_TYPE_ARTIST") {
                        return browseId
                    }
                    element.values.forEach { child ->
                        visit(child)?.let { return it }
                    }
                }
                is JsonArray -> {
                    element.forEach { child ->
                        visit(child)?.let { return it }
                    }
                }
                else -> {}
            }
            return null
        }
        return visit(json)
    }

    fun parseArtistDetails(json: JsonObject, artistId: String): ArtistDetails {
        var artistName = "Artista"
        var thumbnailUrl = ""
        var bannerUrl = ""
        var description: String? = null

        try {
            val header = json["header"]?.jsonObject
            val immersiveHeader = header?.get("musicImmersiveHeaderRenderer")?.jsonObject
                ?: header?.get("musicVisualHeaderRenderer")?.jsonObject
            
            if (immersiveHeader != null) {
                artistName = immersiveHeader["title"]?.jsonObject?.get("runs")?.jsonArray
                    ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content ?: artistName
                
                val thumbs = parseThumbnails(immersiveHeader["thumbnail"] ?: immersiveHeader["background"])
                thumbnailUrl = thumbs.maxByOrNull { it.width * it.height }?.url ?: ""
                bannerUrl = immersiveHeader["banner"]?.jsonObject?.get("thumbnails")?.jsonArray
                    ?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content ?: thumbnailUrl
            }
        } catch (e: Exception) {
            android.util.Log.e("InnerTubeParser", "Error parsing artist header", e)
        }

        val topSongs = mutableListOf<Song>()
        val albums = mutableListOf<Album>()
        val singles = mutableListOf<Album>()
        val similarArtists = mutableListOf<Artist>()

        fun visit(element: JsonElement) {
            when (element) {
                is JsonObject -> {
                    val title = (element["header"]?.jsonObject?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject 
                        ?: element["header"]?.jsonObject)
                        ?.get("title")?.jsonObject?.get("runs")?.jsonArray
                        ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull

                    val contents = element["contents"]?.jsonArray
                    if (title != null && contents != null) {
                        val lowerTitle = title.lowercase()
                        when {
                            lowerTitle.contains("canciones") || lowerTitle.contains("songs") || lowerTitle.contains("populares") -> {
                                contents.forEach { item ->
                                    parseSongFromMusicResponsiveListItem(item.jsonObject)?.let { topSongs.add(it) }
                                    parseSongFromMusicTwoRowItem(item.jsonObject)?.let { topSongs.add(it) }
                                    item.jsonObject["musicListItemRenderer"]?.jsonObject?.let {
                                        parseSongFromMusicResponsiveListItem(buildJsonObject { put("musicResponsiveListItemRenderer", it) })?.let { topSongs.add(it) }
                                    }
                                }
                            }
                            lowerTitle.contains("álbumes") || lowerTitle.contains("albums") -> {
                                contents.forEach { item ->
                                    parseAlbumFromTwoRow(item.jsonObject)?.let { albums.add(it) }
                                }
                            }
                            lowerTitle.contains("sencillos") || lowerTitle.contains("singles") || lowerTitle.contains("ep") -> {
                                contents.forEach { item ->
                                    parseAlbumFromTwoRow(item.jsonObject)?.let { singles.add(it) }
                                }
                            }
                            lowerTitle.contains("similares") || lowerTitle.contains("similar") || lowerTitle.contains("fans") || lowerTitle.contains("escuchan") -> {
                                contents.forEach { item ->
                                    parseArtistFromTwoRow(item.jsonObject)?.let { similarArtists.add(it) }
                                    val renderer = item.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject
                                    if (renderer != null) {
                                        val artistTitle = renderer["flexColumns"]?.jsonArray?.firstOrNull()?.jsonObject
                                            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                                            ?.get("text")?.let { firstRunText(it) } ?: ""
                                        val artistBrowseId = renderer["navigationEndpoint"]?.jsonObject
                                            ?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull
                                        val thumbs = parseThumbnails(renderer["thumbnail"])
                                        if (artistBrowseId != null && artistTitle.isNotEmpty()) {
                                            similarArtists.add(Artist(id = artistBrowseId, name = artistTitle, thumbnails = thumbs))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    element["musicDescriptionShelfRenderer"]?.jsonObject?.let { descShelf ->
                        description = descShelf["description"]?.jsonObject?.get("runs")?.jsonArray
                            ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                    }

                    element.values.forEach { visit(it) }
                }
                is JsonArray -> element.forEach { visit(it) }
                else -> {}
            }
        }

        try {
            visit(json)
        } catch (e: Exception) {
            android.util.Log.e("InnerTubeParser", "Error visiting artist browse response", e)
        }

        if (artistName == "Artista" && topSongs.isNotEmpty()) {
            artistName = topSongs.first().artists.firstOrNull()?.name ?: artistName
            thumbnailUrl = thumbnailUrl.ifEmpty { topSongs.first().thumbnailUrl }
        }

        return ArtistDetails(
            id = artistId,
            name = artistName,
            thumbnailUrl = thumbnailUrl.ifEmpty { bannerUrl },
            bannerUrl = bannerUrl.ifEmpty { thumbnailUrl },
            description = description,
            topSongs = topSongs.distinctBy { it.videoId },
            albums = albums.distinctBy { it.id },
            singles = singles.distinctBy { it.id },
            similarArtists = similarArtists.distinctBy { it.id }
        )
    }
}

data class AudioStreamCandidate(
    val url: String,
    val bitrate: Int,
    val contentLength: Long,
    val mimeType: String,
    val isAudioOnly: Boolean = true,
    val qualityLabel: String = ""
)
