package com.wallet.expensetracker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wallet.expensetracker.data.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WalletViewModel(app: Application) : AndroidViewModel(app) {
    private val database = WalletDatabase.get(app)
    private val repo = WalletRepository(database)
    val transactions = repo.transactions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val budgets = repo.budgets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun add(title: String, rupees: String, category: String, type: String, method: String, note: String = "") {
        val paise = rupees.toPaiseOrNull() ?: return
        if (title.isBlank() || paise <= 0 || category.isBlank()) return
        viewModelScope.launch {
            repo.add(WalletTransaction(title=title.trim(), amountPaise=paise, category=category.trim(), type=type, paymentMethod=method, note=note.trim()))
        }
    }

    fun update(item: WalletTransaction, title: String, rupees: String, category: String, type: String, method: String, note: String = "") {
        val paise = rupees.toPaiseOrNull() ?: return
        if (title.isBlank() || paise <= 0 || category.isBlank()) return
        viewModelScope.launch {
            repo.update(item.copy(title=title.trim(), amountPaise=paise, category=category.trim(), type=type, paymentMethod=method, note=note.trim(), updatedAtMillis=System.currentTimeMillis()))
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

    fun budget(category: String, rupees: String) {
        val paise = rupees.toPaiseOrNull() ?: return
        if (category.isNotBlank() && paise > 0) viewModelScope.launch { repo.setBudget(category.trim(), paise) }
    }
    fun removeBudget(category: String) = viewModelScope.launch { repo.deleteBudget(category) }
}

fun String.toPaiseOrNull(): Long? = try {
    val value = trim().toBigDecimal()
    if (value.scale() > 2 || value <= java.math.BigDecimal.ZERO) null
    else value.movePointRight(2).longValueExact()
} catch (_: Exception) { null }

fun formatRupees(paise: Long): String {
    val rupees = paise / 100
    val cents = (paise % 100).toString().padStart(2, '0')
    return "₹%,d.%s".format(java.util.Locale("en", "IN"), rupees, cents)
}
