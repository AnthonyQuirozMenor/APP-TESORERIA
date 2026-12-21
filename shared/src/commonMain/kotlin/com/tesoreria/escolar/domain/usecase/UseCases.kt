package com.tesoreria.escolar.domain.usecase

import com.tesoreria.escolar.domain.model.CardDetailSnapshot
import com.tesoreria.escolar.domain.model.CardFrequency
import com.tesoreria.escolar.domain.model.CardMember
import com.tesoreria.escolar.domain.model.CardTransaction
import com.tesoreria.escolar.domain.model.FundCard
import com.tesoreria.escolar.domain.model.MemberPayment
import com.tesoreria.escolar.domain.model.PaymentMethod
import com.tesoreria.escolar.domain.model.SyncReport
import com.tesoreria.escolar.domain.model.TransactionType
import com.tesoreria.escolar.domain.repository.AuthRepository
import com.tesoreria.escolar.domain.repository.PdfReportExporter
import com.tesoreria.escolar.domain.repository.SyncRepository
import com.tesoreria.escolar.domain.repository.TreasuryRepository
import kotlinx.datetime.LocalDate

class CreateFundCardUseCase(private val repository: TreasuryRepository) {
    suspend operator fun invoke(
        title: String,
        description: String?,
        groupLabel: String?,
        frequency: CardFrequency,
        totalPeriods: Int,
        startDate: LocalDate,
        unitAmountCents: Long,
        multiplyByChildren: Boolean
    ): Result<FundCard> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Ingresa un nombre para la tarjeta (ej. Gas o Fichas)."))
        }
        if (unitAmountCents <= 0L) {
            return Result.failure(IllegalArgumentException("El monto de la cuota debe ser mayor a S/ 0.00."))
        }
        val normalizedPeriods = if (frequency == CardFrequency.ONE_TIME) 1 else totalPeriods
        if (normalizedPeriods < 1 || normalizedPeriods > 365) {
            return Result.failure(IllegalArgumentException("La cantidad de periodos debe estar entre 1 y 365."))
        }
        return repository.createCard(
            title = cleanTitle,
            description = description?.trim()?.ifEmpty { null },
            groupLabel = groupLabel?.trim()?.ifEmpty { null },
            frequency = frequency,
            totalPeriods = normalizedPeriods,
            startDate = startDate,
            unitAmountCents = unitAmountCents,
            multiplyByChildren = multiplyByChildren
        )
    }
}

class AddOrAssignParentUseCase(private val repository: TreasuryRepository) {
    suspend operator fun invoke(
        cardId: String,
        existingParentId: String?,
        fullName: String,
        phone: String?,
        childrenCount: Int,
        periodsCount: Int? = null
    ): Result<CardMember> {
        val cleanName = fullName.trim()
        if (existingParentId == null && cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Ingresa el nombre del padre o madre de familia."))
        }
        if (childrenCount < 1) {
            return Result.failure(IllegalArgumentException("La cantidad de hijos debe ser al menos 1."))
        }
        return repository.addOrAssignParentToCard(
            cardId = cardId,
            existingParentId = existingParentId,
            fullName = cleanName,
            phone = phone?.trim()?.ifEmpty { null },
            childrenCount = childrenCount,
            periodsCount = periodsCount
        )
    }
}

class RecordMemberPaymentUseCase(private val repository: TreasuryRepository) {
    suspend operator fun invoke(
        cardMemberId: String,
        amountCents: Long,
        paymentMethod: PaymentMethod,
        note: String?
    ): Result<MemberPayment> {
        if (amountCents <= 0L) {
            return Result.failure(IllegalArgumentException("El monto pagado debe ser mayor a S/ 0.00."))
        }
        return repository.recordPayment(
            cardMemberId = cardMemberId,
            amountCents = amountCents,
            paymentMethod = paymentMethod,
            note = note?.trim()?.ifEmpty { null }
        )
    }
}

class AddCardTransactionUseCase(private val repository: TreasuryRepository) {
    suspend operator fun invoke(
        cardId: String,
        type: TransactionType,
        concept: String,
        amountCents: Long,
        transactionDate: LocalDate,
        note: String?
    ): Result<CardTransaction> {
        val cleanConcept = concept.trim()
        if (cleanConcept.isEmpty()) {
            return Result.failure(IllegalArgumentException("Ingresa una descripción del movimiento."))
        }
        if (amountCents <= 0L) {
            return Result.failure(IllegalArgumentException("El monto debe ser mayor a S/ 0.00."))
        }
        return repository.addTransaction(
            cardId = cardId,
            type = type,
            concept = cleanConcept,
            amountCents = amountCents,
            transactionDate = transactionDate,
            note = note?.trim()?.ifEmpty { null }
        )
    }
}

class ExportCardBalancePdfUseCase(private val exporter: PdfReportExporter) {
    suspend operator fun invoke(snapshot: CardDetailSnapshot): Result<String> {
        return exporter.exportCardBalancePdf(snapshot)
    }
}

class SyncWithGoogleUseCase(
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository
) {
    suspend operator fun invoke(): Result<SyncReport> {
        val session = authRepository.refreshSession().getOrElse { return Result.failure(it) }
        val userId = session.userId
            ?: return Result.failure(IllegalStateException("Primero inicia sesión con Google para sincronizar."))
        return syncRepository.claimGuestDataAndSync(userId)
    }
}
