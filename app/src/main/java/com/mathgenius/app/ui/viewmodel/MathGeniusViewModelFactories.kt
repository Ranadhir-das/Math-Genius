package com.mathgenius.app.ui.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mathgenius.app.di.AppContainer
import com.mathgenius.math.model.MathCategory

/**
 * Explicit [ViewModelProvider.Factory] helpers backed by [AppContainer].
 * Avoids reflection and annotation-processing overhead while remaining trivial to fake in tests.
 */
object MathGeniusViewModelFactories {

    fun mainFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { MainViewModel(container.preferencesRepository) }
    }

    fun homeFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            HomeViewModel(
                solutionRepository = container.solutionRepository,
                preferencesRepository = container.preferencesRepository,
                reachabilityManager = container.backendReachabilityManager
            )
        }
    }

    fun solverFactory(
        container: AppContainer,
        initialCategory: MathCategory? = null,
        initialExpression: String? = null
    ): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            SolverViewModel(
                preferencesRepository = container.preferencesRepository,
                solutionRepository = container.solutionRepository,
                mathematicsSolver = container.mathematicsSolver,
                initialCategory = initialCategory,
                initialExpression = initialExpression,
                orchestrator = container.intelligentMathOrchestrator
            )
        }
    }

    fun historyFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { HistoryViewModel(container.solutionRepository) }
    }

    fun settingsFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            SettingsViewModel(
                preferencesRepository = container.preferencesRepository,
                aiTutorRepository = container.aiTutorRepository,
                reachabilityManager = container.backendReachabilityManager
            )
        }
    }

    fun solutionDetailsFactory(
        container: AppContainer,
        solutionId: Long
    ): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            SolutionDetailsViewModel(
                solutionId = solutionId,
                solutionRepository = container.solutionRepository,
                aiTutorRepository = container.aiTutorRepository,
                orchestrator = container.intelligentMathOrchestrator
            )
        }
    }

    fun scannerFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            ScannerViewModel(
                preferencesRepository = container.preferencesRepository,
                recognizer = container.offlineQuestionRecognizer,
                mathematicsSolver = container.mathematicsSolver,
                solutionRepository = container.solutionRepository,
                aiTutorRepository = container.aiTutorRepository,
                orchestrator = container.intelligentMathOrchestrator
            )
        }
    }

    fun aiAssistantFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            AiAssistantViewModel(
                aiTutorRepository = container.aiTutorRepository,
                orchestrator = container.intelligentMathOrchestrator
            )
        }
    }
}
