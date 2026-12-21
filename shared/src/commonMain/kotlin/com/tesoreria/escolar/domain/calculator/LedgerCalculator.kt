package com.tesoreria.escolar.domain.calculator

import com.tesoreria.escolar.domain.model.CardBalance
import com.tesoreria.escolar.domain.model.CardFrequency
import com.tesoreria.escolar.domain.model.CardMember
import com.tesoreria.escolar.domain.model.FundCard
import com.tesoreria.escolar.domain.model.MemberLedger
import com.tesoreria.escolar.domain.model.MemberPayment
import com.tesoreria.escolar.domain.model.PeriodAllocation
import com.tesoreria.escolar.domain.model.PeriodState
import com.tesoreria.escolar.domain.model.CardTransaction
import com.tesoreria.escolar.domain.model.TransactionType
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

object LedgerCalculator {

    private val spanishMonths = listOf(
        "Ene", "Feb", "Mar", "Abr", "May", "Jun",
        "Jul", "Ago", "Sep", "Oct", "Nov", "Dic"
    )

    fun computeMemberAmounts(
        card: FundCard,
        childrenCount: Int,
        periodsCount: Int = card.totalPeriods
    ): Pair<Long, Long> {
        val safeChildren = childrenCount.coerceAtLeast(1)
        val safePeriods = if (card.frequency == CardFrequency.ONE_TIME) 1 else periodsCount.coerceAtLeast(1)
        val periodAmount = if (card.multiplyByChildren) {
            card.unitAmountCents * safeChildren
        } else {
            card.unitAmountCents
        }
        val totalExpected = periodAmount * safePeriods
        return periodAmount to totalExpected
    }

    fun generatePeriodLabels(
        frequency: CardFrequency,
        startDate: LocalDate,
        count: Int
    ): List<String> {
        val safeCount = count.coerceAtLeast(1)
        return when (frequency) {
            CardFrequency.ONE_TIME -> listOf("Cuota única")
            CardFrequency.MONTHLY -> List(safeCount) { index ->
                val date = startDate.plus(index, DateTimeUnit.MONTH)
                val monthName = spanishMonths[(date.monthNumber - 1).coerceIn(0, 11)]
                val shortYear = (date.year % 100).toString().padStart(2, '0')
                "$monthName $shortYear"
            }
            CardFrequency.WEEKLY -> List(safeCount) { index ->
                "Sem ${index + 1}"
            }
            CardFrequency.DAILY -> List(safeCount) { index ->
                val date = startDate.plus(index, DateTimeUnit.DAY)
                val day = date.dayOfMonth.toString().padStart(2, '0')
                val month = date.monthNumber.toString().padStart(2, '0')
                "Día ${index + 1} ($day/$month)"
            }
        }
    }

    fun calculateMemberLedger(
        card: FundCard,
        member: CardMember,
        payments: List<MemberPayment>,
        additionalPreviewCents: Long = 0L
    ): MemberLedger {
        val sortedPayments = payments.sortedByDescending { it.paidAtEpochMs }
        val totalPaid = payments.sumOf { it.amountCents } + additionalPreviewCents.coerceAtLeast(0L)
        val labels = generatePeriodLabels(card.frequency, card.startDate, member.periodsCount)

        var remainingToAllocate = totalPaid
        val allocations = labels.mapIndexed { index, label ->
            val expected = member.periodAmountCents.coerceAtLeast(0L)
            val paidForPeriod = when {
                expected == 0L -> 0L
                remainingToAllocate <= 0L -> 0L
                remainingToAllocate >= expected -> expected
                else -> remainingToAllocate
            }
            remainingToAllocate = (remainingToAllocate - paidForPeriod).coerceAtLeast(0L)
            val state = when {
                expected == 0L || paidForPeriod >= expected -> PeriodState.PAID
                paidForPeriod > 0L -> PeriodState.PARTIAL
                else -> PeriodState.PENDING
            }
            PeriodAllocation(
                index = index,
                label = label,
                expectedCents = expected,
                paidCents = paidForPeriod,
                state = state
            )
        }

        val completedPeriods = allocations.count { it.state == PeriodState.PAID }
        val remaining = (member.totalExpectedCents - totalPaid).coerceAtLeast(0L)
        val overpaid = (totalPaid - member.totalExpectedCents).coerceAtLeast(0L)

        return MemberLedger(
            member = member,
            payments = sortedPayments,
            totalPaidCents = totalPaid,
            remainingCents = remaining,
            overpaidCents = overpaid,
            completedPeriods = completedPeriods,
            periods = allocations,
            isFullyPaid = remaining == 0L && member.totalExpectedCents > 0L
        )
    }

    fun calculateCardBalance(
        card: FundCard,
        ledgers: List<MemberLedger>,
        transactions: List<CardTransaction>
    ): CardBalance {
        val expectedTotal = ledgers.sumOf { it.member.totalExpectedCents }
        val collectedFromParents = ledgers.sumOf { it.totalPaidCents }
        val otherIncome = transactions
            .filter { it.type == TransactionType.INCOME }
            .sumOf { it.amountCents }
        val expenses = transactions
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amountCents }

        val cashBalance = (collectedFromParents + otherIncome) - expenses
        val pendingToCollect = ledgers.sumOf { it.remainingCents }

        val fullyPaidCount = ledgers.count { it.isFullyPaid }
        val partialCount = ledgers.count { !it.isFullyPaid && it.totalPaidCents > 0L }
        val unpaidCount = ledgers.count { it.totalPaidCents == 0L }

        return CardBalance(
            card = card,
            membersCount = ledgers.size,
            fullyPaidMembersCount = fullyPaidCount,
            partialMembersCount = partialCount,
            unpaidMembersCount = unpaidCount,
            expectedTotalCents = expectedTotal,
            collectedFromParentsCents = collectedFromParents,
            otherIncomeCents = otherIncome,
            expensesCents = expenses,
            cashBalanceCents = cashBalance,
            pendingToCollectCents = pendingToCollect
        )
    }
}
