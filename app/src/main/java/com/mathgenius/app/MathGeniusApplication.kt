package com.mathgenius.app

import android.app.Application
import android.content.ComponentCallbacks2
import com.mathgenius.app.di.AppContainer
import com.mathgenius.app.di.DefaultAppContainer

/**
 * Application entry point hosting the lazy [AppContainer].
 * Keeps startup minimal (zero eager database, OCR, or network work on launch) and
 * trims idle native OCR memory when Android signals memory pressure or UI backgrounding.
 */
class MathGeniusApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(applicationContext)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (this::container.isInitialized && level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            container.offlineQuestionRecognizer.releaseResources()
        }
    }
}
