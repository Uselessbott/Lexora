package com.lexora.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CollectionEntity::class, VocabEntryEntity::class, ReviewRecordEntity::class],
    version = 2,
    exportSchema = true
)
abstract class LexoraDatabase : RoomDatabase() {
    abstract fun collectionDao(): CollectionDao
    abstract fun entryDao(): EntryDao
    abstract fun reviewRecordDao(): ReviewRecordDao

    companion object {
        @Volatile
        private var INSTANCE: LexoraDatabase? = null

        /**
         * Versioned migrations. Never use destructive fallback.
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN isLearned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE entries SET isLearned = 1 WHERE status != 'NEW'")
            }
        }

        private val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2
        )

        fun getInstance(context: Context): LexoraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LexoraDatabase::class.java,
                    "lexora.db"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
