package com.example.scout.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        WishlistItemEntity::class,
        RawDealEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class ScoutDatabase : RoomDatabase() {

    abstract fun wishlistDao(): WishlistDao
    abstract fun rawDealDao(): RawDealDao

    companion object {
        const val DATABASE_NAME = "scout.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `raw_deals` (
                        `id` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `source_package` TEXT,
                        `raw_title` TEXT,
                        `raw_text` TEXT NOT NULL,
                        `extracted_url` TEXT,
                        `normalized_url` TEXT,
                        `fingerprint` TEXT NOT NULL,
                        `received_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS `index_raw_deals_fingerprint`
                    ON `raw_deals` (`fingerprint`)
                    """.trimIndent()
                )
            }
        }

        fun create(context: Context): ScoutDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ScoutDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
