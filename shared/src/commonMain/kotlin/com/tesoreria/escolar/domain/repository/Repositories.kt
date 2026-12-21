package com.tesoreria.escolar.domain.repository

import com.tesoreria.escolar.domain.model.CardDetailSnapshot
import com.tesoreria.escolar.domain.model.CardFrequency
import com.tesoreria.escolar.domain.model.CardMember
import com.tesoreria.escolar.domain.model.CardSummary
import com.tesoreria.escolar.domain.model.CardTransaction
import com.tesoreria.escolar.domain.model.FundCard
import com.tesoreria.escolar.domain.model.MemberPayment
import com.tesoreria.escolar.domain.model.Parent
import com.tesoreria.escolar.domain.model.PaymentMethod
import com.tesoreria.escolar.domain.model.SyncReport
import com.tesoreria.escolar.domain.model.TransactionType
import com.tesoreria.escolar.domain.model.UserSession
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

interface TreasuryRepository {
    fun observeCardSummaries(): Flow<List<CardSummary>>
    fun observeCardDetail(cardId: String): Flow<CardDetailSnapshot?>
    fun observeAllParents(): Flow<List<Parent>>

    suspend fun createCard(
        title: String,
        description: String?,
        groupLabel: String?,
        frequency: CardFrequency,
        totalPeriods: Int,
        startDate: LocalDate,
        unitAmountCents: Long,
        multiplyByChildren: Boolean
    ): Result<FundCard>

    suspend fun archiveCard(cardId: String): Result<Unit>
    suspend fun deleteCard(cardId: String): Result<Unit>

    suspend fun addOrAssignParentToCard(
        cardId: String,
        existingParentId: String?,
        fullName: String,
        phone: String?,
        childrenCount: Int,
        periodsCount: Int?
    ): Result<CardMember>

    suspend fun updateCardMemberChildren(
        memberId: String,
        childrenCount: Int,
        periodsCount: Int
    ): Result<Unit>

    suspend fun removeCardMember(memberId: String): Result<Unit>

    suspend fun recordPayment(
        cardMemberId: String,
        amountCents: Long,
        paymentMethod: PaymentMethod,
        note: String?
    ): Result<MemberPayment>

    suspend fun deletePayment(paymentId: String): Result<Unit>

    suspend fun addTransaction(
        cardId: String,
        type: TransactionType,
        concept: String,
        amountCents: Long,
        transactionDate: LocalDate,
        note: String?
    ): Result<CardTransaction>

    suspend fun deleteTransaction(transactionId: String): Result<Unit>
}

interface AuthRepository {
    fun observeSession(): Flow<UserSession>
    fun isCloudConfigured(): Boolean
    suspend fun continueAsGuest(): Result<UserSession>
    suspend fun signInWithGoogle(): Result<Unit>
    suspend fun refreshSession(): Result<UserSession>
    suspend fun signOut(): Result<Unit>
}

interface SyncRepository {
    suspend fun claimGuestDataAndSync(userId: String): Result<SyncReport>
    suspend fun syncAll(): Result<SyncReport>
}

interface PdfReportExporter {
    suspend fun exportCardBalancePdf(snapshot: CardDetailSnapshot): Result<String>
}
