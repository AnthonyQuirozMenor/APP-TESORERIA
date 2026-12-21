package com.tesoreria.escolar.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tesoreria.escolar.domain.model.CardDetailSnapshot
import com.tesoreria.escolar.domain.model.Parent
import com.tesoreria.escolar.domain.model.PaymentMethod
import com.tesoreria.escolar.domain.model.TransactionType
import com.tesoreria.escolar.domain.repository.TreasuryRepository
import com.tesoreria.escolar.domain.usecase.AddCardTransactionUseCase
import com.tesoreria.escolar.domain.usecase.AddOrAssignParentUseCase
import com.tesoreria.escolar.domain.usecase.ExportCardBalancePdfUseCase
import com.tesoreria.escolar.domain.usecase.RecordMemberPaymentUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

enum class MemberFilter(val label: String) {
    ALL("Todos"),
    PENDING("Con deuda"),
    PAID("Al día")
}

data class CardDetailUiState(
    val snapshot: CardDetailSnapshot? = null,
    val allParents: List<Parent> = emptyList(),
    val searchQuery: String = "",
    val filter: MemberFilter = MemberFilter.ALL,
    val isExportingPdf: Boolean = false,
    val message: String? = null,
    val errorMessage: String? = null
)

class CardDetailViewModel(
    private val treasuryRepository: TreasuryRepository,
    private val addOrAssignParentUseCase: AddOrAssignParentUseCase,
    private val recordMemberPaymentUseCase: RecordMemberPaymentUseCase,
    private val addCardTransactionUseCase: AddCardTransactionUseCase,
    private val exportCardBalancePdfUseCase: ExportCardBalancePdfUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(CardDetailUiState())
    val uiState: StateFlow<CardDetailUiState> = _uiState.asStateFlow()

    private var cardObserveJob: Job? = null

    init {
        viewModelScope.launch {
            treasuryRepository.observeAllParents().collect { parents ->
                _uiState.update { it.copy(allParents = parents) }
            }
        }
    }

    fun loadCard(cardId: String) {
        cardObserveJob?.cancel()
        cardObserveJob = viewModelScope.launch {
            treasuryRepository.observeCardDetail(cardId).collect { snapshot ->
                _uiState.update { it.copy(snapshot = snapshot) }
            }
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setFilter(filter: MemberFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun addOrAssignParent(
        cardId: String,
        existingParentId: String?,
        fullName: String,
        phone: String?,
        childrenCount: Int,
        periodsCount: Int?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            addOrAssignParentUseCase(
                cardId = cardId,
                existingParentId = existingParentId,
                fullName = fullName,
                phone = phone,
                childrenCount = childrenCount,
                periodsCount = periodsCount
            ).onSuccess { member ->
                _uiState.update { it.copy(message = "${member.parentName} agregado a la tarjeta.") }
                onSuccess()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "No se pudo agregar al padre.") }
            }
        }
    }

    fun updateMemberChildren(memberId: String, childrenCount: Int, periodsCount: Int, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            treasuryRepository.updateCardMemberChildren(memberId, childrenCount, periodsCount)
                .onSuccess {
                    _uiState.update { it.copy(message = "Cuota actualizada.") }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
        }
    }

    fun removeMember(memberId: String) {
        viewModelScope.launch {
            treasuryRepository.removeCardMember(memberId)
                .onSuccess { _uiState.update { it.copy(message = "Padre retirado de esta tarjeta.") } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun recordPayment(
        cardMemberId: String,
        amountCents: Long,
        paymentMethod: PaymentMethod,
        note: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            recordMemberPaymentUseCase(cardMemberId, amountCents, paymentMethod, note)
                .onSuccess {
                    _uiState.update { it.copy(message = "Pago registrado y periodos actualizados.") }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "No se pudo registrar el pago.") }
                }
        }
    }

    fun deletePayment(paymentId: String) {
        viewModelScope.launch {
            treasuryRepository.deletePayment(paymentId)
                .onSuccess { _uiState.update { it.copy(message = "Pago anulado.") } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun addTransaction(
        cardId: String,
        type: TransactionType,
        concept: String,
        amountCents: Long,
        date: LocalDate,
        note: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            addCardTransactionUseCase(cardId, type, concept, amountCents, date, note)
                .onSuccess {
                    _uiState.update { it.copy(message = "${type.label} registrado.") }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "No se pudo registrar el movimiento.") }
                }
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            treasuryRepository.deleteTransaction(transactionId)
                .onSuccess { _uiState.update { it.copy(message = "Movimiento eliminado.") } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun exportPdf() {
        val currentSnapshot = _uiState.value.snapshot ?: return
        if (_uiState.value.isExportingPdf) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingPdf = true, message = null, errorMessage = null) }
            exportCardBalancePdfUseCase(currentSnapshot)
                .onSuccess { path ->
                    _uiState.update {
                        it.copy(isExportingPdf = false, message = "PDF generado: $path")
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isExportingPdf = false, errorMessage = err.message ?: "No se pudo generar el PDF.")
                    }
                }
        }
    }

    fun deleteCard(cardId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            treasuryRepository.deleteCard(cardId)
                .onSuccess {
                    _uiState.update { it.copy(message = "Tarjeta eliminada.") }
                    onDeleted()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "No se pudo eliminar la tarjeta.") }
                }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(message = null, errorMessage = null) }
    }
}
