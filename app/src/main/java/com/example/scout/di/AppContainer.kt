package com.example.scout.di

import android.content.Context
import com.example.scout.data.extraction.HttpProductPageFetcher
import com.example.scout.data.local.db.ScoutDatabase
import com.example.scout.data.local.prefs.DataStoreUserPreferencesRepository
import com.example.scout.data.repository.RoomDealRepository
import com.example.scout.data.repository.RoomWishlistRepository
import com.example.scout.domain.extraction.ProductEnricher
import com.example.scout.domain.ingestion.IngestRawDealUseCase
import com.example.scout.domain.repository.DealRepository
import com.example.scout.domain.repository.UserPreferencesRepository
import com.example.scout.domain.repository.WishlistRepository

/**
 * Manual dependency container for Scout.
 *
 * Repositories and services are wired here incrementally across milestones.
 */
class AppContainer(context: Context) {
    private val database: ScoutDatabase = ScoutDatabase.create(context)

    val wishlistRepository: WishlistRepository = RoomWishlistRepository(database.wishlistDao())
    val dealRepository: DealRepository = RoomDealRepository(
        dao = database.rawDealDao(),
        enrichmentDao = database.dealEnrichmentDao()
    )
    val ingestRawDealUseCase: IngestRawDealUseCase = IngestRawDealUseCase(dealRepository)
    val productEnricher: ProductEnricher = ProductEnricher(HttpProductPageFetcher())
    val userPreferencesRepository: UserPreferencesRepository =
        DataStoreUserPreferencesRepository(context.applicationContext)
}
