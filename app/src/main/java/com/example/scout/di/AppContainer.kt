package com.example.scout.di

import android.content.Context
import com.example.scout.data.repository.InMemoryWishlistRepository
import com.example.scout.domain.repository.WishlistRepository

/**
 * Manual dependency container for Scout.
 *
 * Repositories and services are wired here incrementally across milestones.
 */
class AppContainer(
    @Suppress("UNUSED_PARAMETER") context: Context
) {
    val wishlistRepository: WishlistRepository = InMemoryWishlistRepository()
}
