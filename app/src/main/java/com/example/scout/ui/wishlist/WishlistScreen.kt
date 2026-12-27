package com.example.scout.ui.wishlist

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scout.R
import com.example.scout.domain.model.BudgetRange
import com.example.scout.domain.model.RequirementStrictness
import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.model.WishlistPriority
import com.example.scout.ui.components.EmptyStateView
import com.example.scout.ui.theme.ScoutTheme

@Composable
fun WishlistRoute(
    viewModel: WishlistViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    WishlistScreen(
        uiState = uiState,
        onAddClick = viewModel::openAddEditor,
        onEditClick = viewModel::openEditEditor,
        onToggleActive = viewModel::toggleActive,
        onDeleteRequest = viewModel::requestDelete,
        onDeleteConfirm = viewModel::confirmDelete,
        onDeleteCancel = viewModel::cancelDelete,
        onEditorDraftChange = viewModel::updateDraft,
        onEditorSave = viewModel::saveDraft,
        onEditorDismiss = viewModel::dismissEditor,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WishlistScreen(
    uiState: WishlistUiState,
    onAddClick: () -> Unit,
    onEditClick: (WishlistItem) -> Unit,
    onToggleActive: (WishlistItem, Boolean) -> Unit,
    onDeleteRequest: (WishlistItem) -> Unit,
    onDeleteConfirm: () -> Unit,
    onDeleteCancel: () -> Unit,
    onEditorDraftChange: ((WishlistEditorDraft) -> WishlistEditorDraft) -> Unit,
    onEditorSave: () -> Unit,
    onEditorDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.wishlist_title)) }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.wishlist_add_action)
                )
            }
        }
    ) { innerPadding ->
        if (uiState.items.isEmpty()) {
            EmptyStateView(
                iconRes = R.drawable.ic_nav_wishlist_outline,
                title = stringResource(R.string.wishlist_empty_title),
                message = stringResource(R.string.wishlist_empty_message),
                actionLabel = stringResource(R.string.wishlist_add_action),
                onActionClick = onAddClick,
                modifier = Modifier.padding(innerPadding)
            )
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
                items(
                    items = uiState.items,
                    key = { it.id }
                ) { item ->
                    WishlistItemCard(
                        item = item,
                        onEdit = { onEditClick(item) },
                        onToggleActive = { isActive -> onToggleActive(item, isActive) },
                        onDelete = { onDeleteRequest(item) }
                    )
                }
            }
        }
    }

    uiState.editorDraft?.let { draft ->
        WishlistEditorSheet(
            draft = draft,
            onDraftChange = onEditorDraftChange,
            onSave = onEditorSave,
            onDismiss = onEditorDismiss
        )
    }

    uiState.pendingDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = onDeleteCancel,
            title = { Text(stringResource(R.string.wishlist_delete_title)) },
            text = { Text(stringResource(R.string.wishlist_delete_message, item.title)) },
            confirmButton = {
                TextButton(onClick = onDeleteConfirm) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDeleteCancel) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WishlistItemCard(
    item: WishlistItem,
    onEdit: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (item.isActive) 1f else 0.65f)
    ) {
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.category.isNotBlank()) {
                        Text(
                            text = item.category,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = item.isActive,
                    onCheckedChange = onToggleActive
                )
            }

            val summaryChips = buildSummaryChips(item)
            if (summaryChips.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    summaryChips.forEach { label ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (item.excludedBrands.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        R.string.wishlist_excluded_summary,
                        item.excludedBrands.joinToString(", ")
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (item.acceptableSubstitutions.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.acceptableSubstitutions,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AssistChip(
                    onClick = onEdit,
                    label = {
                        Text(
                            text = if (item.isActive) item.priority.label()
                            else stringResource(R.string.wishlist_status_paused)
                        )
                    }
                )
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit_outline),
                            contentDescription = stringResource(R.string.action_edit)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete_outline),
                            contentDescription = stringResource(R.string.action_delete)
                        )
                    }
                }
            }
        }
    }
}

private fun buildSummaryChips(item: WishlistItem): List<String> = buildList {
    if (item.preferredBrands.isNotEmpty()) {
        val suffix = if (item.strictness.brandRequired) " •" else ""
        add(item.preferredBrands.joinToString(" / ") + suffix)
    }
    if (item.preferredColors.isNotEmpty()) {
        add(item.preferredColors.joinToString(", "))
    }
    if (item.sizes.isNotEmpty()) {
        add("Size ${item.sizes.joinToString(", ")}")
    }
    if (item.materials.isNotEmpty()) {
        add(item.materials.joinToString(", "))
    }
    if (item.attributes.isNotEmpty()) {
        addAll(item.attributes.take(2))
    }
    formatBudget(item.budget)?.let { add(it) }
    item.minDiscountPercent?.let { add("${it}%+ off") }
}

private fun formatBudget(budget: BudgetRange): String? = when {
    budget.minInr != null && budget.maxInr != null -> "₹${budget.minInr}–₹${budget.maxInr}"
    budget.maxInr != null -> "Up to ₹${budget.maxInr}"
    budget.minInr != null -> "From ₹${budget.minInr}"
    else -> null
}

@Preview(showBackground = true)
@Composable
private fun WishlistScreenEmptyPreview() {
    ScoutTheme(dynamicColor = false) {
        WishlistScreen(
            uiState = WishlistUiState(),
            onAddClick = {},
            onEditClick = {},
            onToggleActive = { _, _ -> },
            onDeleteRequest = {},
            onDeleteConfirm = {},
            onDeleteCancel = {},
            onEditorDraftChange = {},
            onEditorSave = {},
            onEditorDismiss = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun WishlistScreenPopulatedPreview() {
    val sampleItems = listOf(
        WishlistItem(
            id = "1",
            title = "Black Running Shorts",
            category = "Activewear",
            preferredBrands = listOf("Nike", "Adidas"),
            excludedBrands = listOf("Generic"),
            preferredColors = listOf("Black"),
            sizes = listOf("M"),
            attributes = listOf("zipper pocket"),
            budget = BudgetRange(maxInr = 1800),
            minDiscountPercent = 30,
            strictness = RequirementStrictness(brandRequired = true, colorRequired = true),
            priority = WishlistPriority.HIGH,
            createdAtEpochMillis = 0L,
            updatedAtEpochMillis = 0L
        ),
        WishlistItem(
            id = "2",
            title = "Stainless Steel Water Bottle",
            category = "Everyday",
            materials = listOf("Stainless steel"),
            attributes = listOf("500–750 ml"),
            budget = BudgetRange(minInr = 400, maxInr = 1200),
            priority = WishlistPriority.MEDIUM,
            isActive = false,
            createdAtEpochMillis = 0L,
            updatedAtEpochMillis = 0L
        )
    )
    ScoutTheme(dynamicColor = false) {
        WishlistScreen(
            uiState = WishlistUiState(items = sampleItems),
            onAddClick = {},
            onEditClick = {},
            onToggleActive = { _, _ -> },
            onDeleteRequest = {},
            onDeleteConfirm = {},
            onDeleteCancel = {},
            onEditorDraftChange = {},
            onEditorSave = {},
            onEditorDismiss = {}
        )
    }
}
