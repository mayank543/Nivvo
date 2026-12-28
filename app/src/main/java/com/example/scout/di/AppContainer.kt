package com.example.scout.di

import android.content.Context
import com.example.scout.data.ai.SecretKeyStore
import com.example.scout.data.alerts.ScoutNotifier
import com.example.scout.data.extraction.HttpProductPageFetcher
import com.example.scout.data.ingestion.NotificationDiagnostics
import com.example.scout.data.local.db.ScoutDatabase
import com.example.scout.data.local.prefs.DataStoreUserPreferencesRepository
import com.example.scout.data.repository.RoomDealFeedbackRepository
import com.example.scout.data.repository.RoomDealRepository
import com.example.scout.data.repository.RoomItemEmbeddingRepository
import com.example.scout.data.repository.RoomLlmCacheRepository
import com.example.scout.data.repository.RoomLlmLabelRepository
import com.example.scout.data.repository.RoomLlmUsageRepository
import com.example.scout.data.repository.RoomPreferenceEventRepository
import com.example.scout.data.repository.RoomPreferenceModelRepository
import com.example.scout.data.repository.RoomPriceHistoryRepository
import com.example.scout.data.repository.RoomSharedItemRepository
import com.example.scout.data.repository.RoomWishlistRepository
import com.example.scout.domain.extraction.ProductEnricher
import com.example.scout.domain.ingestion.IngestRawDealUseCase
import com.example.scout.domain.repository.DealFeedbackRepository
import com.example.scout.domain.repository.DealRepository
import com.example.scout.domain.repository.ItemEmbeddingRepository
import com.example.scout.domain.repository.LlmCacheRepository
import com.example.scout.domain.repository.LlmLabelRepository
import com.example.scout.domain.repository.LlmUsageRepository
import com.example.scout.domain.repository.PreferenceEventRepository
import com.example.scout.domain.repository.PreferenceModelRepository
import com.example.scout.domain.repository.PriceHistoryRepository
import com.example.scout.domain.repository.SharedItemRepository
import com.example.scout.domain.repository.UserPreferencesRepository
import com.example.scout.domain.repository.WishlistRepository

/**
 * Manual dependency container for Scout.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database: ScoutDatabase = ScoutDatabase.create(appContext)

    val wishlistRepository: WishlistRepository = RoomWishlistRepository(database.wishlistDao())
    val dealRepository: DealRepository = RoomDealRepository(
        dao = database.rawDealDao(),
        enrichmentDao = database.dealEnrichmentDao()
    )
    val priceHistoryRepository: PriceHistoryRepository =
        RoomPriceHistoryRepository(database.priceObservationDao())
    val dealFeedbackRepository: DealFeedbackRepository =
        RoomDealFeedbackRepository(database.dealFeedbackDao())
    val preferenceEventRepository: PreferenceEventRepository =
        RoomPreferenceEventRepository(database.preferenceEventDao())
    val sharedItemRepository: SharedItemRepository =
        RoomSharedItemRepository(database.sharedItemDao())
    val itemEmbeddingRepository: ItemEmbeddingRepository =
        RoomItemEmbeddingRepository(database.itemEmbeddingDao())
    val preferenceModelRepository: PreferenceModelRepository =
        RoomPreferenceModelRepository(database.preferenceModelStateDao())
    val llmCacheRepository: LlmCacheRepository =
        RoomLlmCacheRepository(database.llmCacheDao())
    val llmLabelRepository: LlmLabelRepository =
        RoomLlmLabelRepository(database.llmLabelDao())
    val llmUsageRepository: LlmUsageRepository =
        RoomLlmUsageRepository(database.llmUsageDao())
    val secretKeyStore: SecretKeyStore = SecretKeyStore(appContext)
    val ingestRawDealUseCase: IngestRawDealUseCase = IngestRawDealUseCase(dealRepository)
    val productEnricher: ProductEnricher = ProductEnricher(HttpProductPageFetcher())
    val userPreferencesRepository: UserPreferencesRepository =
        DataStoreUserPreferencesRepository(appContext)
    val notifier: ScoutNotifier = ScoutNotifier(appContext)
    val notificationDiagnostics: NotificationDiagnostics = NotificationDiagnostics()
}
