package com.ytmusic.app.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ytmusic.app.data.api.SearchFilter
import com.ytmusic.app.data.model.Result
import com.ytmusic.app.data.model.SearchResults
import com.ytmusic.app.data.repository.MusicRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val suggestions: List<String> = emptyList(),
    val results: SearchResults = SearchResults(),
    val isLoading: Boolean = false,
    val hasSearched: Boolean = false,
    val activeFilter: SearchFilter = SearchFilter.SONGS,
    val error: String? = null
)

class SearchViewModel(private val repository: MusicRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var suggestionsJob: Job? = null
    private var searchJob: Job? = null
    private val recentPredictions = ArrayDeque<String>()

    fun onQueryChange(query: String) {
        val q = query.trim()
        _uiState.update {
            it.copy(
                query = query,
                hasSearched = false,
                suggestions = immediatePredictions(q),
                error = null
            )
        }

        searchJob?.cancel()
        suggestionsJob?.cancel()
        if (q.isEmpty()) {
            _uiState.update { it.copy(suggestions = emptyList(), results = SearchResults(), isLoading = false) }
            return
        }

        suggestionsJob = viewModelScope.launch {
            delay(120)
            if (q.length < 2) return@launch
            val predicted = immediatePredictions(q).toMutableList()
            when (val result = repository.search(q, SearchFilter.SONGS)) {
                is Result.Success -> {
                    result.data.songs.take(8).forEach { song ->
                        predicted += song.title
                        predicted += "${song.title} ${song.artistsText}"
                    }
                    if (_uiState.value.query == query && !_uiState.value.hasSearched) {
                        _uiState.update { it.copy(results = result.data) }
                    }
                }
                else -> Unit
            }
            _uiState.update {
                if (it.query == query) it.copy(suggestions = predicted.cleanPredictions(q)) else it
            }
        }
    }

    fun setFilter(filter: SearchFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
        if (_uiState.value.query.isNotEmpty()) search()
    }

    fun search() {
        val q = _uiState.value.query.trim()
        if (q.isEmpty()) return

        suggestionsJob?.cancel()
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, hasSearched = true, suggestions = emptyList()) }
            when (val result = repository.search(q, _uiState.value.activeFilter)) {
                is Result.Success -> {
                    rememberPrediction(q)
                    result.data.songs.take(4).forEach { rememberPrediction(it.title) }
                    _uiState.update { it.copy(isLoading = false, results = result.data) }
                }
                is Result.Error -> _uiState.update {
                    it.copy(isLoading = false, error = result.message)
                }
                else -> Unit
            }
        }
    }

    private fun immediatePredictions(query: String): List<String> {
        if (query.isBlank()) return emptyList()
        val lower = query.lowercase()
        val history = recentPredictions.filter { it.lowercase().contains(lower) }
        val base = listOf(
            query,
            "$query lyrics",
            "$query audio",
            "$query official",
            "$query remix",
            "$query live",
            "$query karaoke",
            "$query album",
            "$query playlist"
        )
        return (history + base).cleanPredictions(query)
    }

    private fun List<String>.cleanPredictions(query: String): List<String> {
        val lower = query.lowercase()
        return map { it.trim() }
            .filter { it.isNotBlank() && it.length >= lower.length }
            .distinctBy { it.lowercase() }
            .take(10)
    }

    private fun rememberPrediction(value: String) {
        val normalized = value.trim().takeIf { it.isNotBlank() } ?: return
        recentPredictions.removeAll { it.equals(normalized, ignoreCase = true) }
        recentPredictions.addFirst(normalized)
        while (recentPredictions.size > 30) recentPredictions.removeLast()
    }
}
