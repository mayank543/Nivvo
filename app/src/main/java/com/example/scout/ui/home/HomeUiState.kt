package com.example.scout.ui.home

import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.RawDealInput

data class AddDealDraft(
    val title: String = "",
    val text: String = "",
    val error: String? = null
)

data class HomeUiState(
    val deals: List<RawDealInput> = emptyList(),
    val enrichments: Map<String, ExtractedProduct> = emptyMap(),
    val enrichingDealIds: Set<String> = emptySet(),
    val addDealDraft: AddDealDraft? = null
)
