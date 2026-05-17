package com.ytmusic.app.ui.screens.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.ytmusic.app.data.model.DownloadStatus
import com.ytmusic.app.data.model.LikeStatus
import com.ytmusic.app.data.model.LyricsInfo
import com.ytmusic.app.data.model.PlaybackRepeatMode
import com.ytmusic.app.data.model.PlaybackSnapshot
import com.ytmusic.app.data.model.Result
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.data.model.StreamResolvePolicy
import com.ytmusic.app.data.repository.MusicRepository
import com.ytmusic.app.service.MusicPlaybackService
import com.ytmusic.app.utils.DownloadManagerHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val currentSong: Song? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isLiked: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadVideoId: String? = null,
    val downloadStatus: DownloadStatus = DownloadStatus.Idle,
    val lyrics: LyricsInfo? = null,
    val queue: List<Song> = emptyList(),
    val isBuffering: Boolean = false,
    val playbackError: String? = null,
    val downloadProgress: Int? = null,
    val downloadError: String? = null
) {
    val positionFormatted: String
        get() {
            val s = positionMs / 1000
            return "%d:%02d".format(s / 60, s % 60)
        }

    val durationFormatted: String
        get() {
            val s = if (durationMs > 0L) {
                durationMs / 1000
            } else {
                currentSong?.durationSeconds?.toLong() ?: 0L
            }
            return "%d:%02d".format(s / 60, s % 60)
        }
}

class PlayerViewModel(
    private val repository: MusicRepository,
    private val downloadHelper: DownloadManagerHelper,
    private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var player: Player? = null
    private var progressJob: Job? = null
    private var playJob: Job? = null
    private var queueJob: Job? = null
    private var lyricsJob: Job? = null
    private var playRequestId: Long = 0L
    private var streamRetryVideoId: String? = null
    private var lastSnapshotWriteMs: Long = 0L
    private var lastQueueSeedVideoId: String? = null

    init {
        connectToPlayer()
    }

    private fun connectToPlayer() {
        val sessionToken = SessionToken(
            context,
            ComponentName(context, MusicPlaybackService::class.java)
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener({
            player = future.get()
            setupPlayerListener()
            restoreFromActivePlayerOrSnapshot()
        }, MoreExecutors.directExecutor())
    }

    private fun setupPlayerListener() {
        val p = player ?: return
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                _uiState.update {
                    it.copy(
                        isBuffering = state == Player.STATE_BUFFERING,
                        durationMs = playerDurationMs().takeIf { value -> value > 0L } ?: it.durationMs
                    )
                }
                if (state == Player.STATE_ENDED) {
                    skipNext()
                }
                persistSnapshot(force = state == Player.STATE_READY || state == Player.STATE_ENDED)
            }

            override fun onPlayerError(error: PlaybackException) {
                val current = _uiState.value.currentSong
                if (current != null && streamRetryVideoId != current.videoId && isRecoverableStreamError(error)) {
                    streamRetryVideoId = current.videoId
                    retryCurrentSong(current, _uiState.value.positionMs)
                } else {
                    _uiState.update { it.copy(isBuffering = false, playbackError = error.message) }
                    persistSnapshot(force = true)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _uiState.update { it.copy(isPlaying = isPlaying) }
                if (isPlaying) startProgressUpdates() else progressJob?.cancel()
                persistSnapshot(force = true)
            }

            override fun onShuffleModeEnabledChanged(enabled: Boolean) {
                _uiState.update { it.copy(isShuffled = enabled) }
                persistSnapshot(force = true)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _uiState.update { it.copy(repeatMode = repeatMode.toUiRepeatMode()) }
                persistSnapshot(force = true)
            }
        })
    }

    private fun restoreFromActivePlayerOrSnapshot() {
        viewModelScope.launch {
            val p = player ?: return@launch
            val snapshot = repository.playbackSnapshotOnce()

            if (p.mediaItemCount > 0 && snapshot?.currentSong != null) {
                val duration = playerDurationMs().takeIf { it > 0L } ?: snapshot.durationMs
                _uiState.update {
                    it.copy(
                        currentSong = snapshot.currentSong,
                        queue = snapshot.queue,
                        isPlaying = p.isPlaying,
                        progress = progressFor(p.currentPosition, duration),
                        positionMs = p.currentPosition.coerceAtLeast(snapshot.positionMs),
                        durationMs = duration,
                        isShuffled = p.shuffleModeEnabled,
                        repeatMode = p.repeatMode.toUiRepeatMode(),
                        isLiked = snapshot.currentSong.likeStatus == LikeStatus.LIKE,
                        isBuffering = p.playbackState == Player.STATE_BUFFERING,
                        playbackError = null
                    )
                }
                loadLyrics(snapshot.currentSong, playRequestId)
                if (p.isPlaying) startProgressUpdates()
                return@launch
            }

            val restored = snapshot?.takeIf { it.currentSong != null } ?: return@launch
            val song = restored.currentSong ?: return@launch
            playRequestId += 1L
            val requestId = playRequestId
            _uiState.update {
                it.copy(
                    currentSong = song,
                    queue = restored.queue,
                    isPlaying = false,
                    progress = progressFor(restored.positionMs, restored.durationMs),
                    positionMs = restored.positionMs,
                    durationMs = restored.durationMs,
                    isShuffled = restored.shuffle,
                    repeatMode = restored.repeatMode.toUiRepeatMode(),
                    isLiked = song.likeStatus == LikeStatus.LIKE,
                    isBuffering = restored.wasPlaying,
                    playbackError = null
                )
            }
            p.shuffleModeEnabled = restored.shuffle
            p.repeatMode = restored.repeatMode.toPlayerRepeatMode()
            prepareRestoredSong(restored, requestId)
        }
    }

    fun playSong(song: Song) {
        playRequestId += 1L
        val requestId = playRequestId
        playJob?.cancel()
        queueJob?.cancel()
        lyricsJob?.cancel()
        progressJob?.cancel()
        streamRetryVideoId = null
        player?.pause()
        player?.stop()
        player?.clearMediaItems()

        playJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    currentSong = song,
                    isPlaying = false,
                    isBuffering = true,
                    isLiked = song.likeStatus == LikeStatus.LIKE,
                    lyrics = null,
                    playbackError = null,
                    progress = 0f,
                    positionMs = 0L,
                    durationMs = song.durationSeconds * 1_000L
                )
            }
            persistSnapshot(force = true)
            repository.addToHistory(song)

            when (val result = repository.getStreamUrl(song.videoId)) {
                is Result.Success -> {
                    if (requestId != playRequestId) return@launch
                    player?.setMediaItem(mediaItemFor(song, result.data))
                    player?.prepare()
                    player?.play()
                    persistSnapshot(force = true)
                    loadQueue(song.videoId, requestId)
                    loadLyrics(song, requestId)
                }
                is Result.Error -> {
                    if (requestId == playRequestId) {
                        _uiState.update { it.copy(isBuffering = false, playbackError = result.message) }
                        persistSnapshot(force = true)
                    }
                }
                else -> Unit
            }
        }
    }

    private fun prepareRestoredSong(snapshot: PlaybackSnapshot, requestId: Long) {
        val song = snapshot.currentSong ?: return
        playJob?.cancel()
        playJob = viewModelScope.launch {
            when (val result = repository.getStreamUrl(song.videoId)) {
                is Result.Success -> {
                    if (requestId != playRequestId) return@launch
                    player?.setMediaItem(mediaItemFor(song, result.data))
                    player?.prepare()
                    if (snapshot.positionMs > 0L) player?.seekTo(snapshot.positionMs)
                    if (snapshot.wasPlaying) player?.play() else player?.pause()
                    _uiState.update { it.copy(isBuffering = false, playbackError = null) }
                    if (snapshot.queue.isEmpty()) {
                        loadQueue(song.videoId, requestId)
                    } else {
                        repository.prefetchStreamUrls(snapshot.queue, limit = 2)
                    }
                    loadLyrics(song, requestId)
                    persistSnapshot(force = true)
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isBuffering = false, playbackError = result.message) }
                    persistSnapshot(force = true)
                }
                else -> Unit
            }
        }
    }

    private fun retryCurrentSong(song: Song, positionMs: Long) {
        playJob?.cancel()
        playJob = viewModelScope.launch {
            _uiState.update { it.copy(isBuffering = true, playbackError = null) }
            repository.invalidateStreamUrl(song.videoId)
            when (val result = repository.getStreamUrl(song.videoId, StreamResolvePolicy.ForceRefresh)) {
                is Result.Success -> {
                    player?.setMediaItem(mediaItemFor(song, result.data))
                    player?.prepare()
                    player?.seekTo(positionMs)
                    player?.play()
                    _uiState.update { it.copy(isBuffering = false, playbackError = null) }
                    persistSnapshot(force = true)
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isBuffering = false, playbackError = result.message) }
                    persistSnapshot(force = true)
                }
                else -> Unit
            }
        }
    }

    private fun mediaItemFor(song: Song, uri: String): MediaItem {
        return MediaItem.Builder()
            .setUri(uri)
            .setMediaId(song.videoId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artistsText)
                    .setArtworkUri(android.net.Uri.parse(song.thumbnailUrl))
                    .build()
            )
            .build()
    }

    fun toggleFavorite() {
        val current = _uiState.value.currentSong ?: return
        viewModelScope.launch {
            val isNowFav = repository.toggleFavorite(current)
            val newStatus = if (isNowFav) LikeStatus.LIKE else LikeStatus.INDIFFERENT
            _uiState.update {
                it.copy(
                    currentSong = current.copy(likeStatus = newStatus),
                    isLiked = isNowFav
                )
            }
            persistSnapshot(force = true)
        }
    }

    fun toggleDownload() {
        val current = _uiState.value.currentSong ?: return
        viewModelScope.launch {
            if (current.isDownloaded) {
                downloadHelper.removeDownload(current)
                _uiState.update {
                    val updatedSong = if (it.currentSong?.videoId == current.videoId) {
                        current.copy(isDownloaded = false, localPath = null)
                    } else {
                        it.currentSong
                    }
                    it.copy(
                        currentSong = updatedSong,
                        isDownloading = false,
                        downloadVideoId = null,
                        downloadStatus = DownloadStatus.Idle,
                        downloadProgress = null,
                        downloadError = null
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isDownloading = true,
                        downloadVideoId = current.videoId,
                        downloadStatus = DownloadStatus.Running(null),
                        downloadProgress = null,
                        downloadError = null
                    )
                }
                val downloaded = downloadHelper.downloadSong(current) { progress ->
                    _uiState.update { state ->
                        if (state.downloadVideoId == current.videoId) {
                            state.copy(
                                downloadProgress = progress,
                                downloadStatus = DownloadStatus.Running(progress)
                            )
                        } else {
                            state
                        }
                    }
                }
                _uiState.update {
                    val updatedSong = if (it.currentSong?.videoId == current.videoId) {
                        current.copy(isDownloaded = downloaded)
                    } else {
                        it.currentSong
                    }
                    it.copy(
                        isDownloading = false,
                        downloadVideoId = null,
                        currentSong = updatedSong,
                        downloadStatus = if (downloaded) {
                            DownloadStatus.Completed(updatedSong?.localPath.orEmpty())
                        } else {
                            DownloadStatus.Failed("No se pudo descargar esta cancion")
                        },
                        downloadProgress = null,
                        downloadError = if (downloaded) null else "No se pudo descargar esta cancion"
                    )
                }
            }
            persistSnapshot(force = true)
        }
    }

    private fun loadQueue(videoId: String, requestId: Long) {
        queueJob = viewModelScope.launch {
            when (val result = repository.getRelatedSongs(videoId)) {
                is Result.Success -> {
                    if (requestId != playRequestId) return@launch
                    val existing = _uiState.value.queue
                    val queue = (existing + result.data)
                        .filter { it.videoId != videoId && it.videoId != _uiState.value.currentSong?.videoId }
                        .distinctBy { it.videoId }
                    lastQueueSeedVideoId = videoId
                    _uiState.update { it.copy(queue = queue) }
                    repository.prefetchStreamUrls(queue, limit = 2)
                    persistSnapshot(force = true)
                }
                else -> Unit
            }
        }
    }

    private fun loadLyrics(song: Song, requestId: Long) {
        lyricsJob = viewModelScope.launch {
            val durationMs = _uiState.value.durationMs.takeIf { it > 0L } ?: song.durationSeconds * 1_000L
            when (val result = repository.getLyrics(song, durationMs)) {
                is Result.Success -> {
                    if (requestId == playRequestId) {
                        _uiState.update { it.copy(lyrics = result.data) }
                    }
                }
                else -> Unit
            }
        }
    }

    fun togglePlayPause() {
        val p = player ?: return
        if (p.isPlaying) p.pause() else p.play()
        persistSnapshot(force = true)
    }

    fun skipNext() {
        if (_uiState.value.queue.size < 4) {
            val seed = _uiState.value.queue.lastOrNull()?.videoId ?: _uiState.value.currentSong?.videoId
            if (seed != null && seed != lastQueueSeedVideoId) {
                loadQueue(seed, playRequestId)
            }
        }
        val nextSong = _uiState.value.queue.firstOrNull() ?: return
        _uiState.update { it.copy(queue = it.queue.drop(1)) }
        persistSnapshot(force = true)
        playSong(nextSong)
    }

    fun skipPrevious() {
        val p = player ?: return
        p.seekTo(0)
        _uiState.update { it.copy(positionMs = 0L, progress = 0f) }
        persistSnapshot(force = true)
    }

    fun seekTo(fraction: Float) {
        val duration = playerDurationMs()
        if (duration <= 0L) return
        val position = (duration * fraction).toLong().coerceAtLeast(0L)
        player?.seekTo(position)
        _uiState.update { it.copy(positionMs = position, progress = progressFor(position, duration)) }
        persistSnapshot(force = true)
    }

    fun seekToPosition(positionMs: Long) {
        val duration = playerDurationMs().takeIf { it > 0L } ?: _uiState.value.durationMs
        val position = positionMs.coerceAtLeast(0L)
        player?.seekTo(position)
        _uiState.update { it.copy(positionMs = position, progress = progressFor(position, duration)) }
        persistSnapshot(force = true)
    }

    fun toggleShuffle() {
        val p = player ?: return
        p.shuffleModeEnabled = !p.shuffleModeEnabled
    }

    fun toggleRepeat() {
        val p = player ?: return
        p.repeatMode = when (p.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun downloadSong(song: Song) {
        if (_uiState.value.currentSong?.videoId == song.videoId) {
            toggleDownload()
        }
    }

    fun openCastSettings() {
        val castIntent = Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(castIntent) }
            .onFailure {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
    }

    fun playFromQueue(index: Int) {
        val song = _uiState.value.queue.getOrNull(index) ?: return
        if (_uiState.value.queue.size - index < 4) {
            val seed = _uiState.value.queue.lastOrNull()?.videoId ?: song.videoId
            if (seed != lastQueueSeedVideoId) {
                loadQueue(seed, playRequestId)
            }
        }
        _uiState.update { it.copy(queue = it.queue.drop(index + 1)) }
        persistSnapshot(force = true)
        playSong(song)
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                val p = player ?: break
                val duration = playerDurationMs()
                val position = p.currentPosition
                if (duration > 0L) {
                    _uiState.update {
                        it.copy(
                            progress = progressFor(position, duration),
                            positionMs = position,
                            durationMs = duration
                        )
                    }
                    persistSnapshot(force = false)
                }
                delay(500)
            }
        }
    }

    private fun persistSnapshot(force: Boolean) {
        val song = _uiState.value.currentSong ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastSnapshotWriteMs < 2_000L) return
        lastSnapshotWriteMs = now
        val state = _uiState.value
        val p = player
        val duration = playerDurationMs().takeIf { it > 0L } ?: state.durationMs
        val position = p?.currentPosition?.takeIf { it >= 0L } ?: state.positionMs
        viewModelScope.launch {
            repository.savePlaybackSnapshot(
                PlaybackSnapshot(
                    currentSong = song,
                    queue = state.queue,
                    positionMs = position,
                    durationMs = duration,
                    wasPlaying = p?.isPlaying ?: state.isPlaying,
                    shuffle = p?.shuffleModeEnabled ?: state.isShuffled,
                    repeatMode = (p?.repeatMode?.toUiRepeatMode() ?: state.repeatMode).toSnapshotRepeatMode(),
                    updatedAt = now
                )
            )
        }
    }

    private fun playerDurationMs(): Long {
        val duration = player?.duration ?: 0L
        return if (duration > 0L && duration != C.TIME_UNSET) duration else 0L
    }

    private fun progressFor(positionMs: Long, durationMs: Long): Float {
        return if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    }

    private fun isRecoverableStreamError(error: PlaybackException): Boolean {
        val message = error.message.orEmpty()
        return error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
            message.contains("403") ||
            message.contains("410") ||
            message.contains("Response code")
    }

    override fun onCleared() {
        super.onCleared()
        progressJob?.cancel()
        playJob?.cancel()
        queueJob?.cancel()
        lyricsJob?.cancel()
    }
}

private fun Int.toUiRepeatMode(): RepeatMode = when (this) {
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    else -> RepeatMode.OFF
}

private fun RepeatMode.toSnapshotRepeatMode(): PlaybackRepeatMode = when (this) {
    RepeatMode.ONE -> PlaybackRepeatMode.ONE
    RepeatMode.ALL -> PlaybackRepeatMode.ALL
    RepeatMode.OFF -> PlaybackRepeatMode.OFF
}

private fun PlaybackRepeatMode.toUiRepeatMode(): RepeatMode = when (this) {
    PlaybackRepeatMode.ONE -> RepeatMode.ONE
    PlaybackRepeatMode.ALL -> RepeatMode.ALL
    PlaybackRepeatMode.OFF -> RepeatMode.OFF
}

private fun PlaybackRepeatMode.toPlayerRepeatMode(): Int = when (this) {
    PlaybackRepeatMode.ONE -> Player.REPEAT_MODE_ONE
    PlaybackRepeatMode.ALL -> Player.REPEAT_MODE_ALL
    PlaybackRepeatMode.OFF -> Player.REPEAT_MODE_OFF
}
