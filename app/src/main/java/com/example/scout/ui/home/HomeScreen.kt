package com.example.scout.ui.home

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scout.R
import com.example.scout.data.ingestion.NotificationAccessHelper
import com.example.scout.domain.extraction.PlatformSale
import com.example.scout.domain.learning.PreferenceEventType
import com.example.scout.domain.taxonomy.DealGender
import com.example.scout.domain.taxonomy.ProductDomain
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
import com.example.scout.ui.components.ProductThumbnail
import com.example.scout.ui.theme.ScoutTheme
import java.text.NumberFormat
import java.util.Locale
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
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val savedLabel = stringResource(R.string.home_deal_saved)
    val duplicateLabel = stringResource(R.string.home_deal_duplicate)
    val emptyLabel = stringResource(R.string.home_deal_empty)
    val emptyFieldError = stringResource(R.string.home_add_deal_error_empty)
    val enrichedLabel = stringResource(R.string.home_enrich_saved)
    val openLinkError = stringResource(R.string.home_open_link_error)
    val archivedSnackbar = stringResource(R.string.home_archived_snackbar)
    val restoredSnackbar = stringResource(R.string.home_restored_snackbar)
    val undoLabel = stringResource(R.string.home_undo_action)

    LaunchedEffect(externalStatusMessage) {
        if (externalStatusMessage != null) {
            snackbarHostState.showSnackbar(externalStatusMessage)
            onExternalStatusShown()
        }
    }

    LaunchedEffect(uiState.preferenceLearningEnabled, uiState.allItems.size) {
        if (uiState.preferenceLearningEnabled) {
            viewModel.recordStaleIgnoredIfEligible()
        }
    }

    HomeScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onFilterSelected = viewModel::selectFilter,
        onSortSelected = viewModel::selectSort,
        onOpenWishlist = onOpenWishlist,
        onOpenUrl = { url ->
            val opened = runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }.isSuccess
            if (!opened) {
                scope.launch { snackbarHostState.showSnackbar(openLinkError) }
            }
        },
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
        onDealOpened = viewModel::recordDealOpen,
        onThumbVote = viewModel::recordThumbVote,
        onDeleteDeal = viewModel::deleteDeal,
        onArchiveDealIds = { ids ->
            viewModel.archiveDealIds(ids)
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = archivedSnackbar,
                    actionLabel = undoLabel
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.restoreDealIds(ids)
                }
            }
        },
        onRestoreDealIds = { ids ->
            viewModel.restoreDealIds(ids)
            scope.launch { snackbarHostState.showSnackbar(restoredSnackbar) }
        },
        onDeleteDealIds = viewModel::deleteDealIds,
        onRefresh = {
            if (NotificationAccessHelper.isAccessGranted(context)) {
                NotificationAccessHelper.requestRebind(context)
            }
            viewModel.refresh()
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    snackbarHostState: SnackbarHostState,
    onFilterSelected: (DealFeedFilter) -> Unit,
    onSortSelected: (DealSortOption) -> Unit,
    onOpenWishlist: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onAddDealClick: () -> Unit,
    onAddDealDraftChange: ((AddDealDraft) -> AddDealDraft) -> Unit,
    onAddDealSave: () -> Unit,
    onAddDealDismiss: () -> Unit,
    onEnrichDeal: (RawDealInput) -> Unit,
    onToggleFeedback: (DealFeedItem, DealFeedbackStatus) -> Unit,
    onDeleteDeal: (String) -> Unit,
    modifier: Modifier = Modifier,
    onArchiveDealIds: (List<String>) -> Unit = {},
    onRestoreDealIds: (List<String>) -> Unit = {},
    onDeleteDealIds: (List<String>) -> Unit = {},
    onDealOpened: (DealFeedItem) -> Unit = {},
    onThumbVote: (DealFeedItem, Boolean) -> Unit = { _, _ -> },
    onRefresh: () -> Unit = {}
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showArchivedSheet by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.home_title)) },
                actions = {
                    TextButton(onClick = { showArchivedSheet = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_archive),
                            contentDescription = stringResource(R.string.home_archived_sheet_title),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.archivedCount > 0) {
                                stringResource(R.string.home_archived_button, uiState.archivedCount)
                            } else {
                                stringResource(R.string.home_archived_sheet_title)
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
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
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.allItems.isEmpty() && uiState.liveSales.isEmpty() && uiState.hiddenNoiseCount == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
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
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = uiState.filter == DealFeedFilter.RELEVANT,
                            onClick = { onFilterSelected(DealFeedFilter.RELEVANT) },
                            label = { Text(stringResource(R.string.home_filter_relevant, uiState.relevantCount)) }
                        )
                        FilterChip(
                            selected = uiState.filter == DealFeedFilter.OTHER,
                            onClick = { onFilterSelected(DealFeedFilter.OTHER) },
                            label = { Text(stringResource(R.string.home_filter_all, uiState.otherCount)) }
                        )
                        Box {
                            FilterChip(
                                selected = false,
                                onClick = { sortMenuExpanded = true },
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.home_sort_chip,
                                            uiState.sortOption.label()
                                        )
                                    )
                                }
                            )
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false }
                            ) {
                                DealSortOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (option == uiState.sortOption) {
                                                    "✓ ${option.label()}"
                                                } else {
                                                    option.label()
                                                }
                                            )
                                        },
                                        onClick = {
                                            onSortSelected(option)
                                            sortMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                if (uiState.liveSales.isNotEmpty()) {
                    item(key = "live_sales_strip") {
                        LiveSalesStrip(
                            sales = uiState.liveSales,
                            nowEpochMillis = uiState.nowEpochMillis,
                            onOpenUrl = onOpenUrl,
                            onArchiveSale = onArchiveDealIds
                        )
                    }
                }
                if (uiState.filter == DealFeedFilter.RELEVANT && visible.size > 1) {
                    uiState.bestBuyNow?.let { topPick ->
                        item(key = "best_match_banner") {
                            BestMatchBanner(
                                item = topPick,
                                onOpenUrl = onOpenUrl
                            )
                        }
                    }
                }
                if (visible.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp, start = 4.dp, end = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (uiState.filter == DealFeedFilter.RELEVANT) {
                                        R.string.home_no_relevant_matches
                                    } else {
                                        R.string.home_no_other_matches
                                    }
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (uiState.filter == DealFeedFilter.RELEVANT && uiState.otherCount > 0) {
                                OutlinedButton(onClick = { onFilterSelected(DealFeedFilter.OTHER) }) {
                                    Text(stringResource(R.string.home_show_all_button, uiState.otherCount))
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = visible,
                        key = { it.deal.id }
                    ) { feedItem ->
                        SwipeToArchiveDealCard(
                            item = feedItem,
                            nowEpochMillis = uiState.nowEpochMillis,
                            showThumbFeedback = uiState.preferenceLearningEnabled,
                            onOpenUrl = { url ->
                                onDealOpened(feedItem)
                                onOpenUrl(url)
                            },
                            onEnrich = { onEnrichDeal(feedItem.deal) },
                            onToggleFeedback = { status -> onToggleFeedback(feedItem, status) },
                            onThumbVote = { isUp -> onThumbVote(feedItem, isUp) },
                            onArchive = { onArchiveDealIds(listOf(feedItem.deal.id)) },
                            onDelete = { onDeleteDeal(feedItem.deal.id) }
                        )
                    }
                }

                if (uiState.hiddenNoiseCount > 0) {
                    item(key = "hidden_noise_footer") {
                        Text(
                            text = stringResource(
                                R.string.home_hidden_noise_note,
                                uiState.hiddenNoiseCount
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
        }
    }

    if (showArchivedSheet) {
        ArchivedSheet(
            archivedSales = uiState.archivedSales,
            archivedItems = uiState.archivedItems,
            onRestoreIds = onRestoreDealIds,
            onDeleteIds = onDeleteDealIds,
            onDismiss = { showArchivedSheet = false }
        )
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

/**
 * WhatsApp-style two-step swipe-to-archive wrapper:
 * sliding left or right smoothly snaps & stops to reveal an explicit "Archive" button
 * (never auto-archives on an accidental swipe). Tap the revealed Archive button to confirm,
 * or tap/slide back to cancel.
 */
@Composable
private fun SwipeToArchiveDealCard(
    item: DealFeedItem,
    nowEpochMillis: Long,
    showThumbFeedback: Boolean,
    onOpenUrl: (String) -> Unit,
    onEnrich: () -> Unit,
    onToggleFeedback: (DealFeedbackStatus) -> Unit,
    onThumbVote: (Boolean) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val revealPx = remember(density) { with(density) { 96.dp.toPx() } }
    val snapThresholdPx = remember(density) { with(density) { 42.dp.toPx() } }
    val offsetX = remember(item.deal.id) { Animatable(0f) }
    var crossedDetent by remember(item.deal.id) { mutableStateOf(false) }

    val shape = RoundedCornerShape(18.dp)
    val isRevealed = offsetX.value != 0f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
    ) {
        // Revealed stop-and-confirm Archive panels on both sides.
        if (isRevealed) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = if (offsetX.value > 0f) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Column(
                    modifier = Modifier
                        .width(96.dp)
                        .fillMaxHeight()
                        .clickable {
                            scope.launch {
                                offsetX.snapTo(0f)
                                onArchive()
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_archive),
                        contentDescription = stringResource(R.string.home_archive_action),
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.home_archive_action),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(item.deal.id, revealPx, snapThresholdPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val target = when {
                                offsetX.value >= snapThresholdPx -> revealPx
                                offsetX.value <= -snapThresholdPx -> -revealPx
                                else -> 0f
                            }
                            crossedDetent = false
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = target,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        },
                        onDragCancel = {
                            crossedDetent = false
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (offsetX.value + dragAmount).coerceIn(-revealPx * 1.15f, revealPx * 1.15f)
                            val nowPast = kotlin.math.abs(next) >= snapThresholdPx
                            if (nowPast && !crossedDetent) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            crossedDetent = nowPast
                            scope.launch { offsetX.snapTo(next) }
                        }
                    )
                }
        ) {
            CapturedDealCard(
                item = item,
                nowEpochMillis = nowEpochMillis,
                showThumbFeedback = showThumbFeedback,
                onOpenUrl = onOpenUrl,
                onEnrich = onEnrich,
                onToggleFeedback = onToggleFeedback,
                onThumbVote = onThumbVote,
                onArchive = onArchive,
                onDelete = onDelete
            )
            // Tapping anywhere on a slid-open card closes it safely instead of opening links.
            if (isRevealed && kotlin.math.abs(offsetX.value) >= revealPx * 0.9f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable {
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CapturedDealCard(
    item: DealFeedItem,
    nowEpochMillis: Long,
    showThumbFeedback: Boolean,
    onOpenUrl: (String) -> Unit,
    onEnrich: () -> Unit,
    onToggleFeedback: (DealFeedbackStatus) -> Unit,
    onThumbVote: (Boolean) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    val deal = item.deal
    val enrichment = item.enrichment
    val evaluation = item.evaluation
    val openableUrl = item.openableUrl
    val linkLabel = item.linkLabel
    var showDetails by remember(deal.id) { mutableStateOf(false) }

    val relativeTime = remember(deal.receivedAtEpochMillis, nowEpochMillis) {
        formatRelativeAgo(deal.receivedAtEpochMillis, nowEpochMillis)
    }
    val sourceLabel = enrichment?.retailer ?: deal.source.label()
    val wishlistLabel = evaluation.matchedWishlistTitle?.let {
        stringResource(R.string.home_for_wishlist_item, it)
    }
    val statusLabel = item.feedbackStatus?.let {
        when (it) {
            DealFeedbackStatus.SAVED -> stringResource(R.string.feedback_saved)
            DealFeedbackStatus.PURCHASED -> stringResource(R.string.feedback_purchased)
            DealFeedbackStatus.DISMISSED -> stringResource(R.string.feedback_dismissed)
        }
    }
    val contextParts = buildList {
        wishlistLabel?.let(::add)
        if (wishlistLabel == null) {
            enrichment?.category?.let(::add)
        }
        statusLabel?.let(::add)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Card body with symmetrical padding and crisp visual hierarchy
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 13.dp, bottom = 14.dp)
            ) {
                // Header row: refined verdict pill + retailer · recency + quiet delete button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        VerdictBadge(evaluation.verdict)
                        if (item.rankedResult?.isExploration == true) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.home_discover_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.2.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                        }
                        Text(
                            text = "$sourceLabel · $relativeTime",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Normal,
                                letterSpacing = 0.1.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete_outline),
                            contentDescription = stringResource(R.string.action_delete),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Product row: framed 86dp thumbnail + top-aligned title & bottom-aligned price
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    ProductThumbnail(
                        imageUrl = enrichment?.imageUrl,
                        contentDescription = item.displayTitle,
                        category = enrichment?.category,
                        title = item.displayTitle,
                        size = 86.dp
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 86.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val brand = enrichment?.brand?.trim()?.takeIf { it.isNotEmpty() }
                            val cardTitle = remember(item.displayTitle, brand) {
                                if (brand != null && item.displayTitle.startsWith(brand, ignoreCase = true)) {
                                    item.displayTitle.removePrefix(item.displayTitle.take(brand.length))
                                        .trimStart(' ', '-', ':', '|', '·', '•')
                                        .takeIf { it.length >= 3 }
                                        ?: item.displayTitle
                                } else {
                                    item.displayTitle
                                }
                            }
                            if (brand != null) {
                                Text(
                                    text = brand.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = cardTitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 20.sp,
                                    letterSpacing = (-0.2).sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (enrichment != null) {
                                PriceRow(enrichment)
                            }
                            if (contextParts.isNotEmpty()) {
                                Text(
                                    text = contextParts.joinToString(" · "),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.1.sp
                                    ),
                                    color = if (wishlistLabel != null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Expandable metadata / original message / feedback drawer
                if (showDetails) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (evaluation.reasons.isNotEmpty()) {
                                Text(
                                    text = evaluation.explanation,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            item.rankedResult?.let { ranked ->
                                val reasonSummary = ranked.reasons.joinToString(", ")
                                Text(
                                    text = if (reasonSummary.isNotEmpty()) {
                                        "${ranked.stepUsed.label} · $reasonSummary"
                                    } else {
                                        ranked.stepUsed.label
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (enrichment != null || item.entities?.hasDisplayableMeta == true) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (enrichment != null) {
                                        InfoChip("${enrichment.confidence.label()} confidence")
                                    }
                                    if (evaluation.verdict.isRelevant && evaluation.score > 0) {
                                        val penalty = item.freshnessPenalty(nowEpochMillis)
                                        val scoreLabel = if (penalty > 0) {
                                            "Score ${evaluation.score} (−$penalty age)"
                                        } else {
                                            "Score ${evaluation.score}"
                                        }
                                        InfoChip(scoreLabel)
                                    }
                                    item.entities?.let { ent ->
                                        if (ent.taxonomy.domain != ProductDomain.UNKNOWN) {
                                            InfoChip(ent.taxonomy.path)
                                        }
                                        if (ent.gender != DealGender.UNKNOWN) {
                                            InfoChip(ent.gender.label)
                                        }
                                        ent.saleType?.let { InfoChip(it) }
                                        ent.materials.forEach { InfoChip(it) }
                                        ent.attributes.take(2).forEach { InfoChip(it) }
                                    }
                                    if (enrichment != null) {
                                        InfoChip(enrichment.provenance)
                                    }
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.home_original_message_label),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.3.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = deal.rawText,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (evaluation.verdict.isRelevant || item.feedbackStatus != null) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = onArchive,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_archive),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.home_archive_action))
                                }
                            }
                        }
                    }
                }
            }

            // Whisper-thin divider + balanced footer action bar
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (openableUrl != null && linkLabel != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable { onOpenUrl(openableUrl) }
                            .padding(vertical = 10.dp, horizontal = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.home_open_link_label, linkLabel),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.sp
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_open_in_new),
                            contentDescription = stringResource(R.string.home_open_link_action),
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showThumbFeedback) {
                        val liked = item.thumbVote == PreferenceEventType.THUMBS_UP
                        val disliked = item.thumbVote == PreferenceEventType.THUMBS_DOWN
                        IconButton(
                            onClick = { onThumbVote(true) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_thumb_up),
                                contentDescription = stringResource(R.string.feedback_thumbs_up),
                                modifier = Modifier.size(17.dp),
                                tint = if (liked) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                }
                            )
                        }
                        IconButton(
                            onClick = { onThumbVote(false) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_thumb_down),
                                contentDescription = stringResource(R.string.feedback_thumbs_down),
                                modifier = Modifier.size(17.dp),
                                tint = if (disliked) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                }
                            )
                        }
                    }
                    if (item.isEnriching) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(horizontal = 14.dp)
                                .size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        TextButton(
                            onClick = onEnrich,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (enrichment == null) R.string.home_enrich_action
                                    else R.string.home_refresh_details_action
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(
                        onClick = { showDetails = !showDetails },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        val label = stringResource(
                            if (showDetails) R.string.home_hide_details
                            else R.string.home_show_details
                        )
                        Text(
                            text = if (showDetails) "$label ▴" else "$label ▾",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BestMatchBanner(
    item: DealFeedItem,
    onOpenUrl: (String) -> Unit
) {
    val priceText = item.enrichment?.sellingPriceInr?.let { formatInr(it) }
    val url = item.openableUrl

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (url != null) Modifier.clickable { onOpenUrl(url) }
                else Modifier
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProductThumbnail(
                imageUrl = item.enrichment?.imageUrl,
                contentDescription = item.displayTitle,
                category = item.enrichment?.category,
                title = item.displayTitle,
                size = 56.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.home_best_match_title).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.7.sp
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    VerdictBadge(item.evaluation.verdict)
                }
                Text(
                    text = item.displayTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 19.sp,
                        letterSpacing = (-0.15).sp
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (priceText != null) {
                        Text(
                            text = priceText,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (url != null && item.linkLabel != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.home_open_link_label, item.linkLabel!!),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                painter = painterResource(R.drawable.ic_open_in_new),
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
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
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        OpportunityVerdict.NOT_RELEVANT -> Triple(
            R.string.verdict_not_relevant,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Surface(
        color = bgColor,
        shape = CircleShape
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp
            ),
            color = contentColor,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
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
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        product.sellingPriceInr?.let { price ->
            Text(
                text = formatInr(price),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp,
                    letterSpacing = (-0.3).sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        product.mrpInr?.let { mrp ->
            Text(
                text = formatInr(mrp),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.5.sp,
                    textDecoration = TextDecoration.LineThrough,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            )
        }
        product.advertisedDiscountPercent?.let { discount ->
            Surface(
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "$discount% off",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.1.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun InfoChip(label: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private val INDIAN_LOCALE: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()

private fun formatInr(amount: Double): String {
    val formatter = NumberFormat.getNumberInstance(INDIAN_LOCALE)
    val rounded = amount.roundToInt()
    return if (amount == rounded.toDouble()) {
        "₹${formatter.format(rounded)}"
    } else {
        formatter.minimumFractionDigits = 2
        formatter.maximumFractionDigits = 2
        "₹${formatter.format(amount)}"
    }
}

private fun formatRelativeAgo(timestampMillis: Long, nowMillis: Long): String {
    val diffMinutes = ((nowMillis - timestampMillis).coerceAtLeast(0L)) / 60_000L
    return when {
        diffMinutes < 1L -> "Just now"
        diffMinutes < 60L -> "${diffMinutes}m ago"
        diffMinutes < 24L * 60L -> "${diffMinutes / 60L}h ago"
        else -> "${diffMinutes / (24L * 60L)}d ago"
    }
}

@Composable
private fun LiveSalesStrip(
    sales: List<PlatformSale>,
    nowEpochMillis: Long,
    onOpenUrl: (String) -> Unit,
    onArchiveSale: (List<String>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
            Text(
                text = stringResource(R.string.home_live_sales_title, sales.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items = sales, key = { it.id }) { sale ->
                LiveSaleCard(
                    sale = sale,
                    nowEpochMillis = nowEpochMillis,
                    onOpenUrl = onOpenUrl,
                    onArchive = { onArchiveSale(sale.sourceDealIds) }
                )
            }
        }
    }
}

@Composable
private fun LiveSaleCard(
    sale: PlatformSale,
    nowEpochMillis: Long,
    onOpenUrl: (String) -> Unit,
    onArchive: () -> Unit
) {
    val seenText = remember(sale.lastSeenEpochMillis, nowEpochMillis) {
        formatRelativeAgo(sale.lastSeenEpochMillis, nowEpochMillis)
    }
    val timeSummary = listOfNotNull(sale.timeWindow, seenText).joinToString(" • ")

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .size(width = 252.dp, height = 116.dp)
            .then(
                if (sale.url != null) Modifier.clickable { onOpenUrl(sale.url) }
                else Modifier
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = sale.platform,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (sale.updateCount > 1) {
                            Text(
                                text = stringResource(R.string.home_live_sale_updates, sale.updateCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                            )
                        }
                    }
                    IconButton(
                        onClick = onArchive,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_archive),
                            contentDescription = stringResource(R.string.home_live_sale_dismiss),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }

                if (sale.discountLabel != null || sale.targetCategory != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        if (sale.discountLabel != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = sale.discountLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (sale.targetCategory != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = sale.targetCategory,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = sale.headline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = timeSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (sale.url != null && sale.linkHost != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_open_in_new),
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = sale.linkHost,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArchivedSheet(
    archivedSales: List<PlatformSale>,
    archivedItems: List<DealFeedItem>,
    onRestoreIds: (List<String>) -> Unit,
    onDeleteIds: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.home_archived_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (archivedSales.isEmpty() && archivedItems.isEmpty()) {
                Text(
                    text = stringResource(R.string.home_archived_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.heightIn(max = 420.dp)
                ) {
                    if (archivedSales.isNotEmpty()) {
                        item(key = "archived_sales_header") {
                            Text(
                                text = stringResource(R.string.home_archived_sales_section),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(items = archivedSales, key = { "arch:${it.id}" }) { sale ->
                            ArchivedRow(
                                title = listOfNotNull(sale.platform, sale.discountLabel).joinToString(" · "),
                                subtitle = listOfNotNull(sale.targetCategory, sale.headline).joinToString(" · "),
                                onRestore = { onRestoreIds(sale.sourceDealIds) },
                                onDelete = { onDeleteIds(sale.sourceDealIds) }
                            )
                        }
                    }
                    if (archivedItems.isNotEmpty()) {
                        item(key = "archived_deals_header") {
                            Text(
                                text = stringResource(R.string.home_archived_deals_section),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = if (archivedSales.isNotEmpty()) 6.dp else 0.dp)
                            )
                        }
                        items(items = archivedItems, key = { "arch:${it.deal.id}" }) { item ->
                            val subtitle = listOfNotNull(
                                item.enrichment?.retailer,
                                item.enrichment?.sellingPriceInr?.let(::formatInr)
                            ).joinToString(" · ").ifEmpty { item.deal.source.label() }
                            ArchivedRow(
                                title = item.displayTitle,
                                subtitle = subtitle,
                                onRestore = { onRestoreIds(listOf(item.deal.id)) },
                                onDelete = { onDeleteIds(listOf(item.deal.id)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivedRow(
    title: String,
    subtitle: String,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            TextButton(
                onClick = onRestore,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(stringResource(R.string.home_restore_action))
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete_outline),
                    contentDescription = stringResource(R.string.action_delete),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@Composable
private fun DealSource.label(): String = when (this) {
    DealSource.SHARE_SHEET -> stringResource(R.string.home_source_shared)
    DealSource.MANUAL -> stringResource(R.string.home_source_manual)
    DealSource.NOTIFICATION -> stringResource(R.string.home_source_notification)
}

@Composable
private fun DealSortOption.label(): String = when (this) {
    DealSortOption.CONFIDENCE -> stringResource(R.string.sort_confidence)
    DealSortOption.PRICE_LOW_TO_HIGH -> stringResource(R.string.sort_price_low)
    DealSortOption.DISCOUNT_HIGH_TO_LOW -> stringResource(R.string.sort_discount_high)
    DealSortOption.NEWEST -> stringResource(R.string.sort_newest)
}

private fun ExtractionConfidence.label(): String = when (this) {
    ExtractionConfidence.HIGH -> "High"
    ExtractionConfidence.MEDIUM -> "Medium"
    ExtractionConfidence.LOW -> "Low"
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPopulatedPreview() {
    val now = System.currentTimeMillis()
    val deal = RawDealInput(
        id = "1",
        source = DealSource.NOTIFICATION,
        rawTitle = "Running shorts offer",
        rawText = "LOOT!! Nike Dri-FIT Men's Running Shorts @ ₹899 MRP ₹1,795 https://www.decathlon.in/p/running-shorts-123",
        extractedUrl = "https://www.decathlon.in/p/running-shorts-123",
        normalizedUrl = "https://www.decathlon.in/p/running-shorts-123",
        fingerprint = "abc",
        receivedAtEpochMillis = now - 18 * 60_000L
    )
    val enrichment = ExtractedProduct(
        dealId = "1",
        title = "Nike Dri-FIT Running Shorts",
        brand = "Nike",
        category = "Bottomwear",
        sellingPriceInr = 899.0,
        mrpInr = 1795.0,
        advertisedDiscountPercent = 50,
        retailer = "Decathlon India",
        canonicalUrl = "https://www.decathlon.in/p/running-shorts-123",
        source = ExtractionSource.JSON_LD,
        confidence = ExtractionConfidence.HIGH,
        provenance = "JSON-LD product schema",
        extractedAtEpochMillis = now - 17 * 60_000L
    )
    val evaluation = DealEvaluation(
        dealId = "1",
        verdict = OpportunityVerdict.BUY_NOW,
        matchedWishlistItemId = "w1",
        matchedWishlistTitle = "Black Running Shorts",
        score = 95,
        reasons = listOf(
            "Nike (preferred)",
            "Within budget (₹899)",
            "50% off meets 30% target"
        )
    )
    val secondDeal = RawDealInput(
        id = "2",
        source = DealSource.NOTIFICATION,
        rawTitle = "Minimalist face wash",
        rawText = "Minimalist 2% Salicylic Acid Face Wash 100ml @ ₹269 MRP ₹299 https://www.myntra.com/face-wash/1",
        extractedUrl = "https://www.myntra.com/face-wash/1",
        normalizedUrl = "https://www.myntra.com/face-wash/1",
        fingerprint = "def",
        receivedAtEpochMillis = now - 2 * 3_600_000L
    )
    val secondEnrichment = ExtractedProduct(
        dealId = "2",
        title = "Minimalist 2% Salicylic Acid Face Wash",
        brand = "Minimalist",
        category = "Grooming",
        sellingPriceInr = 269.0,
        mrpInr = 299.0,
        advertisedDiscountPercent = 10,
        retailer = "Myntra",
        canonicalUrl = "https://www.myntra.com/face-wash/1",
        source = ExtractionSource.OPEN_GRAPH,
        confidence = ExtractionConfidence.MEDIUM,
        provenance = "Open Graph metadata",
        extractedAtEpochMillis = now - 2 * 3_600_000L
    )
    val secondEval = DealEvaluation(
        dealId = "2",
        verdict = OpportunityVerdict.WORTH_CONSIDERING,
        matchedWishlistItemId = "w2",
        matchedWishlistTitle = "Face Wash",
        score = 78,
        reasons = listOf("Matches grooming wishlist", "Within budget (₹269)")
    )
    ScoutTheme(dynamicColor = false) {
        HomeScreen(
            uiState = HomeUiState(
                liveSales = listOf(
                    PlatformSale(
                        id = "platform:amazon",
                        platform = "Amazon India",
                        headline = "Live sale",
                        discountPercent = 92,
                        discountLabel = "Up to 92% off",
                        targetCategory = "Men's Kurtas",
                        timeWindow = "Ends midnight",
                        url = "https://www.amazon.in/kurtas",
                        linkHost = "amazon.in",
                        lastSeenEpochMillis = now - 12 * 60_000L,
                        updateCount = 3,
                        sourceDealIds = listOf("s1")
                    ),
                    PlatformSale(
                        id = "platform:flipkart",
                        platform = "Flipkart",
                        headline = "Fashion Fest",
                        discountPercent = 70,
                        discountLabel = "Flat 50–70% off",
                        targetCategory = "Footwear",
                        timeWindow = "Today only",
                        url = "https://fkrt.it/sale",
                        linkHost = "fkrt.it",
                        lastSeenEpochMillis = now - 2 * 3_600_000L,
                        updateCount = 1,
                        sourceDealIds = listOf("s2")
                    )
                ),
                allItems = listOf(
                    DealFeedItem(
                        deal = deal,
                        enrichment = enrichment,
                        evaluation = evaluation,
                        feedbackStatus = DealFeedbackStatus.SAVED,
                        isEnriching = false
                    ),
                    DealFeedItem(
                        deal = secondDeal,
                        enrichment = secondEnrichment,
                        evaluation = secondEval,
                        feedbackStatus = null,
                        isEnriching = false
                    )
                ),
                hiddenNoiseCount = 6
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onFilterSelected = {},
            onSortSelected = {},
            onOpenWishlist = {},
            onOpenUrl = {},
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
