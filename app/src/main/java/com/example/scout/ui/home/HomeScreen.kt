package com.example.scout.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scout.R
import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.model.DealIngestionOutcome
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.RawDealInput
import com.example.scout.ui.components.EmptyStateView
import com.example.scout.ui.theme.ScoutTheme
import java.text.DateFormat
import java.util.Date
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

    LaunchedEffect(externalStatusMessage) {
        if (externalStatusMessage != null) {
            snackbarHostState.showSnackbar(externalStatusMessage)
            onExternalStatusShown()
        }
    }

    HomeScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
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
        onDeleteDeal = viewModel::deleteDeal,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    snackbarHostState: SnackbarHostState,
    onOpenWishlist: () -> Unit,
    onAddDealClick: () -> Unit,
    onAddDealDraftChange: ((AddDealDraft) -> AddDealDraft) -> Unit,
    onAddDealSave: () -> Unit,
    onAddDealDismiss: () -> Unit,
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
        if (uiState.deals.isEmpty()) {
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 88.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = stringResource(R.string.home_captured_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                items(
                    items = uiState.deals,
                    key = { it.id }
                ) { deal ->
                    CapturedDealCard(
                        deal = deal,
                        onDelete = { onDeleteDeal(deal.id) }
                    )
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

@Composable
private fun CapturedDealCard(
    deal: RawDealInput,
    onDelete: () -> Unit
) {
    val host = remember(deal.normalizedUrl) { DealFingerprinter.displayHost(deal.normalizedUrl) }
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
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = deal.source.label(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = timestamp,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete_outline),
                        contentDescription = stringResource(R.string.action_delete)
                    )
                }
            }

            if (!deal.rawTitle.isNullOrBlank()) {
                Text(
                    text = deal.rawTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            Text(
                text = deal.rawText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            if (host != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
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

@Preview(showBackground = true)
@Composable
private fun HomeScreenPopulatedPreview() {
    val deals = listOf(
        RawDealInput(
            id = "1",
            source = DealSource.SHARE_SHEET,
            rawTitle = "Running shorts offer",
            rawText = "Check this deal: https://www.decathlon.in/p/running-shorts-123",
            extractedUrl = "https://www.decathlon.in/p/running-shorts-123",
            normalizedUrl = "https://www.decathlon.in/p/running-shorts-123",
            fingerprint = "abc",
            receivedAtEpochMillis = 1_766_820_000_000L
        ),
        RawDealInput(
            id = "2",
            source = DealSource.MANUAL,
            rawText = "Saw stainless steel bottle price drop mentioned in Telegram group",
            fingerprint = "def",
            receivedAtEpochMillis = 1_766_810_000_000L
        )
    )
    ScoutTheme(dynamicColor = false) {
        HomeScreen(
            uiState = HomeUiState(deals = deals),
            snackbarHostState = remember { SnackbarHostState() },
            onOpenWishlist = {},
            onAddDealClick = {},
            onAddDealDraftChange = {},
            onAddDealSave = {},
            onAddDealDismiss = {},
            onDeleteDeal = {}
        )
    }
}
