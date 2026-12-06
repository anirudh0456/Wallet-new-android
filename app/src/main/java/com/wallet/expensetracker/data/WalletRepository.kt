package com.wallet.expensetracker.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

class WalletRepository(private val database: WalletDatabase) {
    private val dao = database.walletDao()
    val transactions: Flow<List<WalletTransaction>> = dao.observeTransactions()
    val budgets: Flow<List<CategoryBudget>> = dao.observeBudgets()

    suspend fun add(item: WalletTransaction) = dao.insert(item)
    suspend fun update(item: WalletTransaction) = dao.update(item)
    suspend fun delete(item: WalletTransaction) = dao.delete(item)
    suspend fun setBudget(category: String, monthKey: String, paise: Long) = dao.setBudget(CategoryBudget(category, monthKey, paise))
    suspend fun deleteBudget(category: String, monthKey: String) = dao.deleteBudget(category, monthKey)

    suspend fun restore(items: List<WalletTransaction>, limits: List<CategoryBudget>) {
        require(items.size <= 100_000) { "Backup contains too many transactions" }
        require(limits.size <= 1_000) { "Backup contains too many budgets" }
        require(items.all {
            it.id >= 0 &&
                it.amountPaise > 0 &&
                it.title.isNotBlank() && it.title.length <= 200 &&
                it.category.isNotBlank() && it.category.length <= 80 &&
                it.type in setOf("Expense", "Income") &&
                it.paymentMethod in setOf("UPI", "Cash") &&
                it.dateMillis > 0 && it.note.length <= 500 && it.updatedAtMillis >= 0
        }) { "Backup contains an invalid transaction" }
        require(items.map { it.id }.filter { it > 0 }.distinct().size == items.count { it.id > 0 }) {
            "Backup contains duplicate transaction IDs"
        }
        require(limits.all { it.limitPaise > 0 && it.category.isNotBlank() && it.category.length <= 80 && it.monthKey.matches(Regex("""\d{4}-(0[1-9]|1[0-2])""")) }) {
            "Backup contains an invalid budget"
        }
        require(limits.map { it.category.lowercase() to it.monthKey }.distinct().size == limits.size) {
            "Backup contains duplicate category budgets"
        }
        database.withTransaction {
            dao.clearTransactions()
            dao.clearBudgets()
            if (items.isNotEmpty()) dao.insertAll(items)
            if (limits.isNotEmpty()) dao.insertBudgets(limits)
        }
    }
}
