package com.ytmusic.app.ui.screens.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ytmusic.app.data.model.HomeSection
import com.ytmusic.app.data.model.Result
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.data.repository.MusicRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExploreUiState(
    val sections: List<HomeSection> = emptyList(),
    val selectedGenre: GenreItem? = null,
    val genreSongs: List<Song> = emptyList(),
    val isLoading: Boolean = true,
    val isGenreLoading: Boolean = false,
    val error: String? = null
) {
    val chartSongs: List<Song>
        get() = sections.firstOrNull { it.title.contains("Chile", ignoreCase = true) }
            ?.contents?.filterIsInstance<Song>().orEmpty()
}

class ExploreViewModel(private val repository: MusicRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    private var genreJob: Job? = null

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            when (val result = repository.getExploreSections()) {
                is Result.Success -> _uiState.update {
                    it.copy(sections = result.data, isLoading = false)
                }
                is Result.Error -> _uiState.update {
                    it.copy(error = result.message, isLoading = false)
                }
                else -> Unit
            }
        }
    }

    fun selectGenre(genre: GenreItem) {
        _uiState.update { it.copy(selectedGenre = genre, isGenreLoading = true, genreSongs = emptyList()) }
        genreJob?.cancel()
        genreJob = viewModelScope.launch {
            when (val result = repository.getSongsForMood(genre.query)) {
                is Result.Success -> _uiState.update {
                    it.copy(genreSongs = result.data, isGenreLoading = false)
                }
                is Result.Error -> _uiState.update {
                    it.copy(error = result.message, isGenreLoading = false)
                }
                else -> Unit
            }
        }
    }

    fun closeGenre() {
        genreJob?.cancel()
        _uiState.update { it.copy(selectedGenre = null, genreSongs = emptyList(), isGenreLoading = false) }
    }
}
