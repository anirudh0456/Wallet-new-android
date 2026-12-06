package com.wallet.expensetracker

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wallet.expensetracker.data.WalletDatabase
import com.wallet.expensetracker.data.WalletRepository
import com.wallet.expensetracker.data.monthKey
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

    @Test
    fun restoresV1AndV2BackupsToRoomWithMonthSpecificBudgets() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WalletDatabase::class.java).build()
        try {
            val repository = WalletRepository(database)
            val v1 = """
                {"format":"wallet-backup","version":1,
                 "transactions":[{"id":7,"title":"Tea","amountPaise":1250,"category":"Food",
                 "type":"Expense","paymentMethod":"Cash","dateMillis":1735689600000,"note":"legacy"}],
                 "budgets":[{"category":"Food","limitPaise":50000}]}
            """.trimIndent()
            val (v1Transactions, v1Budgets) = parseBackup(v1)
            repository.restore(v1Transactions, v1Budgets)
            val restoredV1 = database.walletDao().observeTransactions().first()
            assertEquals(1, restoredV1.size)
            assertEquals("Tea", restoredV1.single().title)
            assertEquals(1250L, restoredV1.single().amountPaise)
            val restoredLegacyBudget = database.walletDao().observeBudgets().first().single()
            assertEquals(monthKey(), restoredLegacyBudget.monthKey)
            assertEquals(50000L, restoredLegacyBudget.limitPaise)

            val v2Transactions = listOf(
                WalletTransaction(id = 22, title = "Groceries", amountPaise = 234567,
                    category = "Food", type = "Expense", paymentMethod = "UPI",
                    dateMillis = 1735689600000, note = "market")
            )
            val v2Budgets = listOf(
                CategoryBudget("Food", "2026-11", 800000),
                CategoryBudget("Food", "2026-12", 900000)
            )
            val v2 = createBackup(v2Transactions, v2Budgets)
            val (parsedTransactions, parsedBudgets) = parseBackup(v2)
            repository.restore(parsedTransactions, parsedBudgets)
            assertEquals(v2Transactions, database.walletDao().observeTransactions().first())
            assertEquals(v2Budgets.toSet(), database.walletDao().observeBudgets().first().toSet())
        } finally {
            database.close()
        }
    }

    @Test
    fun invalidAndFailedRestoresPreserveExistingTransactionsAndBudgets() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, WalletDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = database.walletDao()
            val repository = WalletRepository(database)
            dao.insert(WalletTransaction(title = "Existing record", amountPaise = 76543,
                category = "Food", type = "Expense", paymentMethod = "Cash",
                dateMillis = 1735689600000, note = "must remain"))
            dao.setBudget(CategoryBudget("Food", monthKey(), 50000))

            val invalidPayment = WalletTransaction(id = 22, title = "Bad card entry", amountPaise = 100,
                category = "Food", type = "Expense", paymentMethod = "Card", dateMillis = 1735689600000)
            var rejected = false
            try {
                repository.restore(listOf(invalidPayment), emptyList())
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertTrue("Unsupported payment method must be rejected", rejected)
            assertEquals("Existing record", dao.observeTransactions().first().single().title)
            assertEquals(76543L, dao.observeTransactions().first().single().amountPaise)

            val duplicateOne = invalidPayment.copy(id = 99, paymentMethod = "UPI", title = "Duplicate one")
            val duplicateTwo = duplicateOne.copy(title = "Duplicate two")
            rejected = false
            try {
                repository.restore(listOf(duplicateOne, duplicateTwo), emptyList())
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertTrue("Duplicate transaction IDs must be rejected", rejected)
            assertEquals("Existing record", dao.observeTransactions().first().single().title)

            // Force an insert failure after the repository has begun its replacement transaction.
            database.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER fail_wallet_restore BEFORE INSERT ON transactions BEGIN SELECT RAISE(ABORT, 'forced restore failure'); END"
            )
            rejected = false
            try {
                repository.restore(
                    listOf(WalletTransaction(title = "Replacement", amountPaise = 100,
                        category = "Food", type = "Expense", paymentMethod = "UPI",
                        dateMillis = 1735689600000)),
                    emptyList()
                )
            } catch (_: Exception) {
                rejected = true
            }
            assertTrue("Database insert failure must abort restore", rejected)
            val retainedTransactions = dao.observeTransactions().first()
            assertEquals(1, retainedTransactions.size)
            assertEquals("Existing record", retainedTransactions.single().title)
            assertEquals(76543L, retainedTransactions.single().amountPaise)
            val retainedBudget = dao.observeBudgets().first().single()
            assertEquals(50000L, retainedBudget.limitPaise)
        } finally {
            database.close()
        }
    }

    @Test
    fun parserRejectsInvalidAmountsAndUnsupportedPaymentMethods() {
        val invalidAmount = """
            {"format":"wallet-backup","version":1,
             "transactions":[{"id":1,"title":"Bad","amountPaise":0,"category":"Food",
             "type":"Expense","paymentMethod":"Cash","dateMillis":1735689600000}],
             "budgets":[]}
        """.trimIndent()
        val invalidMethod = """
            {"format":"wallet-backup","version":1,
             "transactions":[{"id":1,"title":"Bad","amountPaise":100,"category":"Food",
             "type":"Expense","paymentMethod":"Card","dateMillis":1735689600000}],
             "budgets":[]}
        """.trimIndent()
        assertTrue(runCatching { parseBackup(invalidAmount) }.isFailure)
        assertTrue(runCatching { parseBackup(invalidMethod) }.isFailure)
    }

}
