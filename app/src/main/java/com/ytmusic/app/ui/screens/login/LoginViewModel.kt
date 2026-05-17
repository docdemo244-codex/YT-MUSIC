package com.ytmusic.app.ui.screens.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ytmusic.app.data.model.Result
import com.ytmusic.app.data.repository.MusicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val cookieText: String = "",
    val isLoggedIn: Boolean = false,
    val isSaving: Boolean = false,
    val message: String? = null,
    val showWebLogin: Boolean = false
)

class LoginViewModel(private val repository: MusicRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.isLoggedIn().collect { loggedIn ->
                _uiState.update {
                    it.copy(
                        isLoggedIn = loggedIn,
                        message = if (loggedIn) "Sesion conectada" else it.message
                    )
                }
            }
        }
    }

    fun setCookieText(value: String) {
        _uiState.update { it.copy(cookieText = value, message = null) }
    }

    fun showWebLogin(show: Boolean) {
        _uiState.update { it.copy(showWebLogin = show, message = null) }
    }

    fun saveTypedCookies() {
        saveCookies(_uiState.value.cookieText)
    }

    fun saveCapturedCookies(cookies: String?) {
        if (_uiState.value.isSaving || _uiState.value.isLoggedIn) return
        if (!cookies.isNullOrBlank() && looksLikeGoogleSession(cookies)) {
            saveCookies(cookies)
        }
    }

    fun clearSession() {
        viewModelScope.launch {
            repository.clearCookies()
            _uiState.update { it.copy(cookieText = "", message = "Sesion cerrada") }
        }
    }

    private fun saveCookies(cookies: String) {
        if (!looksLikeGoogleSession(cookies)) {
            _uiState.update { it.copy(message = "No parece una cookie valida de Google") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            repository.saveCookies(cookies)
            _uiState.update { it.copy(message = "Importando biblioteca") }
            val syncMessage = when (val result = repository.syncAccountLibrary()) {
                is Result.Success -> {
                    val library = result.data
                    "Sesion guardada: ${library.likedSongs.size} me gusta, ${library.historySongs.size} historial, ${library.playlists.size} playlists"
                }
                is Result.Error -> "Sesion guardada, pero no se pudo importar: ${result.message}"
                else -> "Sesion guardada"
            }
            _uiState.update {
                it.copy(isSaving = false, cookieText = "", message = syncMessage, showWebLogin = false)
            }
        }
    }

    private fun looksLikeGoogleSession(cookies: String): Boolean {
        return listOf("SID=", "HSID=", "SAPISID=", "__Secure-3PSID=", "__Secure-3PAPISID=")
            .any { cookies.contains(it) }
    }
}
