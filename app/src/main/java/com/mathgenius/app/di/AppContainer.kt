package com.mathgenius.app.di

import android.content.Context
import com.mathgenius.app.BuildConfig
import com.mathgenius.app.data.local.AppDatabase
import com.mathgenius.app.data.ocr.MlKitOfflineQuestionRecognizer
import com.mathgenius.app.data.preferences.DataStorePreferencesRepository
import com.mathgenius.app.data.preferences.mathGeniusPreferencesDataStore
import com.mathgenius.app.data.remote.RetrofitOnlineAiService
import com.mathgenius.app.data.repository.LocalSolutionRepository
import com.mathgenius.app.domain.contract.ConnectivityMonitor
import com.mathgenius.app.domain.contract.OfflineQuestionRecognizer
import com.mathgenius.app.domain.contract.OnlineAIService
import com.mathgenius.app.domain.repository.AiTutorRepository
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.math.contract.MathematicsSolver
import com.mathgenius.math.engine.OfflineMathematicsSolver
import kotlinx.coroutines.flow.first

/**
 * Lightweight manual dependency container.
 *
 * Keeps Gradle builds simple, APK size minimal, and cold-start overhead low on
 * 3GB/4GB RAM Android phones. Every repository, solver, OCR recognizer, and optional
 * Phase 4 online AI service is lazily created and cleanly replaceable in tests.
 */
interface AppContainer {
    val solutionRepository: SolutionRepository
    val preferencesRepository: PreferencesRepository
    val mathematicsSolver: MathematicsSolver
    val offlineQuestionRecognizer: OfflineQuestionRecognizer
    val onlineAIService: OnlineAIService?
    val aiTutorRepository: AiTutorRepository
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

    // Phase 2: Pure-Kotlin Offline Mathematics Engine (always authoritative & independent)
    override val mathematicsSolver: MathematicsSolver by lazy {
        OfflineMathematicsSolver()
    }

    // Phase 3: Bundled Offline ML Kit + Mathematical Spatial Post-Processor
    override val offlineQuestionRecognizer: OfflineQuestionRecognizer by lazy {
        MlKitOfflineQuestionRecognizer()
    }

    // Phase 4: Optional Online AI Service via Math Genius Django Backend (zero keys on Android)
    override val onlineAIService: OnlineAIService by lazy {
        RetrofitOnlineAiService(
            baseUrlProvider = {
                val overrideUrl = preferencesRepository.userPreferences.first().aiBackendBaseUrl
                overrideUrl.ifBlank { BuildConfig.AI_BACKEND_BASE_URL }
            }
        )
    }

    override val aiTutorRepository: AiTutorRepository by lazy {
        AiTutorRepository(
            onlineAiService = onlineAIService,
            mathematicsSolver = mathematicsSolver,
            solutionRepository = solutionRepository
        )
    }

    // Phase 5: Automatic connectivity-based online/offline mode switching (reserved)
    override val connectivityMonitor: ConnectivityMonitor? = null
}
