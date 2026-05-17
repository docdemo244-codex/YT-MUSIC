package com.ytmusic.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ytmusic.app.data.model.HomeSection
import com.ytmusic.app.data.model.Result
import com.ytmusic.app.data.model.Song
import com.ytmusic.app.data.repository.MusicRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class HomeUiState(
    val quickPicks: List<Song> = emptyList(),
    val selectedFilter: String? = null,
    val sectionsState: SectionsState = SectionsState.Loading,
    val isRefreshing: Boolean = false,
    val error: String? = null
) {
    sealed interface SectionsState {
        object Loading : SectionsState
        data class Success(val sections: List<HomeSection>) : SectionsState
        data class Error(val message: String) : SectionsState
        object Empty : SectionsState
    }
}

class HomeViewModel(private val repository: MusicRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var loadedSections: List<HomeSection> = emptyList()
    private var refreshJob: Job? = null

    init {
        loadHome()
        startAjaxRefresh()
    }

    fun loadHome(refresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                if (refresh && loadedSections.isNotEmpty()) {
                    it.copy(isRefreshing = true, error = null)
                } else {
                    it.copy(sectionsState = HomeUiState.SectionsState.Loading, isRefreshing = refresh, error = null)
                }
            }
            when (val result = repository.getHome()) {
                is Result.Success -> {
                    loadedSections = result.data
                    publishFilteredState(_uiState.value.selectedFilter)
                }
                is Result.Error -> {
                    _uiState.update {
                        it.copy(
                            sectionsState = HomeUiState.SectionsState.Error(result.message),
                            quickPicks = emptyList(),
                            isRefreshing = false,
                            error = result.cause?.message ?: result.message
                        )
                    }
                }
                else -> Unit
            }
        }
    }

    fun setFilter(filter: String) {
        val newFilter = if (_uiState.value.selectedFilter == filter) null else filter
        publishFilteredState(newFilter)
    }

    private fun publishFilteredState(filter: String?) {
        val sections = sectionsForFilter(filter)
        val quickPicks = sections.flatMap { it.contents.filterIsInstance<Song>() }
            .distinctBy { it.videoId }
            .take(16)

        _uiState.update {
            it.copy(
                selectedFilter = filter,
                quickPicks = quickPicks,
                isRefreshing = false,
                sectionsState = if (sections.isEmpty()) {
                    HomeUiState.SectionsState.Empty
                } else {
                    HomeUiState.SectionsState.Success(sections)
                },
                error = null
            )
        }
    }

    private fun sectionsForFilter(filter: String?): List<HomeSection> {
        if (filter == null || filter == "Para ti") return loadedSections
        val lower = filter.lowercase()
        return when (lower) {
            "recientes" -> loadedSections.filterTitle("vuelve", "historial", "radio")
            "gustados" -> loadedSections.filterTitle("gusta", "favorit")
            "chile" -> loadedSections.filterTitle("chile")
            "nuevo" -> loadedSections.filterTitle("nuevo", "lanzamiento")
            "descubrir" -> loadedSections.filterTitle("descubr", "mix", "recomend")
            else -> loadedSections
        }.ifEmpty { loadedSections }
    }

    private fun List<HomeSection>.filterTitle(vararg needles: String): List<HomeSection> {
        return filter { section ->
            val title = section.title.lowercase()
            needles.any { title.contains(it) }
        }
    }

    private fun startAjaxRefresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            while (isActive) {
                delay(3 * 60 * 1000L)
                if (loadedSections.isNotEmpty()) {
                    loadHome(refresh = true)
                }
            }
        }
    }
}
