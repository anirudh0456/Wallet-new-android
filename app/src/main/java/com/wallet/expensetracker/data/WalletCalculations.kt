package com.wallet.expensetracker.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class MoneyOverview(
    val incomePaise: Long,
    val expensePaise: Long,
    val netPaise: Long,
    val upiExpensePaise: Long,
    val cashExpensePaise: Long,
    val transactionCount: Int
)

data class MonthCashFlow(
    val label: String,
    val incomePaise: Long,
    val expensePaise: Long
)

data class BudgetProgress(
    val spentPaise: Long,
    val limitPaise: Long,
    val remainingPaise: Long,
    val fraction: Float,
    val isNearLimit: Boolean,
    val isOverLimit: Boolean
)

fun summarizeMoney(items: List<WalletTransaction>): MoneyOverview {
    val income = items.asSequence().filter { it.type == "Income" }.sumOf { it.amountPaise }
    val expenses = items.asSequence().filter { it.type == "Expense" }.sumOf { it.amountPaise }
    return MoneyOverview(
        incomePaise = income,
        expensePaise = expenses,
        netPaise = income - expenses,
        upiExpensePaise = items.asSequence().filter { it.type == "Expense" && it.paymentMethod == "UPI" }.sumOf { it.amountPaise },
        cashExpensePaise = items.asSequence().filter { it.type == "Expense" && it.paymentMethod == "Cash" }.sumOf { it.amountPaise },
        transactionCount = items.size
    )
}

fun monthRange(nowMillis: Long = System.currentTimeMillis(), monthOffset: Int = 0): LongRange {
    val start = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, monthOffset)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val end = (start.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return start.timeInMillis..end.timeInMillis
}

fun isInMonth(timeMillis: Long, monthOffset: Int = 0, nowMillis: Long = System.currentTimeMillis()): Boolean =
    timeMillis in monthRange(nowMillis, monthOffset)

fun monthKey(nowMillis: Long = System.currentTimeMillis(), monthOffset: Int = 0): String {
    val calendar = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, monthOffset)
    }
    return SimpleDateFormat("yyyy-MM", Locale.US).format(calendar.time)
}

fun monthlyCashFlow(
    items: List<WalletTransaction>,
    nowMillis: Long = System.currentTimeMillis(),
    monthCount: Int = 6,
    locale: Locale = Locale.getDefault()
): List<MonthCashFlow> {
    require(monthCount in 1..36)
    return (monthCount - 1 downTo 0).map { offset ->
        val range = monthRange(nowMillis, -offset)
        val monthItems = items.filter { it.dateMillis in range }
        val label = SimpleDateFormat("MMM", locale).format(Date(range.first))
        MonthCashFlow(
            label = label,
            incomePaise = monthItems.filter { it.type == "Income" }.sumOf { it.amountPaise },
            expensePaise = monthItems.filter { it.type == "Expense" }.sumOf { it.amountPaise }
        )
    }
}

fun categoryExpenseTotals(
    items: List<WalletTransaction>,
    range: LongRange
): Map<String, Long> = items.asSequence()
    .filter { it.type == "Expense" && it.dateMillis in range }
    .groupBy { it.category }
    .mapValues { (_, rows) -> rows.sumOf { it.amountPaise } }
    .toSortedMap(compareByDescending<String> { category ->
        items.asSequence().filter { it.type == "Expense" && it.dateMillis in range && it.category == category }.sumOf { it.amountPaise }
    }.thenBy { it })

fun budgetProgress(spentPaise: Long, limitPaise: Long): BudgetProgress {
    require(spentPaise >= 0) { "Spent amount cannot be negative" }
    require(limitPaise > 0) { "Budget limit must be positive" }
    val fraction = (spentPaise.toDouble() / limitPaise.toDouble()).coerceAtMost(1.0).toFloat()
    return BudgetProgress(
        spentPaise = spentPaise,
        limitPaise = limitPaise,
        remainingPaise = (limitPaise - spentPaise).coerceAtLeast(0),
        fraction = fraction,
        isNearLimit = spentPaise >= (limitPaise * 0.8),
        isOverLimit = spentPaise > limitPaise
    )
}
