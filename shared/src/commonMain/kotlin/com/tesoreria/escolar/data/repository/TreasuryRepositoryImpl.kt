package com.tesoreria.escolar.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.tesoreria.escolar.data.local.SessionStorage
import com.tesoreria.escolar.data.local.UuidGenerator
import com.tesoreria.escolar.db.Fund_cards
import com.tesoreria.escolar.db.Member_payments
import com.tesoreria.escolar.db.Parents
import com.tesoreria.escolar.db.Card_transactions
import com.tesoreria.escolar.db.SelectActiveMembersByCard
import com.tesoreria.escolar.db.SelectAllActiveMembersWithParent
import com.tesoreria.escolar.db.TreasuryDatabase
import com.tesoreria.escolar.domain.calculator.LedgerCalculator
import com.tesoreria.escolar.domain.model.CardDetailSnapshot
import com.tesoreria.escolar.domain.model.CardFrequency
import com.tesoreria.escolar.domain.model.CardMember
import com.tesoreria.escolar.domain.model.CardSummary
import com.tesoreria.escolar.domain.model.CardTransaction
import com.tesoreria.escolar.domain.model.FundCard
import com.tesoreria.escolar.domain.model.MemberPayment
import com.tesoreria.escolar.domain.model.Parent
import com.tesoreria.escolar.domain.model.PaymentMethod
import com.tesoreria.escolar.domain.model.TransactionType
import com.tesoreria.escolar.domain.repository.SyncRepository
import com.tesoreria.escolar.domain.repository.TreasuryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate

class TreasuryRepositoryImpl(
    private val database: TreasuryDatabase,
    private val sessionStorage: SessionStorage,
    private val syncRepository: SyncRepository
) : TreasuryRepository {

    private val queries = database.treasuryDatabaseQueries
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun currentUserId(): String? = sessionStorage.loadSession().userId

    private fun triggerAutoSync() {
        val userId = currentUserId() ?: return
        backgroundScope.launch {
            syncRepository.claimGuestDataAndSync(userId)
        }
    }

    override fun observeCardSummaries(): Flow<List<CardSummary>> {
        val cardsFlow = queries.selectActiveCards().asFlow().mapToList(Dispatchers.Default)
        val membersFlow = queries.selectAllActiveMembersWithParent().asFlow().mapToList(Dispatchers.Default)
        val paymentsFlow = queries.selectAllActivePayments().asFlow().mapToList(Dispatchers.Default)
        val txFlow = queries.selectAllActiveTransactions().asFlow().mapToList(Dispatchers.Default)

        return combine(cardsFlow, membersFlow, paymentsFlow, txFlow) { cards, members, payments, txs ->
            val paymentsByMember = payments.groupBy { it.card_member_id }
            val membersByCard = members.groupBy { it.card_id }
            val txByCard = txs.groupBy { it.card_id }

            cards.map { cardRow ->
                val card = cardRow.toDomain()
                val cardMembers = membersByCard[card.id].orEmpty().map { it.toDomain() }
                val ledgers = cardMembers.map { member ->
                    val memberPayments = paymentsByMember[member.id].orEmpty().map { it.toDomain() }
                    LedgerCalculator.calculateMemberLedger(card, member, memberPayments)
                }
                val cardTransactions = txByCard[card.id].orEmpty().map { it.toDomain() }
                val balance = LedgerCalculator.calculateCardBalance(card, ledgers, cardTransactions)
                CardSummary(card = card, balance = balance)
            }
        }
    }

    override fun observeCardDetail(cardId: String): Flow<CardDetailSnapshot?> {
        val cardFlow = queries.selectCardById(cardId).asFlow().mapToOneOrNull(Dispatchers.Default)
        val membersFlow = queries.selectActiveMembersByCard(cardId).asFlow().mapToList(Dispatchers.Default)
        val paymentsFlow = queries.selectActivePaymentsByCard(cardId).asFlow().mapToList(Dispatchers.Default)
        val txFlow = queries.selectActiveTransactionsByCard(cardId).asFlow().mapToList(Dispatchers.Default)

        return combine(cardFlow, membersFlow, paymentsFlow, txFlow) { cardRow, memberRows, paymentRows, txRows ->
            val card = cardRow?.toDomain() ?: return@combine null
            val paymentsByMember = paymentRows.groupBy { it.card_member_id }
            val ledgers = memberRows.map { row ->
                val member = row.toDomain()
                val memberPayments = paymentsByMember[member.id].orEmpty().map { it.toDomain() }
                LedgerCalculator.calculateMemberLedger(card, member, memberPayments)
            }
            val transactions = txRows.map { it.toDomain() }
            val balance = LedgerCalculator.calculateCardBalance(card, ledgers, transactions)
            CardDetailSnapshot(
                card = card,
                balance = balance,
                memberLedgers = ledgers,
                transactions = transactions
            )
        }
    }

    override fun observeAllParents(): Flow<List<Parent>> =
        queries.selectActiveParents().asFlow().mapToList(Dispatchers.Default).map { rows ->
            rows.map { it.toDomain() }
        }

    override suspend fun createCard(
        title: String,
        description: String?,
        groupLabel: String?,
        frequency: CardFrequency,
        totalPeriods: Int,
        startDate: LocalDate,
        unitAmountCents: Long,
        multiplyByChildren: Boolean
    ): Result<FundCard> = withContext(Dispatchers.Default) {
        runCatching {
            val now = Clock.System.now().toEpochMilliseconds()
            val id = UuidGenerator.randomUuid()
            queries.insertOrReplaceCard(
                id = id,
                user_id = currentUserId(),
                title = title,
                description = description,
                group_label = groupLabel,
                frequency = frequency.name,
                total_periods = totalPeriods.toLong(),
                start_date = startDate.toString(),
                unit_amount_cents = unitAmountCents,
                multiply_by_children = if (multiplyByChildren) 1L else 0L,
                is_archived = 0L,
                created_at_ms = now,
                updated_at_ms = now,
                deleted_at_ms = null,
                sync_status = SYNC_PENDING
            )
            triggerAutoSync()
            FundCard(
                id = id,
                title = title,
                description = description,
                groupLabel = groupLabel,
                frequency = frequency,
                totalPeriods = totalPeriods,
                startDate = startDate,
                unitAmountCents = unitAmountCents,
                multiplyByChildren = multiplyByChildren,
                isArchived = false,
                updatedAtEpochMs = now
            )
        }
    }

    override suspend fun archiveCard(cardId: String): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val now = Clock.System.now().toEpochMilliseconds()
            queries.archiveCardById(updated_at_ms = now, id = cardId)
            triggerAutoSync()
        }
    }

    override suspend fun deleteCard(cardId: String): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val now = Clock.System.now().toEpochMilliseconds()
            queries.softDeleteCard(deleted_at_ms = now, updated_at_ms = now, id = cardId)
            triggerAutoSync()
        }
    }

    override suspend fun addOrAssignParentToCard(
        cardId: String,
        existingParentId: String?,
        fullName: String,
        phone: String?,
        childrenCount: Int,
        periodsCount: Int?
    ): Result<CardMember> = withContext(Dispatchers.Default) {
        runCatching {
            val cardRow = queries.selectCardById(cardId).executeAsOneOrNull()
                ?: throw IllegalStateException("La tarjeta no existe.")
            val card = cardRow.toDomain()
            val now = Clock.System.now().toEpochMilliseconds()
            val userId = currentUserId()

            val resolvedParent: Parents = if (existingParentId != null) {
                queries.selectParentById(existingParentId).executeAsOneOrNull()
                    ?: throw IllegalStateException("El padre seleccionado no existe.")
            } else {
                val newParentId = UuidGenerator.randomUuid()
                queries.insertOrReplaceParent(
                    id = newParentId,
                    user_id = userId,
                    full_name = fullName,
                    phone = phone,
                    default_children_count = childrenCount.toLong(),
                    notes = null,
                    created_at_ms = now,
                    updated_at_ms = now,
                    deleted_at_ms = null,
                    sync_status = SYNC_PENDING
                )
                queries.selectParentById(newParentId).executeAsOne()
            }

            val alreadyAssigned = queries
                .selectActiveMemberByCardAndParent(cardId, resolvedParent.id)
                .executeAsOneOrNull()
            if (alreadyAssigned != null) {
                throw IllegalStateException("${resolvedParent.full_name} ya está agregado en esta tarjeta.")
            }

            val effectivePeriods = periodsCount ?: card.totalPeriods
            val (periodAmount, totalExpected) = LedgerCalculator.computeMemberAmounts(
                card = card,
                childrenCount = childrenCount,
                periodsCount = effectivePeriods
            )

            val memberId = UuidGenerator.randomUuid()
            queries.insertOrReplaceCardMember(
                id = memberId,
                user_id = userId,
                card_id = cardId,
                parent_id = resolvedParent.id,
                children_count = childrenCount.toLong(),
                periods_count = effectivePeriods.toLong(),
                period_amount_cents = periodAmount,
                total_expected_cents = totalExpected,
                created_at_ms = now,
                updated_at_ms = now,
                deleted_at_ms = null,
                sync_status = SYNC_PENDING
            )

            triggerAutoSync()
            CardMember(
                id = memberId,
                cardId = cardId,
                parentId = resolvedParent.id,
                parentName = resolvedParent.full_name,
                parentPhone = resolvedParent.phone,
                childrenCount = childrenCount,
                periodsCount = effectivePeriods,
                periodAmountCents = periodAmount,
                totalExpectedCents = totalExpected,
                updatedAtEpochMs = now
            )
        }
    }

    override suspend fun updateCardMemberChildren(
        memberId: String,
        childrenCount: Int,
        periodsCount: Int
    ): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val member = queries.selectMemberById(memberId).executeAsOneOrNull()
                ?: throw IllegalStateException("Miembro no encontrado.")
            val card = queries.selectCardById(member.card_id).executeAsOneOrNull()?.toDomain()
                ?: throw IllegalStateException("Tarjeta no encontrada.")
            val (periodAmount, totalExpected) = LedgerCalculator.computeMemberAmounts(
                card = card,
                childrenCount = childrenCount,
                periodsCount = periodsCount
            )
            val now = Clock.System.now().toEpochMilliseconds()
            queries.updateMemberAmounts(
                children_count = childrenCount.toLong(),
                periods_count = periodsCount.toLong(),
                period_amount_cents = periodAmount,
                total_expected_cents = totalExpected,
                updated_at_ms = now,
                id = memberId
            )
            triggerAutoSync()
        }
    }

    override suspend fun removeCardMember(memberId: String): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val now = Clock.System.now().toEpochMilliseconds()
            queries.softDeleteMember(deleted_at_ms = now, updated_at_ms = now, id = memberId)
            triggerAutoSync()
        }
    }

    override suspend fun recordPayment(
        cardMemberId: String,
        amountCents: Long,
        paymentMethod: PaymentMethod,
        note: String?
    ): Result<MemberPayment> = withContext(Dispatchers.Default) {
        runCatching {
            val now = Clock.System.now().toEpochMilliseconds()
            val id = UuidGenerator.randomUuid()
            queries.insertOrReplacePayment(
                id = id,
                user_id = currentUserId(),
                card_member_id = cardMemberId,
                amount_cents = amountCents,
                paid_at_ms = now,
                payment_method = paymentMethod.name,
                note = note,
                created_at_ms = now,
                updated_at_ms = now,
                deleted_at_ms = null,
                sync_status = SYNC_PENDING
            )
            triggerAutoSync()
            MemberPayment(
                id = id,
                cardMemberId = cardMemberId,
                amountCents = amountCents,
                paidAtEpochMs = now,
                paymentMethod = paymentMethod,
                note = note,
                updatedAtEpochMs = now
            )
        }
    }

    override suspend fun deletePayment(paymentId: String): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val now = Clock.System.now().toEpochMilliseconds()
            queries.softDeletePayment(deleted_at_ms = now, updated_at_ms = now, id = paymentId)
            triggerAutoSync()
        }
    }

    override suspend fun addTransaction(
        cardId: String,
        type: TransactionType,
        concept: String,
        amountCents: Long,
        transactionDate: LocalDate,
        note: String?
    ): Result<CardTransaction> = withContext(Dispatchers.Default) {
        runCatching {
            val now = Clock.System.now().toEpochMilliseconds()
            val id = UuidGenerator.randomUuid()
            queries.insertOrReplaceTransaction(
                id = id,
                user_id = currentUserId(),
                card_id = cardId,
                type = type.name,
                concept = concept,
                amount_cents = amountCents,
                transaction_date = transactionDate.toString(),
                note = note,
                created_at_ms = now,
                updated_at_ms = now,
                deleted_at_ms = null,
                sync_status = SYNC_PENDING
            )
            triggerAutoSync()
            CardTransaction(
                id = id,
                cardId = cardId,
                type = type,
                concept = concept,
                amountCents = amountCents,
                transactionDate = transactionDate,
                note = note,
                updatedAtEpochMs = now
            )
        }
    }

    override suspend fun deleteTransaction(transactionId: String): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val now = Clock.System.now().toEpochMilliseconds()
            queries.softDeleteTransaction(deleted_at_ms = now, updated_at_ms = now, id = transactionId)
            triggerAutoSync()
        }
    }

    private companion object {
        const val SYNC_PENDING = "PENDING"
    }
}

private fun Parents.toDomain(): Parent = Parent(
    id = id,
    fullName = full_name,
    phone = phone,
    defaultChildrenCount = default_children_count.toInt(),
    notes = notes,
    updatedAtEpochMs = updated_at_ms
)

private fun Fund_cards.toDomain(): FundCard = FundCard(
    id = id,
    title = title,
    description = description,
    groupLabel = group_label,
    frequency = CardFrequency.fromCode(frequency),
    totalPeriods = total_periods.toInt(),
    startDate = LocalDate.parse(start_date),
    unitAmountCents = unit_amount_cents,
    multiplyByChildren = multiply_by_children == 1L,
    isArchived = is_archived == 1L,
    updatedAtEpochMs = updated_at_ms
)

private fun SelectAllActiveMembersWithParent.toDomain(): CardMember = CardMember(
    id = id,
    cardId = card_id,
    parentId = parent_id,
    parentName = parent_name,
    parentPhone = parent_phone,
    childrenCount = children_count.toInt(),
    periodsCount = periods_count.toInt(),
    periodAmountCents = period_amount_cents,
    totalExpectedCents = total_expected_cents,
    updatedAtEpochMs = updated_at_ms
)

private fun SelectActiveMembersByCard.toDomain(): CardMember = CardMember(
    id = id,
    cardId = card_id,
    parentId = parent_id,
    parentName = parent_name,
    parentPhone = parent_phone,
    childrenCount = children_count.toInt(),
    periodsCount = periods_count.toInt(),
    periodAmountCents = period_amount_cents,
    totalExpectedCents = total_expected_cents,
    updatedAtEpochMs = updated_at_ms
)

private fun Member_payments.toDomain(): MemberPayment = MemberPayment(
    id = id,
    cardMemberId = card_member_id,
    amountCents = amount_cents,
    paidAtEpochMs = paid_at_ms,
    paymentMethod = PaymentMethod.fromCode(payment_method),
    note = note,
    updatedAtEpochMs = updated_at_ms
)

private fun Card_transactions.toDomain(): CardTransaction = CardTransaction(
    id = id,
    cardId = card_id,
    type = TransactionType.fromCode(type),
    concept = concept,
    amountCents = amount_cents,
    transactionDate = LocalDate.parse(transaction_date),
    note = note,
    updatedAtEpochMs = updated_at_ms
)
