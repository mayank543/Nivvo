package com.example.scout

import android.app.Application
import com.example.scout.di.AppContainer

class ScoutApplication : Application() {

    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
    }
}
