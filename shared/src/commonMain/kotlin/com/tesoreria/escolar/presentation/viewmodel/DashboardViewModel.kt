package com.tesoreria.escolar.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tesoreria.escolar.domain.model.CardFrequency
import com.tesoreria.escolar.domain.model.CardSummary
import com.tesoreria.escolar.domain.model.UserSession
import com.tesoreria.escolar.domain.repository.AuthRepository
import com.tesoreria.escolar.domain.repository.TreasuryRepository
import com.tesoreria.escolar.domain.usecase.CreateFundCardUseCase
import com.tesoreria.escolar.domain.usecase.SyncWithGoogleUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

data class DashboardUiState(
    val cards: List<CardSummary> = emptyList(),
    val session: UserSession = UserSession(),
    val isCloudConfigured: Boolean = false,
    val isSyncing: Boolean = false,
    val isLoading: Boolean = true,
    val message: String? = null,
    val errorMessage: String? = null
)

class DashboardViewModel(
    private val treasuryRepository: TreasuryRepository,
    private val authRepository: AuthRepository,
    private val createFundCardUseCase: CreateFundCardUseCase,
    private val syncWithGoogleUseCase: SyncWithGoogleUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DashboardUiState(isCloudConfigured = authRepository.isCloudConfigured())
    )
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.observeSession().collect { session ->
                val wasAuthenticated = _uiState.value.session.isAuthenticated
                _uiState.update { it.copy(session = session) }
                if (session.isAuthenticated && !wasAuthenticated) {
                    syncWithGoogleUseCase()
                }
            }
        }
        viewModelScope.launch {
            treasuryRepository.observeCardSummaries().collect { summaries ->
                _uiState.update { it.copy(cards = summaries, isLoading = false) }
            }
        }
    }

    fun continueAsGuest() {
        viewModelScope.launch {
            authRepository.continueAsGuest().onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun signInWithGoogle() {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, message = null) }
            authRepository.signInWithGoogle()
                .onSuccess {
                    _uiState.update { it.copy(message = "Completa el inicio de sesión con Google en tu navegador.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "No se pudo iniciar sesión con Google.") }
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
                            message = "Sincronizado: ${report.pushedCount} enviados, ${report.pulledCount} actualizados."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isSyncing = false, errorMessage = err.message ?: "Error al sincronizar.")
                    }
                }
        }
    }

    fun createCard(
        title: String,
        description: String?,
        groupLabel: String?,
        frequency: CardFrequency,
        totalPeriods: Int,
        startDate: LocalDate,
        unitAmountCents: Long,
        multiplyByChildren: Boolean,
        onCreated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            createFundCardUseCase(
                title = title,
                description = description,
                groupLabel = groupLabel,
                frequency = frequency,
                totalPeriods = totalPeriods,
                startDate = startDate,
                unitAmountCents = unitAmountCents,
                multiplyByChildren = multiplyByChildren
            ).onSuccess { card ->
                _uiState.update { it.copy(message = "Tarjeta \"${card.title}\" creada.") }
                onCreated()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "No se pudo crear la tarjeta.") }
            }
        }
    }

    fun archiveCard(cardId: String) {
        viewModelScope.launch {
            treasuryRepository.archiveCard(cardId)
                .onSuccess { _uiState.update { it.copy(message = "Tarjeta archivada.") } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(message = null, errorMessage = null) }
    }
}
