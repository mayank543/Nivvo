package com.example.scout.ui.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.scout.ScoutApplication
import com.example.scout.data.ai.SecretKeyStore
import com.example.scout.data.alerts.ScoutNotifier
import com.example.scout.data.extraction.HttpProductPageFetcher
import com.example.scout.data.ingestion.NotificationDiagnostics
import com.example.scout.data.repository.InMemoryDealFeedbackRepository
import com.example.scout.data.repository.InMemoryDealRepository
import com.example.scout.data.repository.InMemoryItemEmbeddingRepository
import com.example.scout.data.repository.InMemoryLlmCacheRepository
import com.example.scout.data.repository.InMemoryLlmLabelRepository
import com.example.scout.data.repository.InMemoryLlmUsageRepository
import com.example.scout.data.repository.InMemoryPreferenceEventRepository
import com.example.scout.data.repository.InMemoryPreferenceModelRepository
import com.example.scout.data.repository.InMemoryPriceHistoryRepository
import com.example.scout.data.repository.InMemorySharedItemRepository
import com.example.scout.data.repository.InMemoryWishlistRepository
import com.example.scout.domain.extraction.ProductEnricher
import com.example.scout.domain.ingestion.IngestRawDealUseCase
import com.example.scout.domain.model.AlertThreshold
import com.example.scout.domain.model.UserPreferences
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
import com.example.scout.ui.home.HomeRoute
import com.example.scout.ui.home.HomeViewModel
import com.example.scout.ui.intelligence.PriceIntelligenceRoute
import com.example.scout.ui.intelligence.PriceIntelligenceViewModel
import com.example.scout.ui.settings.SettingsRoute
import com.example.scout.ui.settings.SettingsViewModel
import com.example.scout.ui.theme.ScoutTheme
import com.example.scout.ui.wishlist.WishlistRoute
import com.example.scout.ui.wishlist.WishlistViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

@Composable
fun ScoutApp(
    navController: NavHostController = rememberNavController(),
    wishlistRepository: WishlistRepository = rememberDefaultWishlistRepository(),
    dealRepository: DealRepository = rememberDefaultDealRepository(),
    priceHistoryRepository: PriceHistoryRepository = rememberDefaultPriceHistoryRepository(),
    dealFeedbackRepository: DealFeedbackRepository = rememberDefaultFeedbackRepository(),
    preferenceEventRepository: PreferenceEventRepository = rememberDefaultPreferenceEventRepository(),
    sharedItemRepository: SharedItemRepository = rememberDefaultSharedItemRepository(),
    itemEmbeddingRepository: ItemEmbeddingRepository = rememberDefaultItemEmbeddingRepository(),
    preferenceModelRepository: PreferenceModelRepository = rememberDefaultPreferenceModelRepository(),
    llmCacheRepository: LlmCacheRepository = rememberDefaultLlmCacheRepository(),
    llmLabelRepository: LlmLabelRepository = rememberDefaultLlmLabelRepository(),
    llmUsageRepository: LlmUsageRepository = rememberDefaultLlmUsageRepository(),
    secretKeyStore: SecretKeyStore? = rememberDefaultSecretKeyStore(),
    ingestRawDealUseCase: IngestRawDealUseCase = rememberDefaultIngestUseCase(dealRepository),
    productEnricher: ProductEnricher = rememberDefaultProductEnricher(),
    userPreferencesRepository: UserPreferencesRepository = rememberDefaultPreferencesRepository(),
    notifier: ScoutNotifier? = rememberDefaultNotifier(),
    notificationDiagnostics: NotificationDiagnostics = rememberDefaultDiagnostics(),
    externalStatusMessage: String? = null,
    onExternalStatusShown: () -> Unit = {}
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    LaunchedEffect(externalStatusMessage) {
        if (externalStatusMessage != null) {
            navigateToTopLevel(navController, ScoutDestination.HOME)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                ScoutDestination.entries.forEach { destination ->
                    val selected = if (currentDestination == null) {
                        destination == ScoutDestination.HOME
                    } else {
                        currentDestination.hierarchy.any { it.route == destination.route }
                    }
                    val label = stringResource(destination.labelRes)
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateToTopLevel(navController, destination) },
                        icon = {
                            Icon(
                                painter = painterResource(
                                    if (selected) destination.selectedIconRes else destination.unselectedIconRes
                                ),
                                contentDescription = label
                            )
                        },
                        label = { Text(text = label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ScoutDestination.HOME.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            composable(ScoutDestination.HOME.route) {
                val viewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.factory(
                        dealRepository = dealRepository,
                        wishlistRepository = wishlistRepository,
                        priceHistoryRepository = priceHistoryRepository,
                        feedbackRepository = dealFeedbackRepository,
                        preferencesRepository = userPreferencesRepository,
                        ingestRawDealUseCase = ingestRawDealUseCase,
                        productEnricher = productEnricher,
                        notifier = notifier,
                        preferenceEventRepository = preferenceEventRepository,
                        sharedItemRepository = sharedItemRepository,
                        itemEmbeddingRepository = itemEmbeddingRepository,
                        preferenceModelRepository = preferenceModelRepository,
                        llmLabelRepository = llmLabelRepository
                    )
                )
                HomeRoute(
                    viewModel = viewModel,
                    onOpenWishlist = {
                        navigateToTopLevel(navController, ScoutDestination.WISHLIST)
                    },
                    externalStatusMessage = externalStatusMessage,
                    onExternalStatusShown = onExternalStatusShown
                )
            }
            composable(ScoutDestination.WISHLIST.route) {
                val viewModel: WishlistViewModel = viewModel(
                    factory = WishlistViewModel.factory(wishlistRepository)
                )
                WishlistRoute(viewModel = viewModel)
            }
            composable(ScoutDestination.INTELLIGENCE.route) {
                val viewModel: PriceIntelligenceViewModel = viewModel(
                    factory = PriceIntelligenceViewModel.factory(priceHistoryRepository)
                )
                PriceIntelligenceRoute(viewModel = viewModel)
            }
            composable(ScoutDestination.SETTINGS.route) {
                val viewModel: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.factory(
                        preferencesRepository = userPreferencesRepository,
                        preferenceEventRepository = preferenceEventRepository,
                        sharedItemRepository = sharedItemRepository,
                        preferenceModelRepository = preferenceModelRepository,
                        llmCacheRepository = llmCacheRepository,
                        llmLabelRepository = llmLabelRepository,
                        llmUsageRepository = llmUsageRepository,
                        secretKeyStore = secretKeyStore,
                        dealRepository = dealRepository
                    )
                )
                SettingsRoute(
                    viewModel = viewModel,
                    diagnostics = notificationDiagnostics
                )
            }
        }
    }
}

@Composable
private fun rememberDefaultWishlistRepository(): WishlistRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) { app?.appContainer?.wishlistRepository ?: InMemoryWishlistRepository() }
}

@Composable
private fun rememberDefaultDealRepository(): DealRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) { app?.appContainer?.dealRepository ?: InMemoryDealRepository() }
}

@Composable
private fun rememberDefaultPriceHistoryRepository(): PriceHistoryRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) {
        app?.appContainer?.priceHistoryRepository ?: InMemoryPriceHistoryRepository()
    }
}

@Composable
private fun rememberDefaultFeedbackRepository(): DealFeedbackRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) {
        app?.appContainer?.dealFeedbackRepository ?: InMemoryDealFeedbackRepository()
    }
}

@Composable
private fun rememberDefaultPreferenceEventRepository(): PreferenceEventRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) {
        app?.appContainer?.preferenceEventRepository ?: InMemoryPreferenceEventRepository()
    }
}

@Composable
private fun rememberDefaultSharedItemRepository(): SharedItemRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) {
        app?.appContainer?.sharedItemRepository ?: InMemorySharedItemRepository()
    }
}

@Composable
private fun rememberDefaultItemEmbeddingRepository(): ItemEmbeddingRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) {
        app?.appContainer?.itemEmbeddingRepository ?: InMemoryItemEmbeddingRepository()
    }
}

@Composable
private fun rememberDefaultPreferenceModelRepository(): PreferenceModelRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) {
        app?.appContainer?.preferenceModelRepository ?: InMemoryPreferenceModelRepository()
    }
}

@Composable
private fun rememberDefaultLlmCacheRepository(): LlmCacheRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) {
        app?.appContainer?.llmCacheRepository ?: InMemoryLlmCacheRepository()
    }
}

@Composable
private fun rememberDefaultLlmLabelRepository(): LlmLabelRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) {
        app?.appContainer?.llmLabelRepository ?: InMemoryLlmLabelRepository()
    }
}

@Composable
private fun rememberDefaultLlmUsageRepository(): LlmUsageRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) {
        app?.appContainer?.llmUsageRepository ?: InMemoryLlmUsageRepository()
    }
}

@Composable
private fun rememberDefaultSecretKeyStore(): SecretKeyStore? {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) { app?.appContainer?.secretKeyStore }
}

@Composable
private fun rememberDefaultIngestUseCase(dealRepository: DealRepository): IngestRawDealUseCase {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app, dealRepository) {
        app?.appContainer?.ingestRawDealUseCase ?: IngestRawDealUseCase(dealRepository)
    }
}

@Composable
private fun rememberDefaultProductEnricher(): ProductEnricher {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) {
        app?.appContainer?.productEnricher ?: ProductEnricher(HttpProductPageFetcher())
    }
}

@Composable
private fun rememberDefaultPreferencesRepository(): UserPreferencesRepository {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) {
        app?.appContainer?.userPreferencesRepository ?: PreviewUserPreferencesRepository()
    }
}

@Composable
private fun rememberDefaultNotifier(): ScoutNotifier? {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) { app?.appContainer?.notifier }
}

@Composable
private fun rememberDefaultDiagnostics(): NotificationDiagnostics {
    val app = LocalContext.current.applicationContext as? ScoutApplication
    return remember(app) { app?.appContainer?.notificationDiagnostics ?: NotificationDiagnostics() }
}

private class PreviewUserPreferencesRepository : UserPreferencesRepository {
    private val state = MutableStateFlow(UserPreferences())
    override fun observe(): Flow<UserPreferences> = state
    override suspend fun setNotificationIngestionEnabled(enabled: Boolean) {
        state.update { it.copy(notificationIngestionEnabled = enabled) }
    }
    override suspend fun setPackageMonitored(packageName: String, monitored: Boolean) {
        state.update { current ->
            val updated = if (monitored) current.monitoredPackages + packageName
            else current.monitoredPackages - packageName
            current.copy(monitoredPackages = updated)
        }
    }
    override suspend fun setAlertsEnabled(enabled: Boolean) {
        state.update { it.copy(alertsEnabled = enabled) }
    }
    override suspend fun setAlertThreshold(threshold: AlertThreshold) {
        state.update { it.copy(alertThreshold = threshold) }
    }
    override suspend fun setHideWomensAndKids(enabled: Boolean) {
        state.update { it.copy(hideWomensAndKids = enabled) }
    }
    override suspend fun setHideUnrelatedCategories(enabled: Boolean) {
        state.update { it.copy(hideUnrelatedCategories = enabled) }
    }
    override suspend fun recordAlertSent(fingerprint: String) {
        state.update { it.copy(alertedFingerprints = (it.alertedFingerprints + fingerprint).takeLast(300)) }
    }
    override suspend fun archiveDealIds(dealIds: List<String>) {
        state.update { current ->
            val updated = (current.archivedDealIds.filterNot { it in dealIds } + dealIds.distinct()).takeLast(300)
            current.copy(archivedDealIds = updated)
        }
    }
    override suspend fun restoreDealIds(dealIds: List<String>) {
        val toRemove = dealIds.toSet()
        state.update { current ->
            current.copy(archivedDealIds = current.archivedDealIds.filterNot { it in toRemove })
        }
    }
    override suspend fun setPreferenceLearningEnabled(enabled: Boolean) {
        state.update { it.copy(preferenceLearningEnabled = enabled) }
    }
    override suspend fun setLearnedKeyHidden(key: String, hidden: Boolean) {
        state.update { current ->
            val updated = if (hidden) (current.hiddenLearnedKeys + key).distinct()
            else current.hiddenLearnedKeys.filterNot { it == key }
            current.copy(hiddenLearnedKeys = updated)
        }
    }
    override suspend fun setManualLearnedOverride(key: String, weight: Double?) {
        state.update { current ->
            val updated = if (weight != null) current.manualLearnedOverrides + (key to weight)
            else current.manualLearnedOverrides - key
            current.copy(manualLearnedOverrides = updated)
        }
    }
    override suspend fun setLlmFallbackEnabled(enabled: Boolean) {
        state.update { it.copy(llmFallbackEnabled = enabled) }
    }
    override suspend fun setLlmCloudEnabled(enabled: Boolean) {
        state.update { it.copy(llmCloudEnabled = enabled) }
    }
    override suspend fun setGeminiModelName(modelName: String) {
        state.update { it.copy(geminiModelName = modelName.trim().ifEmpty { UserPreferences.DEFAULT_GEMINI_MODEL }) }
    }
    override suspend fun setLlmDailyCap(cap: Int) {
        state.update { it.copy(llmDailyCap = cap.coerceIn(1, 500)) }
    }
}

private fun navigateToTopLevel(
    navController: NavHostController,
    destination: ScoutDestination
) {
    navController.navigate(destination.route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@Preview(showBackground = true)
@Composable
private fun ScoutAppPreview() {
    ScoutTheme(dynamicColor = false) {
        ScoutApp()
    }
}
