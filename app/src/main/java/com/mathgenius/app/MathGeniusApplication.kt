package com.mathgenius.app

import android.app.Application
import com.mathgenius.app.di.AppContainer
import com.mathgenius.app.di.DefaultAppContainer

/**
 * Application entry point hosting the lazy [AppContainer].
 * Keeps startup minimal (zero eager database or network work on launch).
 */
class MathGeniusApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(applicationContext)
    }
}
