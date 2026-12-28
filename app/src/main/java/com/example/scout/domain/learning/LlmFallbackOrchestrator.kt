package com.example.scout.domain.learning

import com.example.scout.domain.repository.LlmCacheRepository
import com.example.scout.domain.repository.LlmLabelRepository
import com.example.scout.domain.repository.LlmUsageRepository
import kotlinx.coroutines.CancellationException

/**
 * Provider abstraction so unit tests can verify caching, batching, fallback order, and daily caps
 * without network calls or AICore hardware.
 */
interface LlmBatchProvider {
    val provider: LlmProvider
    val modelName: String
    suspend fun isAvailable(): Boolean
    suspend fun evaluateBatch(prompt: String): String?
}

/**
 * Step 6 orchestrator:
 * 1. Reuses tag-only cache (`llm_tag_cache`) to fill missing brand/category/gender tags —
 *    NEVER reuses like/dislike verdicts across similar items.
 * 2. Reuses exact-hash verdict cache (`llm_cache`) when sanitized deal + preference summary match.
 * 3. Batches unresolved items (max 8 per call), tries on-device Gemini Nano first, and falls back
 *    to opt-in Gemini REST only when enabled, key is configured, and daily cap is not exhausted.
 * 4. Strictly schema-validates responses and saves labels for ranking + local classifier training.
 */
class LlmFallbackOrchestrator(
    private val cacheRepo: LlmCacheRepository,
    private val labelRepo: LlmLabelRepository,
    private val usageRepo: LlmUsageRepository,
    private val nanoProvider: LlmBatchProvider? = null,
    private val cloudProvider: LlmBatchProvider? = null,
    private val maxBatchSize: Int = 8,
    private val cacheTtlMillis: Long = 14L * 24L * 60L * 60L * 1000L
) {
    suspend fun run(
        candidates: List<SanitizedDealPayload>,
        preferenceSummary: String,
        cloudEnabled: Boolean,
        dailyCloudCap: Int,
        dateKey: String,
        nowEpochMillis: Long
    ): LlmRunSummary {
        if (candidates.isEmpty()) return LlmRunSummary()
        cacheRepo.pruneExpired(nowEpochMillis)

        var cacheHits = 0
        var nanoCallsUsed = 0
        var cloudCallsUsed = 0
        var labeledCount = 0
        var cappedOut = false

        val unresolved = mutableListOf<Pair<SanitizedDealPayload, String>>()
        val cachedLabels = mutableListOf<LlmLabel>()

        for (rawCandidate in candidates.distinctBy { it.fingerprint }) {
            // 1. Exact-hash verdict cache lookup on the deterministic input request.
            val reqHash = DealPayloadSanitizer.exactRequestHash(rawCandidate, preferenceSummary)
            val exactHit = cacheRepo.getExact(reqHash, nowEpochMillis)
            if (exactHit != null) {
                val decoded = LlmJsonCodec.decodeSingleCacheEntry(exactHit.responseJson)
                if (decoded != null) {
                    cachedLabels.add(
                        LlmLabel(
                            fingerprint = rawCandidate.fingerprint,
                            score = decoded.score,
                            confidence = decoded.confidence,
                            reason = decoded.reason,
                            provider = exactHit.provider,
                            modelName = exactHit.modelName,
                            brand = decoded.brand ?: rawCandidate.brand,
                            category = decoded.category ?: rawCandidate.category,
                            gender = decoded.gender ?: rawCandidate.gender,
                            createdAtEpochMillis = nowEpochMillis
                        )
                    )
                    cacheHits++
                    continue
                }
            }

            // 2. Tag-only cache enrichment before calling any LLM (never reuses verdict/score).
            val tagKey = DealPayloadSanitizer.tagCacheKey(rawCandidate)
            val cachedTags = cacheRepo.getTags(tagKey)
            val enrichedPayload = if (cachedTags != null) {
                rawCandidate.copy(
                    brand = rawCandidate.brand ?: cachedTags.brand,
                    category = rawCandidate.category ?: cachedTags.category,
                    gender = rawCandidate.gender ?: cachedTags.gender
                )
            } else {
                rawCandidate
            }
            unresolved.add(enrichedPayload to reqHash)
        }

        if (cachedLabels.isNotEmpty()) {
            labelRepo.upsertAll(cachedLabels)
            labeledCount += cachedLabels.size
            usageRepo.increment(
                dateKey = dateKey,
                cacheHits = cacheHits,
                itemsEvaluated = cachedLabels.size
            )
        }

        if (unresolved.isEmpty()) {
            return LlmRunSummary(cacheHits = cacheHits, labeledCount = labeledCount)
        }

        // 3. Try on-device Gemini Nano first for all batches.
        val nanoReady = try {
            nanoProvider?.isAvailable() == true
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            false
        }

        val stillUnresolved = mutableListOf<Pair<SanitizedDealPayload, String>>()
        if (nanoReady && nanoProvider != null) {
            for (chunk in unresolved.chunked(maxBatchSize)) {
                val handled = executeChunk(
                    provider = nanoProvider,
                    chunk = chunk,
                    preferenceSummary = preferenceSummary,
                    dateKey = dateKey,
                    nowEpochMillis = nowEpochMillis,
                    isCloud = false
                )
                nanoCallsUsed++
                labeledCount += handled.size
                stillUnresolved.addAll(chunk.filterNot { it.first.fingerprint in handled })
            }
        } else {
            stillUnresolved.addAll(unresolved)
        }

        // 4. Opt-in cloud fallback for items Nano could not handle, respecting daily cap.
        if (stillUnresolved.isNotEmpty() && cloudEnabled && cloudProvider != null) {
            val cloudReady = try {
                cloudProvider.isAvailable()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                false
            }
            if (cloudReady) {
                var currentCloudCalls = usageRepo.getForDate(dateKey).cloudCalls
                for (chunk in stillUnresolved.chunked(maxBatchSize)) {
                    if (currentCloudCalls >= dailyCloudCap) {
                        cappedOut = true
                        break
                    }
                    val handled = executeChunk(
                        provider = cloudProvider,
                        chunk = chunk,
                        preferenceSummary = preferenceSummary,
                        dateKey = dateKey,
                        nowEpochMillis = nowEpochMillis,
                        isCloud = true
                    )
                    currentCloudCalls++
                    cloudCallsUsed++
                    labeledCount += handled.size
                }
            }
        }

        return LlmRunSummary(
            nanoCallsUsed = nanoCallsUsed,
            cloudCallsUsed = cloudCallsUsed,
            cacheHits = cacheHits,
            labeledCount = labeledCount,
            cappedOut = cappedOut
        )
    }

    private suspend fun executeChunk(
        provider: LlmBatchProvider,
        chunk: List<Pair<SanitizedDealPayload, String>>,
        preferenceSummary: String,
        dateKey: String,
        nowEpochMillis: Long,
        isCloud: Boolean
    ): Set<String> {
        val payloads = chunk.map { it.first }
        val hashByFp = chunk.associate { it.first.fingerprint to it.second }
        val payloadByFp = payloads.associateBy { it.fingerprint }
        val prompt = LlmJsonCodec.buildBatchPrompt(preferenceSummary, payloads)

        val rawResponse = try {
            provider.evaluateBatch(prompt)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }

        if (rawResponse.isNullOrBlank()) {
            usageRepo.increment(
                dateKey = dateKey,
                nanoCalls = if (isCloud) 0 else 1,
                cloudCalls = if (isCloud) 1 else 0,
                failedCalls = 1
            )
            return emptySet()
        }

        val validated = LlmJsonCodec.parseAndValidateBatchResponse(rawResponse, payloadByFp.keys)
        if (validated.isEmpty()) {
            usageRepo.increment(
                dateKey = dateKey,
                nanoCalls = if (isCloud) 0 else 1,
                cloudCalls = if (isCloud) 1 else 0,
                failedCalls = 1
            )
            return emptySet()
        }

        val labels = mutableListOf<LlmLabel>()
        for (result in validated) {
            val payload = payloadByFp[result.fingerprint] ?: continue
            val reqHash = hashByFp[result.fingerprint] ?: continue

            cacheRepo.putExact(
                LlmCacheEntry(
                    requestHash = reqHash,
                    responseJson = LlmJsonCodec.encodeSingleCacheEntry(result),
                    provider = provider.provider,
                    modelName = provider.modelName,
                    createdAtEpochMillis = nowEpochMillis,
                    expiresAtEpochMillis = nowEpochMillis + cacheTtlMillis
                )
            )

            // Cache descriptive tags only (never verdict/score).
            if (result.brand != null || result.category != null || result.gender != null || result.styleTags.isNotEmpty()) {
                cacheRepo.putTags(
                    LlmTagCacheEntry(
                        normalizedKey = DealPayloadSanitizer.tagCacheKey(payload),
                        brand = result.brand ?: payload.brand,
                        category = result.category ?: payload.category,
                        gender = result.gender ?: payload.gender,
                        styleTags = result.styleTags,
                        updatedAtEpochMillis = nowEpochMillis
                    )
                )
            }

            labels.add(
                LlmLabel(
                    fingerprint = result.fingerprint,
                    score = result.score,
                    confidence = result.confidence,
                    reason = result.reason,
                    provider = provider.provider,
                    modelName = provider.modelName,
                    brand = result.brand ?: payload.brand,
                    category = result.category ?: payload.category,
                    gender = result.gender ?: payload.gender,
                    createdAtEpochMillis = nowEpochMillis
                )
            )
        }

        labelRepo.upsertAll(labels)
        usageRepo.increment(
            dateKey = dateKey,
            nanoCalls = if (isCloud) 0 else 1,
            cloudCalls = if (isCloud) 1 else 0,
            itemsEvaluated = labels.size
        )
        return labels.map { it.fingerprint }.toSet()
    }
}
