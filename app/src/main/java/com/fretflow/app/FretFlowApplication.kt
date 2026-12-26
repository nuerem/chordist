package com.fretflow.app

import android.app.Application
import com.fretflow.app.di.AppContainer

class FretFlowApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
