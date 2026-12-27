package com.example.scout.ui.wishlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.repository.WishlistRepository
import com.example.scout.domain.validation.WishlistValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class WishlistViewModel(
    private val repository: WishlistRepository,
    private val clock: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val editorDraft = MutableStateFlow<WishlistEditorDraft?>(null)
    private val pendingDeleteItem = MutableStateFlow<WishlistItem?>(null)

    val uiState: StateFlow<WishlistUiState> = combine(
        repository.observeAll(),
        editorDraft,
        pendingDeleteItem
    ) { items, draft, deleteCandidate ->
        WishlistUiState(
            items = items,
            editorDraft = draft,
            pendingDeleteItem = deleteCandidate
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WishlistUiState()
    )

    fun openAddEditor() {
        editorDraft.value = WishlistEditorDraft()
    }

    fun openEditEditor(item: WishlistItem) {
        editorDraft.value = item.toEditorDraft()
    }

    fun dismissEditor() {
        editorDraft.value = null
    }

    fun updateDraft(transform: (WishlistEditorDraft) -> WishlistEditorDraft) {
        editorDraft.update { current -> current?.let(transform) }
    }

    fun saveDraft() {
        val draft = editorDraft.value ?: return
        val errors = WishlistValidator.validate(
            title = draft.title,
            preferredBrands = WishlistValidator.parseTerms(draft.preferredBrandsText),
            excludedBrands = WishlistValidator.parseTerms(draft.excludedBrandsText),
            minBudgetText = draft.minBudgetText,
            maxBudgetText = draft.maxBudgetText,
            minDiscountText = draft.minDiscountText,
            productUrlText = draft.productUrlText
        )
        if (errors.hasErrors) {
            editorDraft.value = draft.copy(errors = errors)
            return
        }

        val item = draft.toWishlistItem(nowEpochMillis = clock())
        viewModelScope.launch {
            repository.upsert(item)
            editorDraft.value = null
        }
    }

    fun toggleActive(item: WishlistItem, isActive: Boolean) {
        viewModelScope.launch {
            repository.upsert(
                item.copy(
                    isActive = isActive,
                    updatedAtEpochMillis = clock()
                )
            )
        }
    }

    fun requestDelete(item: WishlistItem) {
        pendingDeleteItem.value = item
    }

    fun cancelDelete() {
        pendingDeleteItem.value = null
    }

    fun confirmDelete() {
        val item = pendingDeleteItem.value ?: return
        viewModelScope.launch {
            repository.delete(item.id)
            pendingDeleteItem.value = null
        }
    }

    companion object {
        fun factory(repository: WishlistRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(WishlistViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return WishlistViewModel(repository) as T
                }
            }
    }
}
