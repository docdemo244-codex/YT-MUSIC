package com.ytmusic.app.ui.screens.artist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ytmusic.app.data.model.ArtistDetails
import com.ytmusic.app.data.model.Result
import com.ytmusic.app.data.repository.MusicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ArtistUiState(
    val artistDetails: ArtistDetails? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)

class ArtistDetailViewModel(
    private val repository: MusicRepository,
    private val artistIdOrName: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(ArtistUiState())
    val uiState: StateFlow<ArtistUiState> = _uiState.asStateFlow()

    init {
        loadArtist()
    }

    fun loadArtist() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            
            val finalId = if (isArtistId(artistIdOrName)) {
                artistIdOrName
            } else {
                repository.getArtistBrowseId(artistIdOrName) ?: ""
            }

            if (finalId.isBlank()) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = "No se pudo encontrar el canal del artista '${artistIdOrName}'"
                    )
                }
                return@launch
            }

            when (val result = repository.getArtistDetails(finalId)) {
                is Result.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            artistDetails = result.data
                        )
                    }
                }
                is Result.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = result.message
                        )
                    }
                }
                else -> Unit
            }
        }
    }

    private fun isArtistId(input: String): Boolean {
        return input.startsWith("UC") ||
               input.startsWith("FEmusic_library") ||
               input.startsWith("LA") ||
               input.startsWith("MP") ||
               input.length >= 20 // standard YouTube channel ID length is 24
    }
}
