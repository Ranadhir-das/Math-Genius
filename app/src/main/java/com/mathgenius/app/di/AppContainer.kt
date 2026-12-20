package com.mathgenius.app.di

import android.content.Context
import com.mathgenius.app.data.local.AppDatabase
import com.mathgenius.app.data.ocr.MlKitOfflineQuestionRecognizer
import com.mathgenius.app.data.preferences.DataStorePreferencesRepository
import com.mathgenius.app.data.preferences.mathGeniusPreferencesDataStore
import com.mathgenius.app.data.repository.LocalSolutionRepository
import com.mathgenius.app.domain.contract.ConnectivityMonitor
import com.mathgenius.app.domain.contract.OfflineQuestionRecognizer
import com.mathgenius.app.domain.contract.OnlineAIService
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.math.contract.MathematicsSolver
import com.mathgenius.math.engine.OfflineMathematicsSolver

/**
 * Lightweight manual dependency container.
 *
 * Keeps Gradle builds simple, APK size minimal, and cold-start overhead low on
 * 3GB/4GB RAM Android phones. Every repository, solver, and offline recognizer is
 * lazily created and cleanly replaceable via constructor injection in tests.
 */
interface AppContainer {
    val solutionRepository: SolutionRepository
    val preferencesRepository: PreferencesRepository
    val mathematicsSolver: MathematicsSolver
    val offlineQuestionRecognizer: OfflineQuestionRecognizer

    // Future Phase 4 slots (intentionally null in Phase 3; no cloud AI or online APIs).
    val onlineAIService: OnlineAIService?
    val connectivityMonitor: ConnectivityMonitor?
}

class DefaultAppContainer(
    private val applicationContext: Context
) : AppContainer {

    private val database: AppDatabase by lazy {
        AppDatabase.create(applicationContext)
    }

    override val solutionRepository: SolutionRepository by lazy {
        LocalSolutionRepository(database.solutionDao())
    }

    override val preferencesRepository: PreferencesRepository by lazy {
        DataStorePreferencesRepository(applicationContext.mathGeniusPreferencesDataStore)
    }

    // Phase 2: Pure-Kotlin Offline Mathematics Engine
    override val mathematicsSolver: MathematicsSolver by lazy {
        OfflineMathematicsSolver()
    }

    // Phase 3: Bundled Offline ML Kit + Mathematical Spatial Post-Processor
    override val offlineQuestionRecognizer: OfflineQuestionRecognizer by lazy {
        MlKitOfflineQuestionRecognizer()
    }

    // Phase 4: Optional Online AI & Connectivity Monitoring
    override val onlineAIService: OnlineAIService? = null
    override val connectivityMonitor: ConnectivityMonitor? = null
}
