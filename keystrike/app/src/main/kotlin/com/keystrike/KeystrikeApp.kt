package com.keystrike

import android.app.Application
import com.keystrike.di.AppContainer

class KeystrikeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
