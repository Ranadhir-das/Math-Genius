package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.data.network.BackendReachabilityManager
import com.mathgenius.app.domain.model.AppAvailabilitySnapshot
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.repository.PreferencesRepository
import com.mathgenius.app.domain.repository.SolutionRepository
import com.mathgenius.math.model.MathCategory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val categories: List<MathCategory> = MathCategory.entries,
    val recentSolutions: List<SolutionRecord> = emptyList(),
    val showCategoryDescriptions: Boolean = true,
    val availability: AppAvailabilitySnapshot = AppAvailabilitySnapshot()
)

class HomeViewModel(
    private val solutionRepository: SolutionRepository,
    preferencesRepository: PreferencesRepository,
    reachabilityManager: BackendReachabilityManager? = null
) : ViewModel() {

    private val availabilityFlow = reachabilityManager?.availability
        ?: flowOf(AppAvailabilitySnapshot())

    val uiState: StateFlow<HomeUiState> = combine(
        solutionRepository.observeRecentSolutions(limit = RECENT_SOLUTIONS_LIMIT),
        preferencesRepository.userPreferences,
        availabilityFlow
    ) { recent, prefs, availability ->
        HomeUiState(
            isLoading = false,
            categories = MathCategory.entries,
            recentSolutions = recent,
            showCategoryDescriptions = prefs.showCategoryDescriptions,
            availability = availability
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(isLoading = true)
    )

    fun onToggleBookmark(solutionId: Long, currentlyBookmarked: Boolean) {
        viewModelScope.launch {
            solutionRepository.setBookmarked(solutionId, !currentlyBookmarked)
        }
    }

    companion object {
        const val RECENT_SOLUTIONS_LIMIT = 5
    }
}
