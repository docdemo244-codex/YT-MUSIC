package com.ytmusic.app.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ytmusic.app.data.model.Playlist
import com.ytmusic.app.data.model.Result
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.data.repository.MusicRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val favorites: List<Song> = emptyList(),
    val downloads: List<Song> = emptyList(),
    val history: List<Song> = emptyList(),
    val accountPlaylists: List<Playlist> = emptyList(),
    val selectedFilter: LibraryFilter = LibraryFilter.HISTORY,
    val detailFilter: LibraryFilter? = null,
    val selectedPlaylist: Playlist? = null,
    val playlistSongs: List<Song> = emptyList(),
    val query: String = "",
    val compact: Boolean = false,
    val isLoggedIn: Boolean = false,
    val isSyncing: Boolean = false,
    val isPlaylistLoading: Boolean = false,
    val syncMessage: String? = null
) {
    val visibleSongs: List<Song>
        get() {
            val active = detailFilter ?: selectedFilter
            val base = when (active) {
                LibraryFilter.FAVORITES -> favorites
                LibraryFilter.DOWNLOADS -> downloads
                LibraryFilter.HISTORY -> history
                LibraryFilter.PLAYLISTS -> playlistSongs
                LibraryFilter.ALL -> (history + favorites + downloads + playlistSongs).distinctBy { it.videoId }
            }
            if (query.isBlank()) return base
            val q = query.trim().lowercase()
            return base.filter {
                it.title.lowercase().contains(q) || it.artistsText.lowercase().contains(q)
            }
        }
}

enum class LibraryFilter(val label: String) {
    HISTORY("Historial"),
    FAVORITES("Tus me gusta"),
    DOWNLOADS("Descargas"),
    PLAYLISTS("Playlists"),
    ALL("Todo")
}

class LibraryViewModel(private val repository: MusicRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var syncAttempted = false
    private var playlistJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                repository.getFavorites(),
                repository.getDownloads(),
                repository.getHistory(),
                repository.isLoggedIn()
            ) { favorites, downloads, history, loggedIn ->
                val previous = _uiState.value
                previous.copy(
                    favorites = mergeSongs(favorites, previous.favorites),
                    downloads = downloads,
                    history = mergeSongs(history, previous.history),
                    isLoggedIn = loggedIn
                )
            }.collect { state ->
                _uiState.value = state
                if (state.isLoggedIn && !syncAttempted) {
                    syncAttempted = true
                    refreshFromAccount()
                }
            }
        }
    }

    fun refreshFromAccount() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isSyncing = true, syncMessage = "Sincronizando cuenta")
            }
            when (val result = repository.syncAccountLibrary()) {
                is Result.Success -> {
                    val account = result.data
                    _uiState.update {
                        it.copy(
                            favorites = mergeSongs(account.likedSongs, it.favorites),
                            history = mergeSongs(account.historySongs, it.history),
                            accountPlaylists = account.playlists,
                            isSyncing = false,
                            syncMessage = "Cuenta sincronizada"
                        )
                    }
                }
                is Result.Error -> _uiState.update {
                    it.copy(isSyncing = false, syncMessage = result.message)
                }
                else -> Unit
            }
        }
    }

    fun openPlaylist(playlist: Playlist) {
        _uiState.update {
            it.copy(
                selectedFilter = LibraryFilter.PLAYLISTS,
                detailFilter = LibraryFilter.PLAYLISTS,
                selectedPlaylist = playlist,
                playlistSongs = emptyList(),
                isPlaylistLoading = true,
                syncMessage = null
            )
        }
        playlistJob?.cancel()
        playlistJob = viewModelScope.launch {
            when (val result = repository.getPlaylistSongs(playlist.id)) {
                is Result.Success -> _uiState.update {
                    it.copy(playlistSongs = result.data, isPlaylistLoading = false)
                }
                is Result.Error -> _uiState.update {
                    it.copy(isPlaylistLoading = false, syncMessage = result.message)
                }
                else -> Unit
            }
        }
    }

    fun closePlaylist() {
        playlistJob?.cancel()
        _uiState.update {
            it.copy(selectedPlaylist = null, playlistSongs = emptyList(), isPlaylistLoading = false)
        }
    }

    fun openSection(filter: LibraryFilter) {
        _uiState.update {
            it.copy(
                selectedFilter = filter,
                detailFilter = filter,
                selectedPlaylist = null,
                playlistSongs = emptyList(),
                isPlaylistLoading = false
            )
        }
    }

    fun closeSection() {
        playlistJob?.cancel()
        _uiState.update {
            it.copy(
                detailFilter = null,
                selectedPlaylist = null,
                playlistSongs = emptyList(),
                isPlaylistLoading = false
            )
        }
    }

    fun setFilter(filter: LibraryFilter) {
        _uiState.update {
            if (filter != LibraryFilter.PLAYLISTS) {
                it.copy(selectedFilter = filter, selectedPlaylist = null, playlistSongs = emptyList())
            } else {
                it.copy(selectedFilter = filter)
            }
        }
    }

    fun setQuery(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun toggleCompact() {
        _uiState.update { it.copy(compact = !it.compact) }
    }

    private fun mergeSongs(primary: List<Song>, secondary: List<Song>): List<Song> {
        return (primary + secondary).distinctBy { it.videoId }
    }
}
