package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.repository.SolutionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HistoryFilter(val label: String) {
    ALL("All"),
    BOOKMARKED("Bookmarked")
}

@Immutable
data class HistoryUiState(
    val isLoading: Boolean = true,
    val selectedFilter: HistoryFilter = HistoryFilter.ALL,
    val solutions: List<SolutionRecord> = emptyList(),
    val totalCount: Int = 0,
    val bookmarkedCount: Int = 0
)

class HistoryViewModel(
    private val solutionRepository: SolutionRepository
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(HistoryFilter.ALL)

    val uiState: StateFlow<HistoryUiState> = combine(
        solutionRepository.observeAllSolutions(),
        selectedFilter
    ) { allSolutions, filter ->
        val bookmarked = allSolutions.filter { it.isBookmarked }
        val visible = when (filter) {
            HistoryFilter.ALL -> allSolutions
            HistoryFilter.BOOKMARKED -> bookmarked
        }
        HistoryUiState(
            isLoading = false,
            selectedFilter = filter,
            solutions = visible,
            totalCount = allSolutions.size,
            bookmarkedCount = bookmarked.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HistoryUiState(isLoading = true)
    )

    fun onSelectFilter(filter: HistoryFilter) {
        selectedFilter.value = filter
    }

    fun onToggleBookmark(solutionId: Long, currentlyBookmarked: Boolean) {
        viewModelScope.launch {
            solutionRepository.setBookmarked(solutionId, !currentlyBookmarked)
        }
    }

    fun onDeleteSolution(solutionId: Long) {
        viewModelScope.launch {
            solutionRepository.deleteSolution(solutionId)
        }
    }
}
