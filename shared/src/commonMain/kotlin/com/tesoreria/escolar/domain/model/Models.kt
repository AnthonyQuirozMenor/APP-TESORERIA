package com.tesoreria.escolar.domain.model

import kotlinx.datetime.LocalDate

enum class CardFrequency(val label: String, val unitSingular: String, val unitPlural: String) {
    DAILY("Diario", "día", "días"),
    WEEKLY("Semanal", "semana", "semanas"),
    MONTHLY("Mensual", "mes", "meses"),
    ONE_TIME("Pago único", "cuota", "cuotas");

    companion object {
        fun fromCode(code: String): CardFrequency =
            entries.firstOrNull { it.name == code } ?: MONTHLY
    }
}

enum class PaymentMethod(val label: String) {
    CASH("Efectivo"),
    YAPE("Yape"),
    PLIN("Plin"),
    TRANSFER("Transferencia"),
    OTHER("Otro");

    companion object {
        fun fromCode(code: String): PaymentMethod =
            entries.firstOrNull { it.name == code } ?: CASH
    }
}

enum class TransactionType(val label: String) {
    INCOME("Ingreso"),
    EXPENSE("Egreso");

    companion object {
        fun fromCode(code: String): TransactionType =
            entries.firstOrNull { it.name == code } ?: EXPENSE
    }
}

enum class PeriodState {
    PAID,
    PARTIAL,
    PENDING
}

enum class SessionMode {
    UNSET,
    GUEST,
    GOOGLE
}

data class UserSession(
    val mode: SessionMode = SessionMode.UNSET,
    val userId: String? = null,
    val email: String? = null,
    val displayName: String? = null,
    val lastSyncEpochMs: Long? = null
) {
    val isAuthenticated: Boolean
        get() = mode == SessionMode.GOOGLE && !userId.isNullOrBlank()
}

data class Parent(
    val id: String,
    val fullName: String,
    val phone: String? = null,
    val defaultChildrenCount: Int = 1,
    val notes: String? = null,
    val updatedAtEpochMs: Long = 0L
)

data class FundCard(
    val id: String,
    val title: String,
    val description: String? = null,
    val groupLabel: String? = null,
    val frequency: CardFrequency = CardFrequency.MONTHLY,
    val totalPeriods: Int = 10,
    val startDate: LocalDate,
    val unitAmountCents: Long,
    val multiplyByChildren: Boolean = true,
    val isArchived: Boolean = false,
    val updatedAtEpochMs: Long = 0L
)

data class CardMember(
    val id: String,
    val cardId: String,
    val parentId: String,
    val parentName: String,
    val parentPhone: String? = null,
    val childrenCount: Int = 1,
    val periodsCount: Int = 10,
    val periodAmountCents: Long,
    val totalExpectedCents: Long,
    val updatedAtEpochMs: Long = 0L
)

data class MemberPayment(
    val id: String,
    val cardMemberId: String,
    val amountCents: Long,
    val paidAtEpochMs: Long,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val note: String? = null,
    val updatedAtEpochMs: Long = 0L
)

data class CardTransaction(
    val id: String,
    val cardId: String,
    val type: TransactionType,
    val concept: String,
    val amountCents: Long,
    val transactionDate: LocalDate,
    val note: String? = null,
    val updatedAtEpochMs: Long = 0L
)

data class PeriodAllocation(
    val index: Int,
    val label: String,
    val expectedCents: Long,
    val paidCents: Long,
    val state: PeriodState
)

data class MemberLedger(
    val member: CardMember,
    val payments: List<MemberPayment>,
    val totalPaidCents: Long,
    val remainingCents: Long,
    val overpaidCents: Long,
    val completedPeriods: Int,
    val periods: List<PeriodAllocation>,
    val isFullyPaid: Boolean
)

data class CardBalance(
    val card: FundCard,
    val membersCount: Int,
    val fullyPaidMembersCount: Int,
    val partialMembersCount: Int,
    val unpaidMembersCount: Int,
    val expectedTotalCents: Long,
    val collectedFromParentsCents: Long,
    val otherIncomeCents: Long,
    val expensesCents: Long,
    val cashBalanceCents: Long,
    val pendingToCollectCents: Long
)

data class CardSummary(
    val card: FundCard,
    val balance: CardBalance
)

data class CardDetailSnapshot(
    val card: FundCard,
    val balance: CardBalance,
    val memberLedgers: List<MemberLedger>,
    val transactions: List<CardTransaction>
)

data class SyncReport(
    val pushedCount: Int,
    val pulledCount: Int,
    val syncedAtEpochMs: Long
)
