package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "user_settings")
data class SettingsEntity(
  @PrimaryKey val id: Int = 1,
  val openingBalance: Double = 0.0,
  val currencySymbol: String = "৳",
  val expenseCategoriesJson: String = "",
  val incomeCategoriesJson: String = "",
  val themeId: String = "auto",
  val customBgHex: String = "#F5F4EF",
  val customAccHex: String = "#1F5F4A",
  val cycleStartDay: Int = 25,
)

@Entity(tableName = "transactions")
data class TransactionEntity(
  @PrimaryKey val id: String,
  val type: String,
  val date: String,
  val category: String,
  val amount: Double,
  val note: String,
  val clientTs: Long,
)

@Entity(tableName = "notes")
data class NoteEntity(
  @PrimaryKey val id: String,
  val noteType: String,
  val title: String,
  val body: String,
  val itemsJson: String,
  val photosJson: String,
  val sortOrderTs: Long,
)

@Entity(tableName = "contact_profile")
data class ProfileEntity(
  @PrimaryKey val id: Int = 1,
  val photoBase64: String = "",
  val firstName: String = "",
  val lastName: String = "",
  val dob: String = "",
  val phonesJson: String = "",
  val addressLinesJson: String = "",
  val workLinesJson: String = "",
  val socialsJson: String = "",
  val extrasJson: String = "",
)

@Dao
interface ExpenseDao {
  @Query("SELECT * FROM user_settings WHERE id = 1 LIMIT 1")
  fun observeSettings(): Flow<SettingsEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSettings(entity: SettingsEntity)

  @Query("SELECT * FROM transactions ORDER BY date DESC, clientTs DESC")
  fun observeTransactions(): Flow<List<TransactionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTransaction(entity: TransactionEntity)

  @Query("DELETE FROM transactions WHERE id = :id")
  suspend fun deleteTransaction(id: String)

  @Query("UPDATE transactions SET category = :newName WHERE type = :type AND category = :oldName")
  suspend fun renameTransactionCategory(type: String, oldName: String, newName: String)

  @Query("SELECT * FROM notes ORDER BY sortOrderTs DESC")
  fun observeNotes(): Flow<List<NoteEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertNote(entity: NoteEntity)

  @Query("DELETE FROM notes WHERE id = :id")
  suspend fun deleteNote(id: String)

  @Query("SELECT * FROM contact_profile WHERE id = 1 LIMIT 1")
  fun observeProfile(): Flow<ProfileEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProfile(entity: ProfileEntity)

  @Query("DELETE FROM transactions")
  suspend fun deleteAllTransactions()

  @Query("DELETE FROM notes")
  suspend fun deleteAllNotes()

  @Query("DELETE FROM contact_profile")
  suspend fun deleteAllProfiles()

  @Query("DELETE FROM user_settings")
  suspend fun deleteAllSettings()

  @androidx.room.Transaction
  suspend fun resetAllData() {
    deleteAllTransactions()
    deleteAllNotes()
    deleteAllProfiles()
    deleteAllSettings()
  }
}

@Database(
  entities = [
    SettingsEntity::class,
    TransactionEntity::class,
    NoteEntity::class,
    ProfileEntity::class,
  ],
  version = 2,
  exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun expenseDao(): ExpenseDao

  companion object {
    @Volatile
    private var INSTANCE: AppDatabase? = null

    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE user_settings ADD COLUMN cycleStartDay INTEGER NOT NULL DEFAULT 25")
      }
    }

    fun getInstance(context: Context): AppDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          AppDatabase::class.java,
          "expense_tracker.db",
        )
          .addMigrations(MIGRATION_1_2)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
