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
        RawDealEntity::class,
        DealEnrichmentEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class ScoutDatabase : RoomDatabase() {

    abstract fun wishlistDao(): WishlistDao
    abstract fun rawDealDao(): RawDealDao
    abstract fun dealEnrichmentDao(): DealEnrichmentDao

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

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `deal_enrichments` (
                        `deal_id` TEXT NOT NULL,
                        `title` TEXT,
                        `brand` TEXT,
                        `category` TEXT,
                        `description` TEXT,
                        `selling_price_inr` REAL,
                        `mrp_inr` REAL,
                        `advertised_discount_percent` INTEGER,
                        `retailer` TEXT,
                        `image_url` TEXT,
                        `canonical_url` TEXT,
                        `source` TEXT NOT NULL,
                        `confidence` TEXT NOT NULL,
                        `provenance` TEXT NOT NULL,
                        `extracted_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`deal_id`),
                        FOREIGN KEY(`deal_id`) REFERENCES `raw_deals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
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
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
