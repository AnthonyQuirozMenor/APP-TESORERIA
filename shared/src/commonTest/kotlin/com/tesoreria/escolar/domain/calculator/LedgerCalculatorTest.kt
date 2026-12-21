package com.tesoreria.escolar.domain.calculator

import com.tesoreria.escolar.domain.model.CardFrequency
import com.tesoreria.escolar.domain.model.CardMember
import com.tesoreria.escolar.domain.model.CardTransaction
import com.tesoreria.escolar.domain.model.FundCard
import com.tesoreria.escolar.domain.model.MemberPayment
import com.tesoreria.escolar.domain.model.PaymentMethod
import com.tesoreria.escolar.domain.model.PeriodState
import com.tesoreria.escolar.domain.model.TransactionType
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LedgerCalculatorTest {

    private val gasCard = FundCard(
        id = "card-gas",
        title = "Gas",
        frequency = CardFrequency.MONTHLY,
        totalPeriods = 10,
        startDate = LocalDate(2026, 3, 1),
        unitAmountCents = 300L, // S/ 3.00 mensual
        multiplyByChildren = true
    )

    @Test
    fun calculatesOneAndTwoChildrenAmountsCorrectly() {
        val (period1, total1) = LedgerCalculator.computeMemberAmounts(gasCard, childrenCount = 1)
        assertEquals(300L, period1)
        assertEquals(3000L, total1) // S/ 30.00

        val (period2, total2) = LedgerCalculator.computeMemberAmounts(gasCard, childrenCount = 2)
        assertEquals(600L, period2) // S/ 6.00 mensual
        assertEquals(6000L, total2) // S/ 60.00 total
    }

    @Test
    fun marksMonthsAutomaticallyForAdvanceAndPartialPayments() {
        val felipe = CardMember(
            id = "m-1",
            cardId = gasCard.id,
            parentId = "p-1",
            parentName = "Felipe",
            childrenCount = 2,
            periodsCount = 10,
            periodAmountCents = 600L,
            totalExpectedCents = 6000L
        )
        // Felipe paga S/ 15.00 -> cubre Mes 1 (S/ 6), Mes 2 (S/ 6), Mes 3 parcial (S/ 3)
        val payments = listOf(
            MemberPayment(
                id = "pay-1",
                cardMemberId = felipe.id,
                amountCents = 1500L,
                paidAtEpochMs = 1_000L,
                paymentMethod = PaymentMethod.CASH
            )
        )

        val ledger = LedgerCalculator.calculateMemberLedger(gasCard, felipe, payments)

        assertEquals(1500L, ledger.totalPaidCents)
        assertEquals(4500L, ledger.remainingCents)
        assertEquals(2, ledger.completedPeriods)
        assertFalse(ledger.isFullyPaid)
        assertEquals(PeriodState.PAID, ledger.periods[0].state)
        assertEquals(PeriodState.PAID, ledger.periods[1].state)
        assertEquals(PeriodState.PARTIAL, ledger.periods[2].state)
        assertEquals(300L, ledger.periods[2].paidCents)
        assertEquals(PeriodState.PENDING, ledger.periods[3].state)
        assertEquals("Mar 26", ledger.periods[0].label)
    }

    @Test
    fun marksAllPeriodsPaidWhenFullAmountPaidInAdvance() {
        val juan = CardMember(
            id = "m-2",
            cardId = gasCard.id,
            parentId = "p-2",
            parentName = "Juan",
            childrenCount = 1,
            periodsCount = 10,
            periodAmountCents = 300L,
            totalExpectedCents = 3000L
        )
        val payments = listOf(
            MemberPayment("pay-full", juan.id, 3000L, 2_000L, PaymentMethod.YAPE)
        )

        val ledger = LedgerCalculator.calculateMemberLedger(gasCard, juan, payments)

        assertTrue(ledger.isFullyPaid)
        assertEquals(10, ledger.completedPeriods)
        assertEquals(0L, ledger.remainingCents)
    }

    @Test
    fun calculatesCardBalanceWithIncomeAndExpenses() {
        val felipe = CardMember("m-1", gasCard.id, "p-1", "Felipe", null, 2, 10, 600L, 6000L)
        val juan = CardMember("m-2", gasCard.id, "p-2", "Juan", null, 1, 10, 300L, 3000L)

        val felipeLedger = LedgerCalculator.calculateMemberLedger(
            gasCard, felipe, listOf(MemberPayment("p1", felipe.id, 6000L, 1L, PaymentMethod.CASH))
        )
        val juanLedger = LedgerCalculator.calculateMemberLedger(
            gasCard, juan, listOf(MemberPayment("p2", juan.id, 900L, 2L, PaymentMethod.PLIN))
        )
        val transactions = listOf(
            CardTransaction("t1", gasCard.id, TransactionType.INCOME, "Saldo anterior", 1000L, LocalDate(2026, 3, 2)),
            CardTransaction("t2", gasCard.id, TransactionType.EXPENSE, "Balón de gas", 4800L, LocalDate(2026, 3, 5))
        )

        val balance = LedgerCalculator.calculateCardBalance(gasCard, listOf(felipeLedger, juanLedger), transactions)

        assertEquals(9000L, balance.expectedTotalCents)
        assertEquals(6900L, balance.collectedFromParentsCents)
        assertEquals(1000L, balance.otherIncomeCents)
        assertEquals(4800L, balance.expensesCents)
        assertEquals(3100L, balance.cashBalanceCents) // (69 + 10) - 48 = 31.00
        assertEquals(2100L, balance.pendingToCollectCents) // 30 - 9 = 21.00
        assertEquals(1, balance.fullyPaidMembersCount)
        assertEquals(1, balance.partialMembersCount)
        assertEquals(0, balance.unpaidMembersCount)
    }

    @Test
    fun moneyFormatterFormatsAndParsesSoles() {
        assertEquals("S/ 30.00", MoneyFormatter.formatSoles(3000L))
        assertEquals("S/ 3.50", MoneyFormatter.formatSoles(350L))
        assertEquals("-S/ 12.05", MoneyFormatter.formatSoles(-1205L))
        assertEquals(1850L, MoneyFormatter.parseToCents("18,50"))
        assertEquals(300L, MoneyFormatter.parseToCents("S/ 3"))
    }
}
