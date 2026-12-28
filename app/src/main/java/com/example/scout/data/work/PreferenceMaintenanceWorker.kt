package com.example.scout.data.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.scout.ScoutApplication
import com.example.scout.data.ai.GeminiNanoProvider
import com.example.scout.data.ai.GeminiRestClient
import com.example.scout.data.ai.MlKitEmbeddingProvider
import com.example.scout.data.ai.SecretKeyStore
import com.example.scout.domain.extraction.DealEntityExtractor
import com.example.scout.domain.learning.ClassifierWeights
import com.example.scout.domain.learning.DealPayloadSanitizer
import com.example.scout.domain.learning.HashedTokenEmbeddingProvider
import com.example.scout.domain.learning.ItemEmbedding
import com.example.scout.domain.learning.LabeledTrainingExample
import com.example.scout.domain.learning.LlmFallbackOrchestrator
import com.example.scout.domain.learning.LocalEmbeddingProvider
import com.example.scout.domain.learning.LocalPreferenceClassifier
import com.example.scout.domain.learning.ModelKind
import com.example.scout.domain.learning.PreferenceEventType
import com.example.scout.domain.learning.PreferenceFeatures
import com.example.scout.domain.learning.PreferenceModelState
import com.example.scout.domain.learning.PreferenceProfileBuilder
import com.example.scout.domain.learning.PreferenceRanker
import com.example.scout.domain.learning.SharedItemIntent
import com.example.scout.domain.learning.VectorMath
import com.example.scout.domain.matching.DealMatcher
import com.example.scout.domain.repository.LlmCacheRepository
import com.example.scout.domain.repository.LlmLabelRepository
import com.example.scout.domain.repository.LlmUsageRepository
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Battery-conscious background job that:
 * 1. Indexes missing deal & shared-item embeddings (preferring ML Kit EmbeddingGemma when
 *    AICore is ready, otherwise offline [HashedTokenEmbeddingProvider]).
 * 2. Rebuilds the recency-decayed rule profile from append-only `preference_events`.
 * 3. Retrains the small on-device logistic regression classifier and promotes weights ONLY if
 *    validation accuracy beats or matches the currently active model.
 */
class PreferenceMaintenanceWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ScoutApplication ?: return Result.success()
        val container = app.appContainer

        return try {
            val prefs = container.userPreferencesRepository.observe().first()
            if (!prefs.preferenceLearningEnabled) return Result.success()

            runMaintenancePass(
                dealRepo = container.dealRepository,
                eventRepo = container.preferenceEventRepository,
                sharedRepo = container.sharedItemRepository,
                embeddingRepo = container.itemEmbeddingRepository,
                modelRepo = container.preferenceModelRepository,
                wishlistRepo = container.wishlistRepository,
                llmCacheRepo = container.llmCacheRepository,
                llmLabelRepo = container.llmLabelRepository,
                llmUsageRepo = container.llmUsageRepository,
                secretKeyStore = container.secretKeyStore,
                hiddenKeys = prefs.hiddenLearnedKeys.toSet(),
                manualOverrides = prefs.manualLearnedOverrides,
                llmFallbackEnabled = prefs.llmFallbackEnabled,
                llmCloudEnabled = prefs.llmCloudEnabled,
                geminiModelName = prefs.geminiModelName,
                llmDailyCap = prefs.llmDailyCap,
                nowEpochMillis = System.currentTimeMillis()
            )
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    private suspend fun runMaintenancePass(
        dealRepo: com.example.scout.domain.repository.DealRepository,
        eventRepo: com.example.scout.domain.repository.PreferenceEventRepository,
        sharedRepo: com.example.scout.domain.repository.SharedItemRepository,
        embeddingRepo: com.example.scout.domain.repository.ItemEmbeddingRepository,
        modelRepo: com.example.scout.domain.repository.PreferenceModelRepository,
        wishlistRepo: com.example.scout.domain.repository.WishlistRepository,
        llmCacheRepo: LlmCacheRepository,
        llmLabelRepo: LlmLabelRepository,
        llmUsageRepo: LlmUsageRepository,
        secretKeyStore: SecretKeyStore,
        hiddenKeys: Set<String>,
        manualOverrides: Map<String, Double>,
        llmFallbackEnabled: Boolean,
        llmCloudEnabled: Boolean,
        geminiModelName: String,
        llmDailyCap: Int,
        nowEpochMillis: Long
    ) {
        val mlKitProvider = MlKitEmbeddingProvider()
        val fallbackProvider = HashedTokenEmbeddingProvider()
        val usingMlKit = mlKitProvider.tryAcquire()
        val provider: LocalEmbeddingProvider = if (usingMlKit) mlKitProvider else fallbackProvider

        try {
            val deals = dealRepo.observeRecent(limit = 200).first()
            val enrichments = dealRepo.observeEnrichments().first()
            val sharedItems = sharedRepo.observeAll().first()
            val events = eventRepo.observeRecent(limit = 500).first()
            val wishlist = wishlistRepo.observeAll().first()

            val activeSig = provider.modelSignature
            val existingEmbeddings = embeddingRepo.observeBySignature(activeSig).first().toMutableMap()

            // Embed deals missing vectors for the active model signature.
            for (deal in deals) {
                if (deal.fingerprint in existingEmbeddings) continue
                val enrichment = enrichments[deal.id]
                val entities = DealEntityExtractor.extract(deal, enrichment)
                val text = listOfNotNull(
                    entities.brand,
                    entities.taxonomy.path.takeIf { it.isNotBlank() },
                    enrichment?.title ?: deal.rawTitle ?: deal.rawText.take(180),
                    entities.materials.joinToString(" ").takeIf { it.isNotBlank() },
                    entities.attributes.joinToString(" ").takeIf { it.isNotBlank() }
                ).joinToString(" ")
                val vector = provider.embedText(text) ?: fallbackProvider.embedText(text)
                val sig = if (usingMlKit) mlKitProvider.modelSignature else fallbackProvider.modelSignature
                val item = ItemEmbedding(deal.fingerprint, sig, vector.size, vector, nowEpochMillis)
                embeddingRepo.upsert(item)
                existingEmbeddings[deal.fingerprint] = item
            }

            // Embed shared reference items (note + tags + URL host).
            for (shared in sharedItems) {
                if (shared.fingerprint in existingEmbeddings) continue
                val text = listOfNotNull(
                    shared.userNote.takeIf { it.isNotBlank() },
                    shared.extractedTags.joinToString(" ").takeIf { it.isNotBlank() },
                    shared.rawUrl
                ).joinToString(" ")
                if (text.isBlank()) continue
                val vector = provider.embedText(text) ?: fallbackProvider.embedText(text)
                val sig = if (usingMlKit) mlKitProvider.modelSignature else fallbackProvider.modelSignature
                val item = ItemEmbedding(shared.fingerprint, sig, vector.size, vector, nowEpochMillis)
                embeddingRepo.upsert(item)
                existingEmbeddings[shared.fingerprint] = item
            }

            // Re-index cleanly if vector signature drifted.
            embeddingRepo.deleteStaleSignatures(provider.modelSignature)

            // Rebuild rule profile from append-only events.
            val profile = PreferenceProfileBuilder.rebuild(
                events = events,
                nowEpochMillis = nowEpochMillis,
                hiddenKeys = hiddenKeys,
                manualOverrides = manualOverrides
            )

            // Prepare positive/negative embedding banks.
            val likedFingerprints = (events.filter {
                it.eventType in setOf(
                    PreferenceEventType.THUMBS_UP,
                    PreferenceEventType.SAVE,
                    PreferenceEventType.PURCHASED
                )
            }.map { it.fingerprint } + sharedItems.filter {
                it.intent == SharedItemIntent.LIKE_STYLE || it.intent == SharedItemIntent.WANT_SIMILAR
            }.map { it.fingerprint }).toSet()

            val dislikedFingerprints = (events.filter {
                it.eventType in setOf(PreferenceEventType.THUMBS_DOWN, PreferenceEventType.DISMISS)
            }.map { it.fingerprint } + sharedItems.filter {
                it.intent == SharedItemIntent.NOT_MY_STYLE
            }.map { it.fingerprint }).toSet()

            // Build labeled training examples for the gated local classifier.
            val dealsByFp = deals.associateBy { it.fingerprint }
            val trainingExamples = events.mapNotNull { event ->
                val label = when (event.eventType) {
                    PreferenceEventType.THUMBS_UP,
                    PreferenceEventType.SAVE,
                    PreferenceEventType.PURCHASED,
                    PreferenceEventType.OPEN -> 1.0
                    PreferenceEventType.THUMBS_DOWN,
                    PreferenceEventType.DISMISS,
                    PreferenceEventType.IGNORE -> 0.0
                    else -> return@mapNotNull null
                }
                val sampleWeight = when (event.eventType) {
                    PreferenceEventType.IGNORE -> 0.2
                    PreferenceEventType.OPEN -> 0.6
                    else -> 1.0
                }
                val meta = PreferenceProfileBuilder.parseMetadata(event.metadataJson)
                val deal = dealsByFp[event.fingerprint]
                val enrichment = deal?.let { enrichments[it.id] }
                val wishlistScore = if (deal != null) {
                    (DealMatcher.evaluate(deal, enrichment, wishlist).score / 100.0).coerceIn(0.0, 1.0)
                } else {
                    0.0
                }
                val candVec = existingEmbeddings[event.fingerprint]?.vector
                val embDelta = if (candVec != null) {
                    val posVecs = (likedFingerprints - event.fingerprint).mapNotNull { existingEmbeddings[it]?.vector }
                    val negVecs = (dislikedFingerprints - event.fingerprint).mapNotNull { existingEmbeddings[it]?.vector }
                    VectorMath.tasteDelta(candVec, posVecs, negVecs)
                } else {
                    0.0
                }

                LabeledTrainingExample(
                    features = PreferenceFeatures(
                        brandWeight = meta["brand"]?.let { profile.brandWeights[it] } ?: 0.0,
                        categoryWeight = meta["category"]?.let { profile.categoryWeights[it] } ?: 0.0,
                        priceBandWeight = meta["priceBand"]?.let { profile.priceBandWeights[it] } ?: 0.0,
                        discountBandWeight = meta["discountBand"]?.let { profile.discountBandWeights[it] } ?: 0.0,
                        genderWeight = meta["gender"]?.let { profile.genderWeights[it] } ?: 0.0,
                        embeddingDelta = embDelta,
                        wishlistMatchScore = wishlistScore,
                        hasVerifiedPrice = if (enrichment?.sellingPriceInr != null) 1.0 else 0.0
                    ),
                    label = label,
                    sampleWeight = sampleWeight,
                    timestampEpochMillis = event.createdAtEpochMillis
                )
            }

            val existingLlmLabels = llmLabelRepo.observeAll().first()

            // Distill clear LLM labels back into local classifier training so future items
            // resolve locally without calling the LLM again.
            val distilledExamples = existingLlmLabels.values.mapNotNull { llmLabel ->
                val label = when {
                    llmLabel.score >= 60.0 -> 1.0
                    llmLabel.score <= 40.0 -> 0.0
                    else -> return@mapNotNull null
                }
                val deal = dealsByFp[llmLabel.fingerprint]
                val enrichment = deal?.let { enrichments[it.id] }
                val wishlistScore = if (deal != null) {
                    (DealMatcher.evaluate(deal, enrichment, wishlist).score / 100.0).coerceIn(0.0, 1.0)
                } else {
                    0.0
                }
                val candVec = existingEmbeddings[llmLabel.fingerprint]?.vector
                val embDelta = if (candVec != null) {
                    val posVecs = (likedFingerprints - llmLabel.fingerprint).mapNotNull { existingEmbeddings[it]?.vector }
                    val negVecs = (dislikedFingerprints - llmLabel.fingerprint).mapNotNull { existingEmbeddings[it]?.vector }
                    VectorMath.tasteDelta(candVec, posVecs, negVecs)
                } else {
                    0.0
                }
                LabeledTrainingExample(
                    features = PreferenceFeatures(
                        brandWeight = llmLabel.brand?.let { profile.brandWeights[it] } ?: 0.0,
                        categoryWeight = llmLabel.category?.let { profile.categoryWeights[it] } ?: 0.0,
                        priceBandWeight = 0.0,
                        discountBandWeight = 0.0,
                        genderWeight = llmLabel.gender?.let { profile.genderWeights[it] } ?: 0.0,
                        embeddingDelta = embDelta,
                        wishlistMatchScore = wishlistScore,
                        hasVerifiedPrice = if (enrichment?.sellingPriceInr != null) 1.0 else 0.0
                    ),
                    label = label,
                    sampleWeight = 0.5,
                    timestampEpochMillis = llmLabel.createdAtEpochMillis
                )
            }

            val currentActiveState = modelRepo.getActive(ModelKind.CLASSIFIER)
            val currentActiveWeights = currentActiveState?.let { ClassifierWeights.fromJson(it.weightsJson) }
            val (candidate, promoted) = LocalPreferenceClassifier.trainAndGate(
                examples = trainingExamples + distilledExamples,
                currentActive = currentActiveWeights
            )
            val effectiveClassifier = if (candidate != null) {
                val state = PreferenceModelState(
                    id = UUID.randomUUID().toString(),
                    kind = ModelKind.CLASSIFIER,
                    weightsJson = candidate.toJson(),
                    validationScore = candidate.validationScore,
                    sampleCount = candidate.sampleCount,
                    isActive = promoted,
                    createdAtEpochMillis = nowEpochMillis
                )
                if (promoted) {
                    modelRepo.promote(state)
                    candidate
                } else {
                    modelRepo.saveCandidate(state)
                    currentActiveWeights
                }
            } else {
                currentActiveWeights
            }

            // Step 6: Optional LLM fallback for still-unclear items (never sends raw notification text).
            if (llmFallbackEnabled) {
                val unclearPayloads = deals.mapNotNull { deal ->
                    if (deal.fingerprint in existingLlmLabels) return@mapNotNull null
                    val enrichment = enrichments[deal.id]
                    val entities = DealEntityExtractor.extract(deal, enrichment)
                    val evaluation = DealMatcher.evaluate(deal, enrichment, wishlist)
                    val candVec = existingEmbeddings[deal.fingerprint]?.vector
                    val embDelta = if (candVec != null && (likedFingerprints.isNotEmpty() || dislikedFingerprints.isNotEmpty())) {
                        val posVecs = (likedFingerprints - deal.fingerprint).mapNotNull { existingEmbeddings[it]?.vector }
                        val negVecs = (dislikedFingerprints - deal.fingerprint).mapNotNull { existingEmbeddings[it]?.vector }
                        if (posVecs.isEmpty() && negVecs.isEmpty()) null
                        else VectorMath.tasteDelta(candVec, posVecs, negVecs)
                    } else {
                        null
                    }
                    val localRank = PreferenceRanker.rankOne(
                        evaluation = evaluation,
                        entities = entities,
                        profile = profile,
                        embeddingDelta = embDelta,
                        classifier = effectiveClassifier,
                        hasVerifiedPrice = enrichment?.sellingPriceInr != null
                    )
                    if (!localRank.needsLlm) return@mapNotNull null
                    DealPayloadSanitizer.buildPayload(
                        fingerprint = deal.fingerprint,
                        candidateTitle = enrichment?.title ?: deal.rawTitle,
                        enrichment = enrichment,
                        entities = entities
                    )
                }.take(MAX_LLM_ITEMS_PER_RUN)

                if (unclearPayloads.isNotEmpty()) {
                    val nanoProvider = GeminiNanoProvider()
                    val cloudProvider = if (llmCloudEnabled) {
                        GeminiRestClient(secretKeyStore, geminiModelName)
                    } else {
                        null
                    }
                    try {
                        val orchestrator = LlmFallbackOrchestrator(
                            cacheRepo = llmCacheRepo,
                            labelRepo = llmLabelRepo,
                            usageRepo = llmUsageRepo,
                            nanoProvider = nanoProvider,
                            cloudProvider = cloudProvider
                        )
                        orchestrator.run(
                            candidates = unclearPayloads,
                            preferenceSummary = profile.toCompactSummary(),
                            cloudEnabled = llmCloudEnabled,
                            dailyCloudCap = llmDailyCap,
                            dateKey = LocalDate.now().toString(),
                            nowEpochMillis = nowEpochMillis
                        )
                    } finally {
                        nanoProvider.close()
                    }
                }
            }
        } finally {
            mlKitProvider.close()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "scout_preference_maintenance_periodic"
        private const val ONE_TIME_WORK_NAME = "scout_preference_maintenance_once"
        private const val MAX_LLM_ITEMS_PER_RUN = 16

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresCharging(true)
                .setRequiresDeviceIdle(true)
                .build()
            val request = PeriodicWorkRequestBuilder<PreferenceMaintenanceWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val request = OneTimeWorkRequestBuilder<PreferenceMaintenanceWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONE_TIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
