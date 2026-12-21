package com.tesoreria.escolar.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tesoreria.escolar.domain.model.UserSession
import com.tesoreria.escolar.domain.repository.AuthRepository
import com.tesoreria.escolar.domain.usecase.SyncWithGoogleUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountUiState(
    val session: UserSession = UserSession(),
    val isCloudConfigured: Boolean = false,
    val isSyncing: Boolean = false,
    val message: String? = null,
    val errorMessage: String? = null
)

class AccountViewModel(
    private val authRepository: AuthRepository,
    private val syncWithGoogleUseCase: SyncWithGoogleUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AccountUiState(isCloudConfigured = authRepository.isCloudConfigured())
    )
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.observeSession().collect { session ->
                _uiState.update { it.copy(session = session) }
            }
        }
    }

    fun signInOrLinkWithGoogle() {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, message = null) }
            authRepository.signInWithGoogle()
                .onSuccess {
                    _uiState.update {
                        it.copy(message = "Abriendo Google... Al terminar, tus datos locales se vincularán automáticamente.")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "No se pudo conectar con Google.") }
                }
        }
    }

    fun syncNow() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null, message = null) }
            syncWithGoogleUseCase()
                .onSuccess { report ->
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            message = "Respaldo listo: ${report.pushedCount} subidos, ${report.pulledCount} descargados."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isSyncing = false, errorMessage = err.message ?: "Error al sincronizar.") }
                }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
                .onSuccess { _uiState.update { it.copy(message = "Sesión cerrada. Sigues en modo Invitado local.") } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(message = null, errorMessage = null) }
    }
}
