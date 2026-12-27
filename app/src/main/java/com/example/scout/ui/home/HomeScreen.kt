package com.example.scout.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scout.R
import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.DealIngestionOutcome
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.EnrichmentOutcome
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.model.OpportunityVerdict
import com.example.scout.domain.model.RawDealInput
import com.example.scout.ui.components.EmptyStateView
import com.example.scout.ui.theme.ScoutTheme
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    onOpenWishlist: () -> Unit,
    modifier: Modifier = Modifier,
    externalStatusMessage: String? = null,
    onExternalStatusShown: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val savedLabel = stringResource(R.string.home_deal_saved)
    val duplicateLabel = stringResource(R.string.home_deal_duplicate)
    val emptyLabel = stringResource(R.string.home_deal_empty)
    val emptyFieldError = stringResource(R.string.home_add_deal_error_empty)
    val enrichedLabel = stringResource(R.string.home_enrich_saved)

    LaunchedEffect(externalStatusMessage) {
        if (externalStatusMessage != null) {
            snackbarHostState.showSnackbar(externalStatusMessage)
            onExternalStatusShown()
        }
    }

    HomeScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onFilterSelected = viewModel::selectFilter,
        onOpenWishlist = onOpenWishlist,
        onAddDealClick = viewModel::openAddDealSheet,
        onAddDealDraftChange = viewModel::updateDraft,
        onAddDealSave = {
            viewModel.saveManualDeal(emptyErrorMessage = emptyFieldError) { outcome ->
                val message = when (outcome) {
                    is DealIngestionOutcome.Saved -> savedLabel
                    is DealIngestionOutcome.Duplicate -> duplicateLabel
                    DealIngestionOutcome.IgnoredEmpty -> emptyLabel
                }
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
        },
        onAddDealDismiss = viewModel::dismissAddDealSheet,
        onEnrichDeal = { deal ->
            viewModel.enrichDeal(deal) { outcome ->
                val message = when (outcome) {
                    is EnrichmentOutcome.Enriched -> enrichedLabel
                    is EnrichmentOutcome.NoData -> outcome.reason
                }
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
        },
        onToggleFeedback = { item, status ->
            viewModel.toggleFeedback(item.deal.id, status, item.feedbackStatus)
        },
        onDeleteDeal = viewModel::deleteDeal,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    snackbarHostState: SnackbarHostState,
    onFilterSelected: (DealFeedFilter) -> Unit,
    onOpenWishlist: () -> Unit,
    onAddDealClick: () -> Unit,
    onAddDealDraftChange: ((AddDealDraft) -> AddDealDraft) -> Unit,
    onAddDealSave: () -> Unit,
    onAddDealDismiss: () -> Unit,
    onEnrichDeal: (RawDealInput) -> Unit,
    onToggleFeedback: (DealFeedItem, DealFeedbackStatus) -> Unit,
    onDeleteDeal: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.home_title)) }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddDealClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.home_empty_action)
                )
            }
        }
    ) { innerPadding ->
        if (uiState.allItems.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                EmptyStateView(
                    iconRes = R.drawable.ic_nav_home_outline,
                    title = stringResource(R.string.home_empty_title),
                    message = stringResource(R.string.home_empty_message),
                    actionLabel = stringResource(R.string.home_empty_action),
                    onActionClick = onAddDealClick,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(onClick = onOpenWishlist) {
                    Text(text = stringResource(R.string.home_secondary_action))
                }
            }
        } else {
            val visible = uiState.visibleItems
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 88.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = uiState.filter == DealFeedFilter.ALL,
                            onClick = { onFilterSelected(DealFeedFilter.ALL) },
                            label = { Text(stringResource(R.string.home_filter_all, uiState.allItems.size)) }
                        )
                        FilterChip(
                            selected = uiState.filter == DealFeedFilter.RELEVANT,
                            onClick = { onFilterSelected(DealFeedFilter.RELEVANT) },
                            label = { Text(stringResource(R.string.home_filter_relevant, uiState.relevantCount)) }
                        )
                    }
                }
                uiState.bestBuyNow?.let { topPick ->
                    item(key = "best_match_banner") {
                        BestMatchBanner(topPick)
                    }
                }
                if (visible.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.home_no_relevant_matches),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 24.dp, start = 4.dp, end = 4.dp)
                        )
                    }
                } else {
                    items(
                        items = visible,
                        key = { it.deal.id }
                    ) { feedItem ->
                        CapturedDealCard(
                            item = feedItem,
                            onEnrich = { onEnrichDeal(feedItem.deal) },
                            onToggleFeedback = { status -> onToggleFeedback(feedItem, status) },
                            onDelete = { onDeleteDeal(feedItem.deal.id) }
                        )
                    }
                }
            }
        }
    }

    uiState.addDealDraft?.let { draft ->
        AddDealSheet(
            draft = draft,
            onDraftChange = onAddDealDraftChange,
            onSave = onAddDealSave,
            onDismiss = onAddDealDismiss
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CapturedDealCard(
    item: DealFeedItem,
    onEnrich: () -> Unit,
    onToggleFeedback: (DealFeedbackStatus) -> Unit,
    onDelete: () -> Unit
) {
    val deal = item.deal
    val enrichment = item.enrichment
    val evaluation = item.evaluation
    val host = remember(deal.normalizedUrl, enrichment?.canonicalUrl) {
        DealFingerprinter.displayHost(enrichment?.canonicalUrl ?: deal.normalizedUrl)
    }
    val timestamp = remember(deal.receivedAtEpochMillis) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(deal.receivedAtEpochMillis))
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VerdictBadge(evaluation.verdict)
                    Text(
                        text = "${deal.source.label()} • $timestamp",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete_outline),
                        contentDescription = stringResource(R.string.action_delete)
                    )
                }
            }

            if (evaluation.reasons.isNotEmpty()) {
                Text(
                    text = evaluation.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (evaluation.verdict.isRelevant) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            val displayTitle = enrichment?.title ?: deal.rawTitle
            if (!displayTitle.isNullOrBlank()) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            if (enrichment != null) {
                PriceRow(enrichment)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    enrichment.brand?.let { InfoChip(it) }
                    enrichment.retailer?.let { InfoChip(it) }
                    InfoChip("${enrichment.confidence.label()} confidence")
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = enrichment.provenance,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
            }

            Text(
                text = deal.rawText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (enrichment != null) 2 else 3,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (host != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_link),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = host,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                if (item.isEnriching) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    TextButton(onClick = onEnrich) {
                        Text(
                            text = stringResource(
                                if (enrichment == null) R.string.home_enrich_action
                                else R.string.home_refresh_details_action
                            )
                        )
                    }
                }
            }

            if (evaluation.verdict.isRelevant || item.feedbackStatus != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    FilterChip(
                        selected = item.feedbackStatus == DealFeedbackStatus.SAVED,
                        onClick = { onToggleFeedback(DealFeedbackStatus.SAVED) },
                        label = { Text(stringResource(R.string.feedback_saved)) }
                    )
                    FilterChip(
                        selected = item.feedbackStatus == DealFeedbackStatus.PURCHASED,
                        onClick = { onToggleFeedback(DealFeedbackStatus.PURCHASED) },
                        label = { Text(stringResource(R.string.feedback_purchased)) }
                    )
                    FilterChip(
                        selected = item.feedbackStatus == DealFeedbackStatus.DISMISSED,
                        onClick = { onToggleFeedback(DealFeedbackStatus.DISMISSED) },
                        label = { Text(stringResource(R.string.feedback_dismissed)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BestMatchBanner(item: DealFeedItem) {
    val displayTitle = item.enrichment?.title ?: item.deal.rawTitle ?: item.deal.rawText.take(60)
    val priceText = item.enrichment?.sellingPriceInr?.let { " • ${formatInr(it)}" }.orEmpty()

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_best_match_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                VerdictBadge(item.evaluation.verdict)
            }
            Text(
                text = "$displayTitle$priceText",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.evaluation.reasons.isNotEmpty()) {
                Text(
                    text = item.evaluation.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun VerdictBadge(verdict: OpportunityVerdict) {
    val (labelRes, bgColor, contentColor) = when (verdict) {
        OpportunityVerdict.BUY_NOW -> Triple(
            R.string.verdict_buy_now,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.onPrimary
        )
        OpportunityVerdict.WORTH_CONSIDERING -> Triple(
            R.string.verdict_worth_considering,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        OpportunityVerdict.KEEP_WATCHING -> Triple(
            R.string.verdict_keep_watching,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        OpportunityVerdict.NOT_RELEVANT -> Triple(
            R.string.verdict_not_relevant,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Surface(
        color = bgColor,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun PriceRow(product: ExtractedProduct) {
    if (product.sellingPriceInr == null && product.mrpInr == null && product.advertisedDiscountPercent == null) {
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        product.sellingPriceInr?.let { price ->
            Text(
                text = formatInr(price),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        product.mrpInr?.let { mrp ->
            Text(
                text = formatInr(mrp),
                style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        product.advertisedDiscountPercent?.let { discount ->
            Text(
                text = "$discount% off",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

@Composable
private fun InfoChip(label: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun formatInr(amount: Double): String {
    val rounded = amount.roundToInt()
    return if (amount == rounded.toDouble()) "₹$rounded" else "₹%.2f".format(amount)
}

@Composable
private fun DealSource.label(): String = when (this) {
    DealSource.SHARE_SHEET -> stringResource(R.string.home_source_shared)
    DealSource.MANUAL -> stringResource(R.string.home_source_manual)
    DealSource.NOTIFICATION -> stringResource(R.string.home_source_notification)
}

private fun ExtractionConfidence.label(): String = when (this) {
    ExtractionConfidence.HIGH -> "High"
    ExtractionConfidence.MEDIUM -> "Medium"
    ExtractionConfidence.LOW -> "Low"
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPopulatedPreview() {
    val deal = RawDealInput(
        id = "1",
        source = DealSource.NOTIFICATION,
        rawTitle = "Running shorts offer",
        rawText = "Nike Dri-FIT shorts @ ₹899 MRP ₹1,795 https://www.decathlon.in/p/running-shorts-123",
        extractedUrl = "https://www.decathlon.in/p/running-shorts-123",
        normalizedUrl = "https://www.decathlon.in/p/running-shorts-123",
        fingerprint = "abc",
        receivedAtEpochMillis = 1_766_820_000_000L
    )
    val enrichment = ExtractedProduct(
        dealId = "1",
        title = "Nike Dri-FIT Running Shorts",
        brand = "Nike",
        sellingPriceInr = 899.0,
        mrpInr = 1795.0,
        advertisedDiscountPercent = 50,
        retailer = "Decathlon India",
        canonicalUrl = "https://www.decathlon.in/p/running-shorts-123",
        source = ExtractionSource.JSON_LD,
        confidence = ExtractionConfidence.HIGH,
        provenance = "JSON-LD product schema",
        extractedAtEpochMillis = 1_766_820_100_000L
    )
    val evaluation = DealEvaluation(
        dealId = "1",
        verdict = OpportunityVerdict.BUY_NOW,
        matchedWishlistItemId = "w1",
        matchedWishlistTitle = "Black Running Shorts",
        score = 95,
        reasons = listOf(
            "Matches Black Running Shorts",
            "Nike (preferred)",
            "Within budget (₹899)",
            "50% off meets 30% target"
        )
    )
    ScoutTheme(dynamicColor = false) {
        HomeScreen(
            uiState = HomeUiState(
                allItems = listOf(
                    DealFeedItem(
                        deal = deal,
                        enrichment = enrichment,
                        evaluation = evaluation,
                        feedbackStatus = DealFeedbackStatus.SAVED,
                        isEnriching = false
                    )
                )
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onFilterSelected = {},
            onOpenWishlist = {},
            onAddDealClick = {},
            onAddDealDraftChange = {},
            onAddDealSave = {},
            onAddDealDismiss = {},
            onEnrichDeal = {},
            onToggleFeedback = { _, _ -> },
            onDeleteDeal = {}
        )
    }
}
