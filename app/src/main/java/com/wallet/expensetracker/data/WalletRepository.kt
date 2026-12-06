package com.wallet.expensetracker.data

import kotlinx.coroutines.flow.Flow

class WalletRepository(private val dao: WalletDao) {
    val transactions: Flow<List<WalletTransaction>> = dao.observeTransactions()
    val budgets: Flow<List<CategoryBudget>> = dao.observeBudgets()
    suspend fun add(item: WalletTransaction) = dao.insert(item)
    suspend fun update(item: WalletTransaction) = dao.update(item)
    suspend fun delete(item: WalletTransaction) = dao.delete(item)
    suspend fun setBudget(category: String, paise: Long) = dao.setBudget(CategoryBudget(category, paise))
    suspend fun deleteBudget(category: String) = dao.deleteBudget(category)
    suspend fun restore(items: List<WalletTransaction>, limits: List<CategoryBudget>) {
        require(items.all { it.amountPaise > 0 })
        require(limits.all { it.limitPaise > 0 })
        dao.clearTransactions()
        dao.clearBudgets()
        if (items.isNotEmpty()) dao.insertAll(items)
        if (limits.isNotEmpty()) dao.insertBudgets(limits)
    }
}
