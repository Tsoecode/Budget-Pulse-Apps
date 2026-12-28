package com.budgetpulse.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AccountEntity::class, TransactionEntity::class, BudgetEntity::class,
        GoalEntity::class, NewsEntity::class, RatesCacheEntity::class, NotificationEntity::class,
        CurrencyConversionMarkerEntity::class, PendingTransactionEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun goalDao(): GoalDao
    abstract fun newsDao(): NewsDao
    abstract fun ratesDao(): RatesDao
    abstract fun notificationDao(): NotificationDao
    abstract fun pendingTransactionDao(): PendingTransactionDao
    abstract fun currencyConversionDao(): CurrencyConversionDao

    companion object {
        /** v1 -> v2: adds the notifications table. Existing transactions, accounts, limits and goals are untouched. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS notifications (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "source TEXT NOT NULL, " +
                        "isIncome INTEGER NOT NULL, " +
                        "title TEXT NOT NULL, " +
                        "category TEXT NOT NULL, " +
                        "amount REAL NOT NULL, " +
                        "timestamp INTEGER NOT NULL, " +
                        "isRead INTEGER NOT NULL, " +
                        "transactionId INTEGER)"
                )
            }
        }

        /** v2 -> v3: change account deletion from CASCADE to RESTRICT to protect transaction history. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE transactions_new (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "accountId INTEGER NOT NULL, " +
                        "type TEXT NOT NULL, " +
                        "amount REAL NOT NULL, " +
                        "category TEXT NOT NULL, " +
                        "note TEXT NOT NULL, " +
                        "timestamp INTEGER NOT NULL, " +
                        "source TEXT NOT NULL, " +
                        "externalId TEXT, " +
                        "FOREIGN KEY(accountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT)"
                )
                db.execSQL(
                    "INSERT INTO transactions_new (id, accountId, type, amount, category, note, timestamp, source, externalId) " +
                        "SELECT id, accountId, type, amount, category, note, timestamp, source, externalId FROM transactions"
                )
                db.execSQL("DROP TABLE transactions")
                db.execSQL("ALTER TABLE transactions_new RENAME TO transactions")
                db.execSQL("CREATE INDEX index_transactions_accountId ON transactions(accountId)")
                db.execSQL("CREATE INDEX index_transactions_timestamp ON transactions(timestamp)")
                db.execSQL("CREATE UNIQUE INDEX index_transactions_externalId ON transactions(externalId)")
            }
        }

        /** v3 -> v4: store the publisher homepage so news cards can show the outlet's own logo. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE news ADD COLUMN sourceUrl TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v4 -> v5: durable marker committed atomically with converted monetary rows. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS currency_conversion_marker (id INTEGER NOT NULL PRIMARY KEY, operationId TEXT NOT NULL)")
            }
        }

        /** v5 -> v6: persist Android bank-notification suggestions pending user review. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS pending_transactions (" +
                        "id TEXT NOT NULL PRIMARY KEY, " +
                        "packageName TEXT NOT NULL, " +
                        "appName TEXT NOT NULL, " +
                        "type TEXT NOT NULL, " +
                        "amount REAL NOT NULL, " +
                        "currencyCode TEXT NOT NULL, " +
                        "category TEXT NOT NULL, " +
                        "description TEXT NOT NULL, " +
                        "timestamp INTEGER NOT NULL)"
                )
            }
        }

        /** v6 -> v7: keep the originating installed app package on imported transactions. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN sourcePackage TEXT")
            }
        }

        /** v5 -> v7: migrate through pending transaction support and source app identity. */
        val MIGRATION_5_7 = object : Migration(5, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_5_6.migrate(db)
                MIGRATION_6_7.migrate(db)
            }
        }

        /** v4 -> v7: preserve existing monetary data and add pending scan/source metadata. */
        val MIGRATION_4_7 = object : Migration(4, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_4_5.migrate(db)
                MIGRATION_5_7.migrate(db)
            }
        }

        /** v3 -> v7: preserve existing schema history while applying additive changes. */
        val MIGRATION_3_7 = object : Migration(3, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_4.migrate(db)
                MIGRATION_4_7.migrate(db)
            }
        }

        /** v2 -> v7: apply all intervening migrations to older installs. */
        val MIGRATION_2_7 = object : Migration(2, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3.migrate(db)
                MIGRATION_3_7.migrate(db)
            }
        }

        /** v1 -> v7: apply all intervening migrations to original installs. */
        val MIGRATION_1_7 = object : Migration(1, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_2.migrate(db)
                MIGRATION_2_7.migrate(db)
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "budgetpulse.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .build()
    }
}
