package com.example.scout.ui.wishlist

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.scout.R
import com.example.scout.domain.model.WishlistPriority
import com.example.scout.domain.wishlist.WishlistTextParser
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WishlistEditorSheet(
    draft: WishlistEditorDraft,
    onDraftChange: ((WishlistEditorDraft) -> WishlistEditorDraft) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var voiceStatus by remember { mutableStateOf<String?>(null) }

    val voiceFilledMsg = stringResource(R.string.wishlist_voice_filled)
    val voiceUnavailableMsg = stringResource(R.string.wishlist_voice_unavailable)
    val voicePrompt = stringResource(R.string.wishlist_voice_prompt)

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrEmpty()) {
                val parsed = WishlistTextParser.parse(spoken)
                onDraftChange { current ->
                    current.copy(
                        title = parsed.title ?: current.title,
                        category = parsed.category ?: current.category,
                        priority = parsed.priority ?: current.priority,
                        preferredBrandsText = parsed.preferredBrands
                            .takeIf { it.isNotEmpty() }
                            ?.joinToString(", ")
                            ?: current.preferredBrandsText,
                        excludedBrandsText = parsed.excludedBrands
                            .takeIf { it.isNotEmpty() }
                            ?.joinToString(", ")
                            ?: current.excludedBrandsText,
                        preferredColorsText = parsed.preferredColors
                            .takeIf { it.isNotEmpty() }
                            ?.joinToString(", ")
                            ?: current.preferredColorsText,
                        sizesText = parsed.sizes
                            .takeIf { it.isNotEmpty() }
                            ?.joinToString(", ")
                            ?: current.sizesText,
                        materialsText = parsed.materials
                            .takeIf { it.isNotEmpty() }
                            ?.joinToString(", ")
                            ?: current.materialsText,
                        attributesText = parsed.attributes
                            .takeIf { it.isNotEmpty() }
                            ?.joinToString(", ")
                            ?: current.attributesText,
                        minBudgetText = parsed.minBudgetInr?.toString() ?: current.minBudgetText,
                        maxBudgetText = parsed.maxBudgetInr?.toString() ?: current.maxBudgetText,
                        minDiscountText = parsed.minDiscountPercent?.toString() ?: current.minDiscountText,
                        acceptableSubstitutions = parsed.acceptableSubstitutions ?: current.acceptableSubstitutions,
                        productUrlText = parsed.productUrl ?: current.productUrlText,
                        strictness = current.strictness.copy(
                            brandRequired = current.strictness.brandRequired || parsed.strictness.brandRequired,
                            colorRequired = current.strictness.colorRequired || parsed.strictness.colorRequired,
                            materialRequired = current.strictness.materialRequired || parsed.strictness.materialRequired,
                            sizeRequired = current.strictness.sizeRequired || parsed.strictness.sizeRequired,
                            budgetRequired = current.strictness.budgetRequired || parsed.strictness.budgetRequired
                        ),
                        errors = current.errors.copy(
                            titleError = if (parsed.title != null) null else current.errors.titleError,
                            brandsError = null,
                            budgetError = null,
                            discountError = null,
                            urlError = null
                        )
                    )
                }
                voiceStatus = if (parsed.filledFieldLabels.isNotEmpty()) {
                    "Filled: ${parsed.filledFieldLabels.joinToString(", ")} — review before saving."
                } else {
                    voiceFilledMsg
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(
                        if (draft.isEditing) R.string.wishlist_editor_edit_title
                        else R.string.wishlist_editor_add_title
                    ),
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                        putExtra(RecognizerIntent.EXTRA_PROMPT, voicePrompt)
                    }
                    try {
                        speechLauncher.launch(intent)
                    } catch (_: ActivityNotFoundException) {
                        voiceStatus = voiceUnavailableMsg
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mic),
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.wishlist_voice_button))
            }

            voiceStatus?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedTextField(
                value = draft.title,
                onValueChange = { value ->
                    onDraftChange { it.copy(title = value, errors = it.errors.copy(titleError = null)) }
                },
                label = { Text(stringResource(R.string.wishlist_field_title)) },
                placeholder = { Text(stringResource(R.string.wishlist_field_title_hint)) },
                isError = draft.errors.titleError != null,
                supportingText = draft.errors.titleError?.let { error -> { Text(error) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = draft.category,
                onValueChange = { value -> onDraftChange { it.copy(category = value) } },
                label = { Text(stringResource(R.string.wishlist_field_category)) },
                placeholder = { Text(stringResource(R.string.wishlist_field_category_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            SectionLabel(stringResource(R.string.wishlist_section_priority))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WishlistPriority.entries.forEach { priority ->
                    FilterChip(
                        selected = draft.priority == priority,
                        onClick = { onDraftChange { it.copy(priority = priority) } },
                        label = { Text(priority.label()) }
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            SectionLabel(stringResource(R.string.wishlist_section_brands))

            OutlinedTextField(
                value = draft.preferredBrandsText,
                onValueChange = { value ->
                    onDraftChange {
                        it.copy(
                            preferredBrandsText = value,
                            errors = it.errors.copy(brandsError = null)
                        )
                    }
                },
                label = { Text(stringResource(R.string.wishlist_field_preferred_brands)) },
                placeholder = { Text(stringResource(R.string.wishlist_field_preferred_brands_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = draft.excludedBrandsText,
                onValueChange = { value ->
                    onDraftChange {
                        it.copy(
                            excludedBrandsText = value,
                            errors = it.errors.copy(brandsError = null)
                        )
                    }
                },
                label = { Text(stringResource(R.string.wishlist_field_excluded_brands)) },
                placeholder = { Text(stringResource(R.string.wishlist_field_excluded_brands_hint)) },
                isError = draft.errors.brandsError != null,
                supportingText = draft.errors.brandsError?.let { error -> { Text(error) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            SectionLabel(stringResource(R.string.wishlist_section_specs))

            OutlinedTextField(
                value = draft.preferredColorsText,
                onValueChange = { value -> onDraftChange { it.copy(preferredColorsText = value) } },
                label = { Text(stringResource(R.string.wishlist_field_colors)) },
                placeholder = { Text(stringResource(R.string.wishlist_field_colors_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = draft.sizesText,
                    onValueChange = { value -> onDraftChange { it.copy(sizesText = value) } },
                    label = { Text(stringResource(R.string.wishlist_field_sizes)) },
                    placeholder = { Text(stringResource(R.string.wishlist_field_sizes_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = draft.materialsText,
                    onValueChange = { value -> onDraftChange { it.copy(materialsText = value) } },
                    label = { Text(stringResource(R.string.wishlist_field_materials)) },
                    placeholder = { Text(stringResource(R.string.wishlist_field_materials_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = draft.attributesText,
                onValueChange = { value -> onDraftChange { it.copy(attributesText = value) } },
                label = { Text(stringResource(R.string.wishlist_field_attributes)) },
                placeholder = { Text(stringResource(R.string.wishlist_field_attributes_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            SectionLabel(stringResource(R.string.wishlist_section_budget))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = draft.minBudgetText,
                    onValueChange = { value ->
                        onDraftChange {
                            it.copy(minBudgetText = value, errors = it.errors.copy(budgetError = null))
                        }
                    },
                    label = { Text(stringResource(R.string.wishlist_field_budget_min)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = draft.errors.budgetError != null,
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = draft.maxBudgetText,
                    onValueChange = { value ->
                        onDraftChange {
                            it.copy(maxBudgetText = value, errors = it.errors.copy(budgetError = null))
                        }
                    },
                    label = { Text(stringResource(R.string.wishlist_field_budget_max)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = draft.errors.budgetError != null,
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            draft.errors.budgetError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            OutlinedTextField(
                value = draft.minDiscountText,
                onValueChange = { value ->
                    onDraftChange {
                        it.copy(minDiscountText = value, errors = it.errors.copy(discountError = null))
                    }
                },
                label = { Text(stringResource(R.string.wishlist_field_discount_target)) },
                placeholder = { Text(stringResource(R.string.wishlist_field_discount_target_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = draft.errors.discountError != null,
                supportingText = draft.errors.discountError?.let { error -> { Text(error) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            SectionLabel(stringResource(R.string.wishlist_section_strictness))
            Text(
                text = stringResource(R.string.wishlist_strictness_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = draft.strictness.brandRequired,
                    onClick = {
                        onDraftChange {
                            it.copy(strictness = it.strictness.copy(brandRequired = !it.strictness.brandRequired))
                        }
                    },
                    label = { Text(stringResource(R.string.wishlist_strict_brand)) }
                )
                FilterChip(
                    selected = draft.strictness.colorRequired,
                    onClick = {
                        onDraftChange {
                            it.copy(strictness = it.strictness.copy(colorRequired = !it.strictness.colorRequired))
                        }
                    },
                    label = { Text(stringResource(R.string.wishlist_strict_color)) }
                )
                FilterChip(
                    selected = draft.strictness.materialRequired,
                    onClick = {
                        onDraftChange {
                            it.copy(strictness = it.strictness.copy(materialRequired = !it.strictness.materialRequired))
                        }
                    },
                    label = { Text(stringResource(R.string.wishlist_strict_material)) }
                )
                FilterChip(
                    selected = draft.strictness.sizeRequired,
                    onClick = {
                        onDraftChange {
                            it.copy(strictness = it.strictness.copy(sizeRequired = !it.strictness.sizeRequired))
                        }
                    },
                    label = { Text(stringResource(R.string.wishlist_strict_size)) }
                )
                FilterChip(
                    selected = draft.strictness.budgetRequired,
                    onClick = {
                        onDraftChange {
                            it.copy(strictness = it.strictness.copy(budgetRequired = !it.strictness.budgetRequired))
                        }
                    },
                    label = { Text(stringResource(R.string.wishlist_strict_budget)) }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            SectionLabel(stringResource(R.string.wishlist_section_more))

            OutlinedTextField(
                value = draft.acceptableSubstitutions,
                onValueChange = { value ->
                    onDraftChange { it.copy(acceptableSubstitutions = value) }
                },
                label = { Text(stringResource(R.string.wishlist_field_substitutions)) },
                placeholder = { Text(stringResource(R.string.wishlist_field_substitutions_hint)) },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = draft.productUrlText,
                onValueChange = { value ->
                    onDraftChange {
                        it.copy(productUrlText = value, errors = it.errors.copy(urlError = null))
                    }
                },
                label = { Text(stringResource(R.string.wishlist_field_url)) },
                placeholder = { Text(stringResource(R.string.wishlist_field_url_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                isError = draft.errors.urlError != null,
                supportingText = draft.errors.urlError?.let { error -> { Text(error) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(onClick = onSave) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
internal fun WishlistPriority.label(): String = when (this) {
    WishlistPriority.HIGH -> stringResource(R.string.priority_high)
    WishlistPriority.MEDIUM -> stringResource(R.string.priority_medium)
    WishlistPriority.LOW -> stringResource(R.string.priority_low)
}
