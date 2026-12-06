package com.wallet.expensetracker

import com.wallet.expensetracker.data.*
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class WalletCalculationsTest {
    private fun date(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply {
            set(year, month, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun tx(
        id: Long,
        amount: Long,
        category: String = "Food",
        type: String = "Expense",
        method: String = "UPI",
        day: Int = 10
    ) = WalletTransaction(
        id = id,
        title = "Test",
        amountPaise = amount,
        category = category,
        type = type,
        paymentMethod = method,
        dateMillis = date(2026, Calendar.DECEMBER, day)
    )

    @Test fun overviewSeparatesIncomeExpensesAndPaymentMethods() {
        val result = summarizeMoney(
            listOf(
                tx(1, 10_000, type = "Income"),
                tx(2, 2_500, method = "UPI"),
                tx(3, 1_500, method = "Cash")
            )
        )
        assertEquals(10_000L, result.incomePaise)
        assertEquals(4_000L, result.expensePaise)
        assertEquals(6_000L, result.netPaise)
        assertEquals(2_500L, result.upiExpensePaise)
        assertEquals(1_500L, result.cashExpensePaise)
        assertEquals(3, result.transactionCount)
    }

    @Test fun categoryTotalsOnlyIncludeExpensesInsideRange() {
        val range = date(2026, Calendar.DECEMBER, 1)..date(2026, Calendar.DECEMBER, 31).let { end ->
            Calendar.getInstance().apply { timeInMillis = end; set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999) }.timeInMillis
        }
        val result = categoryExpenseTotals(
            listOf(
                tx(1, 3_000, category = "Food"),
                tx(2, 2_000, category = "Travel"),
                tx(3, 9_000, category = "Food", type = "Income"),
                tx(4, 7_000, category = "Bills", day = 1).copy(dateMillis = date(2026, Calendar.NOVEMBER, 30))
            ),
            range
        )
        assertEquals(3_000L, result["Food"])
        assertEquals(2_000L, result["Travel"])
        assertFalse(result.containsKey("Bills"))
    }

    @Test fun budgetsNeverReportNegativeRemainingAndIdentifyThresholds() {
        val near = budgetProgress(8_000, 10_000)
        assertTrue(near.isNearLimit)
        assertFalse(near.isOverLimit)
        assertEquals(2_000L, near.remainingPaise)
        val over = budgetProgress(12_000, 10_000)
        assertTrue(over.isOverLimit)
        assertEquals(0L, over.remainingPaise)
        assertEquals(1f, over.fraction, 0.0001f)
    }

    @Test fun monthKeysSeparateHistoricalBudgetsAcrossYearBoundary() {
        val december = date(2026, Calendar.DECEMBER, 31)
        assertEquals("2026-12", monthKey(december))
        assertEquals("2027-01", monthKey(december, 1))
        assertEquals("2026-11", monthKey(december, -1))
        val history = listOf(
            CategoryBudget("Food", monthKey(december), 10_000),
            CategoryBudget("Food", monthKey(december, -1), 8_000)
        )
        assertEquals(2, history.distinctBy { it.category to it.monthKey }.size)
    }

    @Test fun monthRangeCoversTheEntireCalendarMonth() {
        val december = date(2026, Calendar.DECEMBER, 15)
        val range = monthRange(december)
        val first = Calendar.getInstance().apply { timeInMillis = range.first }
        val last = Calendar.getInstance().apply { timeInMillis = range.last }
        assertEquals(1, first.get(Calendar.DAY_OF_MONTH))
        assertEquals(31, last.get(Calendar.DAY_OF_MONTH))
        assertEquals(23, last.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, last.get(Calendar.MINUTE))
    }

    @Test fun monthlyCashFlowContainsActualValuesInChronologicalOrder() {
        val now = date(2026, Calendar.DECEMBER, 15)
        val result = monthlyCashFlow(
            listOf(tx(1, 10_000, type = "Income"), tx(2, 4_000)),
            nowMillis = now,
            monthCount = 2,
            locale = java.util.Locale.US
        )
        assertEquals(2, result.size)
        assertTrue(result.last().label.contains("Dec"))
        assertEquals(10_000L, result.last().incomePaise)
        assertEquals(4_000L, result.last().expensePaise)
    }
}
