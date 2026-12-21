package com.mathgenius.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mathgenius.app.domain.model.SolutionRecord
import com.mathgenius.app.domain.repository.SolutionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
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
    val bookmarkedCount: Int = 0,
    val hasMore: Boolean = false
)

/**
 * Windowed/paginated history ViewModel designed for 3GB/4GB RAM devices.
 * Loads only [PAGE_SIZE] rows initially via SQL `LIMIT`, preventing large solution
 * histories (including diagram JSON payloads) from loading all rows into RAM at once.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val solutionRepository: SolutionRepository
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(HistoryFilter.ALL)
    private val pageLimit = MutableStateFlow(PAGE_SIZE)

    private val pagedSolutionsFlow = combine(selectedFilter, pageLimit) { filter, limit ->
        filter to limit
    }.flatMapLatest { (filter, limit) ->
        when (filter) {
            HistoryFilter.ALL -> solutionRepository.observeRecentSolutions(limit = limit)
            HistoryFilter.BOOKMARKED -> solutionRepository.observeBookmarkedSolutionsPaged(limit = limit)
        }
    }

    val uiState: StateFlow<HistoryUiState> = combine(
        pagedSolutionsFlow,
        solutionRepository.observeTotalCount(),
        solutionRepository.observeBookmarkedCount(),
        selectedFilter
    ) { visible, totalCount, bookmarkedCount, filter ->
        val activeTotal = when (filter) {
            HistoryFilter.ALL -> totalCount
            HistoryFilter.BOOKMARKED -> bookmarkedCount
        }
        HistoryUiState(
            isLoading = false,
            selectedFilter = filter,
            solutions = visible,
            totalCount = totalCount,
            bookmarkedCount = bookmarkedCount,
            hasMore = visible.size < activeTotal
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HistoryUiState(isLoading = true)
    )

    fun onSelectFilter(filter: HistoryFilter) {
        selectedFilter.value = filter
        pageLimit.value = PAGE_SIZE
    }

    fun onLoadMore() {
        pageLimit.value += PAGE_SIZE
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

    companion object {
        const val PAGE_SIZE = 30
    }
}
