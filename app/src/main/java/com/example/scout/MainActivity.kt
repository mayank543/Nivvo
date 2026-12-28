package com.example.scout

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.scout.data.work.PreferenceMaintenanceWorker
import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.extraction.DealEntityExtractor
import com.example.scout.domain.learning.PreferenceEventFactory
import com.example.scout.domain.learning.PreferenceEventType
import com.example.scout.domain.learning.ShareIntentClassifier
import com.example.scout.domain.learning.SharedItem
import com.example.scout.domain.learning.SharedItemIntent
import com.example.scout.domain.learning.SharedItemKind
import com.example.scout.domain.model.DealIngestionOutcome
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.RawDealInput
import com.example.scout.ui.navigation.ScoutApp
import com.example.scout.ui.share.PendingShare
import com.example.scout.ui.share.ShareToScoutSheet
import com.example.scout.ui.theme.ScoutTheme
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val shareStatusMessage = MutableStateFlow<String?>(null)
    private val pendingShare = MutableStateFlow<PendingShare?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)

        val appContainer = (application as ScoutApplication).appContainer
        lifecycleScope.launch {
            if (appContainer.userPreferencesRepository.observe().first().preferenceLearningEnabled) {
                PreferenceMaintenanceWorker.schedulePeriodic(applicationContext)
            }
        }

        setContent {
            val statusMessage by shareStatusMessage.collectAsStateWithLifecycle()
            val activeShare by pendingShare.collectAsStateWithLifecycle()

            ScoutTheme {
                ScoutApp(
                    externalStatusMessage = statusMessage,
                    onExternalStatusShown = { shareStatusMessage.value = null }
                )

                activeShare?.let { share ->
                    ShareToScoutSheet(
                        pending = share,
                        onSave = { selectedIntent, note ->
                            pendingShare.value = null
                            saveSharedContent(share, selectedIntent, note)
                        },
                        onDismiss = {
                            deleteTempImageIfUnused(share.localImagePath)
                            pendingShare.value = null
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val mimeType = intent.type ?: return

        when {
            mimeType.startsWith("text/") -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                consumeShareIntent(intent)
                if (sharedText.isBlank() && sharedSubject.isNullOrBlank()) {
                    shareStatusMessage.value = getString(R.string.home_deal_empty)
                    return
                }
                val assessed = ShareIntentClassifier.assessTextShare(sharedSubject, sharedText)
                pendingShare.value = PendingShare(
                    kind = assessed.kind,
                    rawSubject = sharedSubject,
                    rawText = sharedText,
                    extractedUrl = assessed.extractedUrl,
                    normalizedUrl = assessed.normalizedUrl,
                    fingerprint = assessed.fingerprint,
                    needsContext = assessed.needsContext
                )
            }
            mimeType.startsWith("image/") -> {
                val imageUri = readStreamUri(intent)
                val captionText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                consumeShareIntent(intent)
                if (imageUri == null) {
                    shareStatusMessage.value = getString(R.string.share_image_error)
                    return
                }
                lifecycleScope.launch {
                    val savedPath = copyImageToPrivateStorage(imageUri)
                    if (savedPath == null) {
                        shareStatusMessage.value = getString(R.string.share_image_error)
                        return@launch
                    }
                    val fp = DealFingerprinter.computeFingerprint(
                        normalizedUrl = null,
                        rawTitle = subject,
                        rawText = "img:${File(savedPath).name}:$captionText"
                    )
                    pendingShare.value = PendingShare(
                        kind = SharedItemKind.IMAGE,
                        rawSubject = subject,
                        rawText = captionText,
                        localImagePath = savedPath,
                        fingerprint = fp,
                        needsContext = captionText.isBlank()
                    )
                }
            }
        }
    }

    private fun saveSharedContent(share: PendingShare, intent: SharedItemIntent, note: String) {
        val appContainer = (application as ScoutApplication).appContainer
        lifecycleScope.launch {
            val now = System.currentTimeMillis()
            val combinedText = listOfNotNull(
                share.rawSubject?.takeIf { it.isNotBlank() },
                share.rawText.takeIf { it.isNotBlank() },
                note.takeIf { it.isNotBlank() }
            ).joinToString(" ")

            if (intent == SharedItemIntent.SAVE_AS_DEAL && combinedText.isNotBlank()) {
                val outcome = appContainer.ingestRawDealUseCase(
                    source = DealSource.SHARE_SHEET,
                    rawTitle = share.rawSubject,
                    rawText = combinedText
                )
                shareStatusMessage.value = when (outcome) {
                    is DealIngestionOutcome.Saved -> getString(R.string.home_deal_saved)
                    is DealIngestionOutcome.Duplicate -> getString(R.string.home_deal_duplicate)
                    DealIngestionOutcome.IgnoredEmpty -> getString(R.string.home_deal_empty)
                }
                deleteTempImageIfUnused(share.localImagePath)
                return@launch
            }

            val previewDeal = RawDealInput(
                id = "share",
                source = DealSource.SHARE_SHEET,
                rawTitle = share.rawSubject,
                rawText = combinedText.ifBlank { share.extractedUrl.orEmpty() },
                extractedUrl = share.extractedUrl,
                normalizedUrl = share.normalizedUrl,
                fingerprint = share.fingerprint,
                receivedAtEpochMillis = now
            )
            val entities = DealEntityExtractor.extract(previewDeal, enrichment = null)
            val tags = buildList {
                entities.brand?.let(::add)
                if (entities.taxonomy.subcategory.isNotBlank()) add(entities.taxonomy.subcategory)
                addAll(entities.materials)
                addAll(entities.attributes)
            }.distinct()

            val sharedItem = SharedItem(
                id = UUID.randomUUID().toString(),
                fingerprint = share.fingerprint,
                kind = share.kind,
                rawUrl = share.normalizedUrl ?: share.extractedUrl,
                localImagePath = share.localImagePath,
                userNote = note,
                intent = intent,
                extractedTags = tags,
                needsContext = share.needsContext && note.isBlank(),
                createdAtEpochMillis = now
            )
            appContainer.sharedItemRepository.save(sharedItem)

            val prefs = appContainer.userPreferencesRepository.observe().first()
            if (prefs.preferenceLearningEnabled) {
                val eventType = when (intent) {
                    SharedItemIntent.NOT_MY_STYLE -> PreferenceEventType.THUMBS_DOWN
                    else -> PreferenceEventType.THUMBS_UP
                }
                val event = PreferenceEventFactory.create(
                    itemId = sharedItem.id,
                    fingerprint = sharedItem.fingerprint,
                    eventType = eventType,
                    entities = entities,
                    title = note.ifBlank { share.rawSubject ?: share.extractedUrl },
                    rankAtEvent = null,
                    baselineRankAtEvent = null,
                    nowEpochMillis = now
                )
                appContainer.preferenceEventRepository.record(event)
                PreferenceMaintenanceWorker.enqueueNow(applicationContext)
            }

            shareStatusMessage.value = getString(R.string.share_saved_message)
        }
    }

    private fun readStreamUri(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    private suspend fun copyImageToPrivateStorage(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(filesDir, "shared_refs").apply { mkdirs() }
            val outFile = File(dir, "${UUID.randomUUID()}.jpg")
            contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var total = 0L
                    val maxBytes = 8L * 1024L * 1024L
                    while (total < maxBytes) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        total += read
                    }
                }
            } ?: return@withContext null
            outFile.takeIf { it.length() > 0L }?.absolutePath
        }.getOrNull()
    }

    private fun deleteTempImageIfUnused(path: String?) {
        if (path != null) {
            runCatching { File(path).delete() }
        }
    }

    private fun consumeShareIntent(intent: Intent) {
        intent.removeExtra(Intent.EXTRA_TEXT)
        intent.removeExtra(Intent.EXTRA_SUBJECT)
        intent.removeExtra(Intent.EXTRA_STREAM)
        intent.action = Intent.ACTION_MAIN
    }
}
