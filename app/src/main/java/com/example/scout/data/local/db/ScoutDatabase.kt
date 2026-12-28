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
        DealEnrichmentEntity::class,
        PriceObservationEntity::class,
        DealFeedbackEntity::class,
        PreferenceEventEntity::class,
        SharedItemEntity::class,
        ItemEmbeddingEntity::class,
        PreferenceModelStateEntity::class,
        LlmCacheEntity::class,
        LlmTagCacheEntity::class,
        LlmLabelEntity::class,
        LlmUsageDailyEntity::class
    ],
    version = 7,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class ScoutDatabase : RoomDatabase() {

    abstract fun wishlistDao(): WishlistDao
    abstract fun rawDealDao(): RawDealDao
    abstract fun dealEnrichmentDao(): DealEnrichmentDao
    abstract fun priceObservationDao(): PriceObservationDao
    abstract fun dealFeedbackDao(): DealFeedbackDao
    abstract fun preferenceEventDao(): PreferenceEventDao
    abstract fun sharedItemDao(): SharedItemDao
    abstract fun itemEmbeddingDao(): ItemEmbeddingDao
    abstract fun preferenceModelStateDao(): PreferenceModelStateDao
    abstract fun llmCacheDao(): LlmCacheDao
    abstract fun llmLabelDao(): LlmLabelDao
    abstract fun llmUsageDao(): LlmUsageDao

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

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `price_observations` (
                        `id` TEXT NOT NULL,
                        `product_key` TEXT NOT NULL,
                        `deal_id` TEXT,
                        `title` TEXT NOT NULL,
                        `retailer` TEXT,
                        `canonical_url` TEXT,
                        `selling_price_inr` REAL NOT NULL,
                        `mrp_inr` REAL,
                        `source` TEXT NOT NULL,
                        `observed_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_price_observations_product_key`
                    ON `price_observations` (`product_key`)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `deal_feedback` (
                        `deal_id` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `updated_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`deal_id`),
                        FOREIGN KEY(`deal_id`) REFERENCES `raw_deals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `preference_events` (
                        `id` TEXT NOT NULL,
                        `item_id` TEXT NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `event_type` TEXT NOT NULL,
                        `signal_strength` TEXT NOT NULL,
                        `intent_scope` TEXT NOT NULL,
                        `rank_at_event` INTEGER,
                        `baseline_rank_at_event` INTEGER,
                        `metadata_json` TEXT NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_preference_events_fingerprint`
                    ON `preference_events` (`fingerprint`)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_preference_events_created_at_epoch_millis`
                    ON `preference_events` (`created_at_epoch_millis`)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shared_items` (
                        `id` TEXT NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `raw_url` TEXT,
                        `local_image_path` TEXT,
                        `user_note` TEXT NOT NULL,
                        `intent` TEXT NOT NULL,
                        `extracted_tags` TEXT NOT NULL,
                        `needs_context` INTEGER NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS `index_shared_items_fingerprint`
                    ON `shared_items` (`fingerprint`)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_shared_items_created_at_epoch_millis`
                    ON `shared_items` (`created_at_epoch_millis`)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `item_embeddings` (
                        `fingerprint` TEXT NOT NULL,
                        `model_signature` TEXT NOT NULL,
                        `dimension` INTEGER NOT NULL,
                        `vector_blob` BLOB NOT NULL,
                        `updated_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`fingerprint`, `model_signature`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `preference_model_state` (
                        `id` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `weights_json` TEXT NOT NULL,
                        `validation_score` REAL NOT NULL,
                        `sample_count` INTEGER NOT NULL,
                        `is_active` INTEGER NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_preference_model_state_kind_is_active`
                    ON `preference_model_state` (`kind`, `is_active`)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `llm_cache` (
                        `request_hash` TEXT NOT NULL,
                        `response_json` TEXT NOT NULL,
                        `provider` TEXT NOT NULL,
                        `model_name` TEXT NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        `expires_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`request_hash`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_llm_cache_expires_at_epoch_millis`
                    ON `llm_cache` (`expires_at_epoch_millis`)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `llm_tag_cache` (
                        `normalized_key` TEXT NOT NULL,
                        `brand` TEXT,
                        `category` TEXT,
                        `gender` TEXT,
                        `style_tags` TEXT NOT NULL,
                        `updated_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`normalized_key`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `llm_labels` (
                        `fingerprint` TEXT NOT NULL,
                        `score` REAL NOT NULL,
                        `confidence` REAL NOT NULL,
                        `reason` TEXT NOT NULL,
                        `provider` TEXT NOT NULL,
                        `model_name` TEXT NOT NULL,
                        `brand` TEXT,
                        `category` TEXT,
                        `gender` TEXT,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`fingerprint`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `llm_usage_daily` (
                        `date_key` TEXT NOT NULL,
                        `nano_calls` INTEGER NOT NULL,
                        `cloud_calls` INTEGER NOT NULL,
                        `cache_hits` INTEGER NOT NULL,
                        `failed_calls` INTEGER NOT NULL,
                        `items_evaluated` INTEGER NOT NULL,
                        PRIMARY KEY(`date_key`)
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
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7
                )
                .build()
    }
}
