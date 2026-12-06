package com.wallet.expensetracker

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wallet.expensetracker.data.CategoryBudget
import com.wallet.expensetracker.data.WalletDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(AndroidJUnit4::class)
class BudgetMigrationTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "budget-migration-test.db"

    @After
    fun cleanUp() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun migratesRealVersionTwoDatabaseAndKeepsMoneyAndTransactionsExact() = runBlocking {
        context.deleteDatabase(databaseName)
        createVersionTwoDatabase(includeBudgetTable = true)

        val database = Room.databaseBuilder(context, WalletDatabase::class.java, databaseName)
            .addMigrations(WalletDatabase.MIGRATION_2_3)
            .build()

        try {
            val transactions = database.walletDao().observeTransactions().first()
            assertEquals(1, transactions.size)
            assertEquals("Legacy salary", transactions.single().title)
            assertEquals(125099L, transactions.single().amountPaise)
            assertEquals("income", transactions.single().type)
            assertEquals(1_735_689_600_000L, transactions.single().dateMillis)

            val currentMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"))
            val previousMonth = LocalDate.now().minusMonths(1).format(DateTimeFormatter.ofPattern("yyyy-MM"))
            val migrated = database.walletDao().observeBudgets().first()
            assertEquals(1, migrated.size)
            assertEquals("Food", migrated.single().category)
            assertEquals(currentMonth, migrated.single().monthKey)
            assertEquals(987654L, migrated.single().limitPaise)

            database.walletDao().setBudget(CategoryBudget("Food", currentMonth, 987654L))
            database.walletDao().setBudget(CategoryBudget("Food", previousMonth, 456789L))
            val monthScoped = database.walletDao().observeBudgets().first()
            assertEquals(2, monthScoped.size)
            assertEquals(setOf(currentMonth, previousMonth), monthScoped.map { it.monthKey }.toSet())
            assertEquals(987654L, monthScoped.single { it.monthKey == currentMonth }.limitPaise)
            assertEquals(456789L, monthScoped.single { it.monthKey == previousMonth }.limitPaise)
        } finally {
            database.close()
        }
    }

    @Test
    fun failedMigrationRollsBackAndLeavesLegacyTransactionsUntouched() {
        context.deleteDatabase(databaseName)
        createVersionTwoDatabase(includeBudgetTable = false)

        val database = Room.databaseBuilder(context, WalletDatabase::class.java, databaseName)
            .addMigrations(WalletDatabase.MIGRATION_2_3)
            .build()

        var failed = false
        try {
            database.openHelper.writableDatabase
        } catch (_: Exception) {
            failed = true
        } finally {
            database.close()
        }
        assertTrue("Malformed legacy schema must fail migration", failed)

        val file = context.getDatabasePath(databaseName)
        val raw = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            assertEquals(2, raw.version)
            raw.rawQuery("SELECT COUNT(*) FROM transactions WHERE title = 'Legacy salary' AND amountPaise = 125099", null).use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
        } finally {
            raw.close()
        }
    }

    private fun createVersionTwoDatabase(includeBudgetTable: Boolean) {
        val file: File = context.getDatabasePath(databaseName)
        file.parentFile?.mkdirs()
        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            raw.execSQL(
                "CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, amountPaise INTEGER NOT NULL, category TEXT NOT NULL, type TEXT NOT NULL, paymentMethod TEXT NOT NULL, dateMillis INTEGER NOT NULL, note TEXT NOT NULL, updatedAtMillis INTEGER NOT NULL DEFAULT 0)"
            )
            raw.execSQL("CREATE INDEX index_transactions_dateMillis ON transactions(dateMillis)")
            raw.execSQL("CREATE INDEX index_transactions_category ON transactions(category)")
            raw.execSQL(
                "INSERT INTO transactions (id, title, amountPaise, category, type, paymentMethod, dateMillis, note, updatedAtMillis) VALUES (41, 'Legacy salary', 125099, 'Salary', 'income', 'UPI', 1735689600000, 'Keep this record', 1735689600001)"
            )
            if (includeBudgetTable) {
                raw.execSQL("CREATE TABLE category_budgets (category TEXT NOT NULL PRIMARY KEY, limitPaise INTEGER NOT NULL)")
                raw.execSQL("INSERT INTO category_budgets (category, limitPaise) VALUES ('Food', 987654)")
            }
            raw.version = 2
        } finally {
            raw.close()
        }
    }
}
