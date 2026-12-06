package com.wallet.expensetracker

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wallet.expensetracker.data.WalletDatabase
import com.wallet.expensetracker.data.WalletRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import com.wallet.expensetracker.data.CategoryBudget
import com.wallet.expensetracker.data.WalletTransaction
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(AndroidJUnit4::class)
class BackupCompatibilityTest {
    @Test
    fun versionOneBackupRestoresLegacyBudgetsIntoCurrentMonth() {
        val legacy = """
            {
              "format":"wallet-backup",
              "version":1,
              "transactions":[
                {"id":7,"title":"Tea","amountPaise":1250,"category":"Food","type":"Expense","paymentMethod":"Cash","dateMillis":1735689600000,"note":"legacy"}
              ],
              "budgets":[{"category":"Food","limitPaise":50000}]
            }
        """.trimIndent()

        val (transactions, budgets) = parseBackup(legacy)
        val currentMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"))
        assertEquals(1, transactions.size)
        assertEquals(7L, transactions.single().id)
        assertEquals(1250L, transactions.single().amountPaise)
        assertEquals(1, budgets.size)
        assertEquals(currentMonth, budgets.single().monthKey)
        assertEquals(50000L, budgets.single().limitPaise)
    }

    @Test
    fun versionTwoBackupRoundTripsBudgetsForDifferentMonths() {
        val transactions = listOf(
            WalletTransaction(id = 12, title = "Groceries", amountPaise = 234567, category = "Food",
                type = "Expense", paymentMethod = "UPI", dateMillis = 1735689600000, note = "market",
                updatedAtMillis = 1735689600123)
        )
        val budgets = listOf(
            CategoryBudget("Food", "2026-11", 800000),
            CategoryBudget("Food", "2026-12", 900000)
        )

        val backup = createBackup(transactions, budgets)
        assertEquals(2, JSONObject(backup).getInt("version"))
        val (restoredTransactions, restoredBudgets) = parseBackup(backup)
        assertEquals(transactions, restoredTransactions)
        assertEquals(budgets.toSet(), restoredBudgets.toSet())
        assertEquals(2, restoredBudgets.size)
    }

    @Test
    fun csvEscapesQuotesAndKeepsPaisePrecision() {
        val csv = transactionsToCsv(
            listOf(WalletTransaction(title = "Lunch, \"special\"", amountPaise = 12345,
                category = "Food", type = "Expense", paymentMethod = "UPI",
                dateMillis = 1735689600000, note = "with \"friend\""))
        )
        assertTrue(csv.contains("\"Lunch, \"\"special\"\"\""))
        assertTrue(csv.contains("123.45"))
        assertTrue(csv.contains("\"with \"\"friend\"\"\""))
    }
}
