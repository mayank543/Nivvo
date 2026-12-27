package com.example.scout.di

import android.content.Context

/**
 * Manual dependency container for Scout.
 *
 * Dependencies (repositories, DataStore, database, extractors) will be wired here
 * incrementally as each milestone introduces them.
 */
class AppContainer(
    @Suppress("UNUSED_PARAMETER") context: Context
)
