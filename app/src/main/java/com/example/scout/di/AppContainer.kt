package com.example.scout.di

import android.content.Context
import com.example.scout.data.local.db.ScoutDatabase
import com.example.scout.data.local.prefs.DataStoreUserPreferencesRepository
import com.example.scout.data.repository.RoomWishlistRepository
import com.example.scout.domain.repository.UserPreferencesRepository
import com.example.scout.domain.repository.WishlistRepository

/**
 * Manual dependency container for Scout.
 *
 * Repositories and services are wired here incrementally across milestones.
 */
class AppContainer(context: Context) {
    private val database: ScoutDatabase = ScoutDatabase.create(context)

    val wishlistRepository: WishlistRepository = RoomWishlistRepository(database.wishlistDao())
    val userPreferencesRepository: UserPreferencesRepository =
        DataStoreUserPreferencesRepository(context.applicationContext)
}
