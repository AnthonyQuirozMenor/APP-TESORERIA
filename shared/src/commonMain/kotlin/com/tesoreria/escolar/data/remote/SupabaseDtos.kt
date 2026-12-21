package com.tesoreria.escolar.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ParentRemoteDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("full_name") val fullName: String,
    val phone: String? = null,
    @SerialName("default_children_count") val defaultChildrenCount: Int = 1,
    val notes: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class FundCardRemoteDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    val title: String,
    val description: String? = null,
    @SerialName("group_label") val groupLabel: String? = null,
    val frequency: String,
    @SerialName("total_periods") val totalPeriods: Int,
    @SerialName("start_date") val startDate: String,
    @SerialName("unit_amount_cents") val unitAmountCents: Long,
    @SerialName("multiply_by_children") val multiplyByChildren: Boolean,
    @SerialName("is_archived") val isArchived: Boolean = false,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class CardMemberRemoteDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("card_id") val cardId: String,
    @SerialName("parent_id") val parentId: String,
    @SerialName("children_count") val childrenCount: Int,
    @SerialName("periods_count") val periodsCount: Int,
    @SerialName("period_amount_cents") val periodAmountCents: Long,
    @SerialName("total_expected_cents") val totalExpectedCents: Long,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class MemberPaymentRemoteDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("card_member_id") val cardMemberId: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("paid_at") val paidAt: String,
    @SerialName("payment_method") val paymentMethod: String,
    val note: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)

@Serializable
data class CardTransactionRemoteDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("card_id") val cardId: String,
    val type: String,
    val concept: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("transaction_date") val transactionDate: String,
    val note: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null
)
