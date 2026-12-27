package com.example.scout.domain.extraction

import com.example.scout.domain.model.PageFetchResult

interface ProductPageFetcher {
    suspend fun fetchHtml(url: String): PageFetchResult
}
