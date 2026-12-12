package com.lexora.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CollectionEntity::class, VocabEntryEntity::class, ReviewRecordEntity::class],
    version = 1,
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
         * Versioned migrations. v1 is the initial schema.
         * Add future migrations here; never use destructive fallback.
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // No-op placeholder for future schema changes. Keep data intact.
            }
        }

        private val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            // MIGRATION_1_2 intentionally not registered until version is bumped.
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
