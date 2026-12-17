package com.umd.app

import android.app.Application
import com.umd.app.data.worker.NotificationHelper
import com.umd.app.di.AppContainer

class UmdApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper(this).ensureChannel()
    }
}
