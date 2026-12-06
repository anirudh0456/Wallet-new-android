package com.wallet.expensetracker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wallet.expensetracker.data.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

class WalletViewModel(app: Application) : AndroidViewModel(app) {
    private val database = WalletDatabase.get(app)
    private val repo = WalletRepository(database)
    val transactions = repo.transactions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val budgets = repo.budgets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun add(
        title: String,
        rupees: String,
        category: String,
        type: String,
        method: String,
        note: String = "",
        dateMillis: Long = System.currentTimeMillis()
    ) {
        val paise = rupees.toPaiseOrNull() ?: return
        if (title.isBlank() || paise <= 0 || category.isBlank()) return
        if (type !in setOf("Expense", "Income") || method !in setOf("UPI", "Cash")) return
        viewModelScope.launch {
            repo.add(
                WalletTransaction(
                    title = title.trim(),
                    amountPaise = paise,
                    category = category.trim(),
                    type = type,
                    paymentMethod = method,
                    note = note.trim(),
                    dateMillis = dateMillis
                )
            )
        }
    }

    fun update(
        item: WalletTransaction,
        title: String,
        rupees: String,
        category: String,
        type: String,
        method: String,
        note: String = "",
        dateMillis: Long = item.dateMillis
    ) {
        val paise = rupees.toPaiseOrNull() ?: return
        if (title.isBlank() || paise <= 0 || category.isBlank()) return
        if (type !in setOf("Expense", "Income") || method !in setOf("UPI", "Cash")) return
        viewModelScope.launch {
            repo.update(
                item.copy(
                    title = title.trim(),
                    amountPaise = paise,
                    category = category.trim(),
                    type = type,
                    paymentMethod = method,
                    note = note.trim(),
                    dateMillis = dateMillis,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    fun delete(item: WalletTransaction) = viewModelScope.launch { repo.delete(item) }

    fun restore(items: List<WalletTransaction>, limits: List<CategoryBudget>, onFinished: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            try {
                repo.restore(items, limits)
                onFinished(true, null)
            } catch (error: Exception) {
                onFinished(false, error.message ?: "Could not restore backup")
            }
        }
    }

    fun budget(category: String, monthKey: String, rupees: String) {
        val paise = rupees.toPaiseOrNull() ?: return
        if (category.isNotBlank() && paise > 0 && monthKey.matches(Regex("""\d{4}-(0[1-9]|1[0-2])"""))) {
            viewModelScope.launch { repo.setBudget(category.trim(), monthKey, paise) }
        }
    }

    fun removeBudget(category: String, monthKey: String) = viewModelScope.launch { repo.deleteBudget(category, monthKey) }
}

fun String.toPaiseOrNull(): Long? = try {
    val value = trim().toBigDecimal().stripTrailingZeros()
    if (value.scale() > 2 || value <= BigDecimal.ZERO) null
    else value.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
} catch (_: Exception) {
    null
}

fun formatRupees(paise: Long): String {
    val amount = BigDecimal.valueOf(paise, 2).abs().setScale(2)
    val whole = amount.setScale(0, RoundingMode.DOWN).toBigInteger().toString()
    val grouped = if (whole.length <= 3) whole else {
        val lastThree = whole.takeLast(3)
        val prefix = whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
        "$prefix,$lastThree"
    }
    val fraction = amount.remainder(BigDecimal.ONE).movePointRight(2).toInt().toString().padStart(2, '0')
    return (if (paise < 0) "−" else "") + "₹$grouped.$fraction"
}
