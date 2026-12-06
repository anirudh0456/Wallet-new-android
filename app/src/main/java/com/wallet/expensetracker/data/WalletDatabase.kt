package com.wallet.expensetracker.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "transactions", indices = [Index("dateMillis"), Index("category")])
data class WalletTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amountPaise: Long,
    val category: String,
    val type: String,
    val paymentMethod: String,
    val dateMillis: Long = System.currentTimeMillis(),
    val note: String = "",
    @ColumnInfo(defaultValue = "0") val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "category_budgets", primaryKeys = ["category"])
data class CategoryBudget(val category: String, val limitPaise: Long)

@Dao
interface WalletDao {
    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC")
    fun observeTransactions(): Flow<List<WalletTransaction>>
    @Query("SELECT * FROM transactions WHERE dateMillis BETWEEN :start AND :end ORDER BY dateMillis DESC")
    fun observePeriod(start: Long, end: Long): Flow<List<WalletTransaction>>
    @Insert suspend fun insert(item: WalletTransaction)
    @Update suspend fun update(item: WalletTransaction)
    @Delete suspend fun delete(item: WalletTransaction)
    @Query("SELECT * FROM category_budgets ORDER BY category")
    fun observeBudgets(): Flow<List<CategoryBudget>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun setBudget(item: CategoryBudget)
    @Query("DELETE FROM category_budgets WHERE category = :category")
    suspend fun deleteBudget(category: String)
    @Query("DELETE FROM transactions") suspend fun clearTransactions()
    @Query("DELETE FROM category_budgets") suspend fun clearBudgets()
    @Insert suspend fun insertAll(items: List<WalletTransaction>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertBudgets(items: List<CategoryBudget>)
}

@Database(entities = [WalletTransaction::class, CategoryBudget::class], version = 2, exportSchema = true)
abstract class WalletDatabase : RoomDatabase() {
    abstract fun walletDao(): WalletDao
    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE transactions ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT 0")
            }
        }
        @Volatile private var INSTANCE: WalletDatabase? = null
        fun get(context: Context): WalletDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, WalletDatabase::class.java, "wallet-local.db")
                .addMigrations(MIGRATION_1_2)
                .build().also { INSTANCE = it }
        }
    }
}
