package com.tesoreria.escolar.data.repository

import com.tesoreria.escolar.data.local.SessionStorage
import com.tesoreria.escolar.data.remote.CardMemberRemoteDto
import com.tesoreria.escolar.data.remote.CardTransactionRemoteDto
import com.tesoreria.escolar.data.remote.FundCardRemoteDto
import com.tesoreria.escolar.data.remote.MemberPaymentRemoteDto
import com.tesoreria.escolar.data.remote.ParentRemoteDto
import com.tesoreria.escolar.data.remote.SupabaseHolder
import com.tesoreria.escolar.db.TreasuryDatabase
import com.tesoreria.escolar.domain.model.SyncReport
import com.tesoreria.escolar.domain.repository.SyncRepository
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SyncRepositoryImpl(
    private val database: TreasuryDatabase,
    private val sessionStorage: SessionStorage,
    private val supabaseHolder: SupabaseHolder
) : SyncRepository {

    private val queries = database.treasuryDatabaseQueries

    override suspend fun claimGuestDataAndSync(userId: String): Result<SyncReport> =
        withContext(Dispatchers.Default) {
            runCatching {
                database.transaction {
                    queries.claimGuestParents(userId)
                    queries.claimGuestCards(userId)
                    queries.claimGuestMembers(userId)
                    queries.claimGuestPayments(userId)
                    queries.claimGuestTransactions(userId)
                }
                performBidirectionalSync(userId)
            }
        }

    override suspend fun syncAll(): Result<SyncReport> = withContext(Dispatchers.Default) {
        runCatching {
            val userId = sessionStorage.loadSession().userId
                ?: throw IllegalStateException("Inicia sesión con Google para sincronizar tus datos.")
            performBidirectionalSync(userId)
        }
    }

    private suspend fun performBidirectionalSync(userId: String): SyncReport {
        val client = supabaseHolder.client
            ?: throw IllegalStateException("Falta configurar SUPABASE_ANON_KEY en local.properties.")

        val postgrest = client.postgrest
        var pushed = 0
        var pulled = 0

        // 1. PUSH local pending changes in FK order
        val pendingParents = queries.selectPendingParents().executeAsList()
        if (pendingParents.isNotEmpty()) {
            val dtos = pendingParents.map { row ->
                ParentRemoteDto(
                    id = row.id,
                    userId = row.user_id ?: userId,
                    fullName = row.full_name,
                    phone = row.phone,
                    defaultChildrenCount = row.default_children_count.toInt(),
                    notes = row.notes,
                    createdAt = row.created_at_ms.toIsoString(),
                    updatedAt = row.updated_at_ms.toIsoString(),
                    deletedAt = row.deleted_at_ms?.toIsoString()
                )
            }
            postgrest.from("parents").upsert(dtos)
            pendingParents.forEach { queries.markParentSynced(it.id) }
            pushed += pendingParents.size
        }

        val pendingCards = queries.selectPendingCards().executeAsList()
        if (pendingCards.isNotEmpty()) {
            val dtos = pendingCards.map { row ->
                FundCardRemoteDto(
                    id = row.id,
                    userId = row.user_id ?: userId,
                    title = row.title,
                    description = row.description,
                    groupLabel = row.group_label,
                    frequency = row.frequency,
                    totalPeriods = row.total_periods.toInt(),
                    startDate = row.start_date,
                    unitAmountCents = row.unit_amount_cents,
                    multiplyByChildren = row.multiply_by_children == 1L,
                    isArchived = row.is_archived == 1L,
                    createdAt = row.created_at_ms.toIsoString(),
                    updatedAt = row.updated_at_ms.toIsoString(),
                    deletedAt = row.deleted_at_ms?.toIsoString()
                )
            }
            postgrest.from("fund_cards").upsert(dtos)
            pendingCards.forEach { queries.markCardSynced(it.id) }
            pushed += pendingCards.size
        }

        val pendingMembers = queries.selectPendingMembers().executeAsList()
        if (pendingMembers.isNotEmpty()) {
            val dtos = pendingMembers.map { row ->
                CardMemberRemoteDto(
                    id = row.id,
                    userId = row.user_id ?: userId,
                    cardId = row.card_id,
                    parentId = row.parent_id,
                    childrenCount = row.children_count.toInt(),
                    periodsCount = row.periods_count.toInt(),
                    periodAmountCents = row.period_amount_cents,
                    totalExpectedCents = row.total_expected_cents,
                    createdAt = row.created_at_ms.toIsoString(),
                    updatedAt = row.updated_at_ms.toIsoString(),
                    deletedAt = row.deleted_at_ms?.toIsoString()
                )
            }
            postgrest.from("card_members").upsert(dtos)
            pendingMembers.forEach { queries.markMemberSynced(it.id) }
            pushed += pendingMembers.size
        }

        val pendingPayments = queries.selectPendingPayments().executeAsList()
        if (pendingPayments.isNotEmpty()) {
            val dtos = pendingPayments.map { row ->
                MemberPaymentRemoteDto(
                    id = row.id,
                    userId = row.user_id ?: userId,
                    cardMemberId = row.card_member_id,
                    amountCents = row.amount_cents,
                    paidAt = row.paid_at_ms.toIsoString(),
                    paymentMethod = row.payment_method,
                    note = row.note,
                    createdAt = row.created_at_ms.toIsoString(),
                    updatedAt = row.updated_at_ms.toIsoString(),
                    deletedAt = row.deleted_at_ms?.toIsoString()
                )
            }
            postgrest.from("member_payments").upsert(dtos)
            pendingPayments.forEach { queries.markPaymentSynced(it.id) }
            pushed += pendingPayments.size
        }

        val pendingTransactions = queries.selectPendingTransactions().executeAsList()
        if (pendingTransactions.isNotEmpty()) {
            val dtos = pendingTransactions.map { row ->
                CardTransactionRemoteDto(
                    id = row.id,
                    userId = row.user_id ?: userId,
                    cardId = row.card_id,
                    type = row.type,
                    concept = row.concept,
                    amountCents = row.amount_cents,
                    transactionDate = row.transaction_date,
                    note = row.note,
                    createdAt = row.created_at_ms.toIsoString(),
                    updatedAt = row.updated_at_ms.toIsoString(),
                    deletedAt = row.deleted_at_ms?.toIsoString()
                )
            }
            postgrest.from("card_transactions").upsert(dtos)
            pendingTransactions.forEach { queries.markTransactionSynced(it.id) }
            pushed += pendingTransactions.size
        }

        // 2. PULL cloud rows in FK order (RLS filters by auth.uid())
        val remoteParents = postgrest.from("parents").select().decodeList<ParentRemoteDto>()
        val remoteCards = postgrest.from("fund_cards").select().decodeList<FundCardRemoteDto>()
        val remoteMembers = postgrest.from("card_members").select().decodeList<CardMemberRemoteDto>()
        val remotePayments = postgrest.from("member_payments").select().decodeList<MemberPaymentRemoteDto>()
        val remoteTxs = postgrest.from("card_transactions").select().decodeList<CardTransactionRemoteDto>()

        database.transaction {
            remoteParents.forEach { dto ->
                queries.insertOrReplaceParent(
                    id = dto.id,
                    user_id = dto.userId,
                    full_name = dto.fullName,
                    phone = dto.phone,
                    default_children_count = dto.defaultChildrenCount.toLong(),
                    notes = dto.notes,
                    created_at_ms = dto.createdAt.parseIsoMs(),
                    updated_at_ms = dto.updatedAt.parseIsoMs(),
                    deleted_at_ms = dto.deletedAt?.parseIsoMs(),
                    sync_status = "SYNCED"
                )
            }
            remoteCards.forEach { dto ->
                queries.insertOrReplaceCard(
                    id = dto.id,
                    user_id = dto.userId,
                    title = dto.title,
                    description = dto.description,
                    group_label = dto.groupLabel,
                    frequency = dto.frequency,
                    total_periods = dto.totalPeriods.toLong(),
                    start_date = dto.startDate,
                    unit_amount_cents = dto.unitAmountCents,
                    multiply_by_children = if (dto.multiplyByChildren) 1L else 0L,
                    is_archived = if (dto.isArchived) 1L else 0L,
                    created_at_ms = dto.createdAt.parseIsoMs(),
                    updated_at_ms = dto.updatedAt.parseIsoMs(),
                    deleted_at_ms = dto.deletedAt?.parseIsoMs(),
                    sync_status = "SYNCED"
                )
            }
            remoteMembers.forEach { dto ->
                queries.insertOrReplaceCardMember(
                    id = dto.id,
                    user_id = dto.userId,
                    card_id = dto.cardId,
                    parent_id = dto.parentId,
                    children_count = dto.childrenCount.toLong(),
                    periods_count = dto.periodsCount.toLong(),
                    period_amount_cents = dto.periodAmountCents,
                    total_expected_cents = dto.totalExpectedCents,
                    created_at_ms = dto.createdAt.parseIsoMs(),
                    updated_at_ms = dto.updatedAt.parseIsoMs(),
                    deleted_at_ms = dto.deletedAt?.parseIsoMs(),
                    sync_status = "SYNCED"
                )
            }
            remotePayments.forEach { dto ->
                queries.insertOrReplacePayment(
                    id = dto.id,
                    user_id = dto.userId,
                    card_member_id = dto.cardMemberId,
                    amount_cents = dto.amountCents,
                    paid_at_ms = dto.paidAt.parseIsoMs(),
                    payment_method = dto.paymentMethod,
                    note = dto.note,
                    created_at_ms = dto.createdAt.parseIsoMs(),
                    updated_at_ms = dto.updatedAt.parseIsoMs(),
                    deleted_at_ms = dto.deletedAt?.parseIsoMs(),
                    sync_status = "SYNCED"
                )
            }
            remoteTxs.forEach { dto ->
                queries.insertOrReplaceTransaction(
                    id = dto.id,
                    user_id = dto.userId,
                    card_id = dto.cardId,
                    type = dto.type,
                    concept = dto.concept,
                    amount_cents = dto.amountCents,
                    transaction_date = dto.transactionDate,
                    note = dto.note,
                    created_at_ms = dto.createdAt.parseIsoMs(),
                    updated_at_ms = dto.updatedAt.parseIsoMs(),
                    deleted_at_ms = dto.deletedAt?.parseIsoMs(),
                    sync_status = "SYNCED"
                )
            }
        }

        pulled = remoteParents.size + remoteCards.size + remoteMembers.size + remotePayments.size + remoteTxs.size
        val now = Clock.System.now().toEpochMilliseconds()
        sessionStorage.updateLastSync(now)

        return SyncReport(pushedCount = pushed, pulledCount = pulled, syncedAtEpochMs = now)
    }
}

private fun Long.toIsoString(): String = Instant.fromEpochMilliseconds(this).toString()

private fun String.parseIsoMs(): Long = runCatching {
    Instant.parse(this).toEpochMilliseconds()
}.getOrElse { Clock.System.now().toEpochMilliseconds() }
