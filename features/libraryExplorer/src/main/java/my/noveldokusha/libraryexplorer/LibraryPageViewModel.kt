package my.noveldokusha.libraryexplorer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import my.noveldoksuha.coreui.BaseViewModel
import my.noveldoksuha.data.AppRepository
import my.noveldoksuha.interactor.WorkersInteractions
import my.noveldokusha.core.Toasty
import my.noveldokusha.core.appPreferences.AppPreferences
import my.noveldokusha.core.domain.LibraryCategory
import my.noveldokusha.core.utils.toState
import javax.inject.Inject

@HiltViewModel
internal class LibraryPageViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val preferences: AppPreferences,
    private val toasty: Toasty,
    private val workersInteractions: WorkersInteractions,
) : BaseViewModel() {
    var isPullRefreshing by mutableStateOf(false)
    val listReading by createPageList(isShowCompleted = false)
    val listCompleted by createPageList(isShowCompleted = true)

    init {
        viewModelScope.launch {
            workersInteractions.libraryUpdatesRunning().collect {
                isPullRefreshing = it
            }
        }
    }

    private fun createPageList(isShowCompleted: Boolean) = appRepository.libraryBooks
        .getBooksInLibraryWithContextFlow
        .map { it.filter { book -> book.book.completed == isShowCompleted } }
        .combine(preferences.LIBRARY_FILTER_READ.flow()) { list, filterRead ->
            applyLibraryReadFilter(list, filterRead)
        }
        .combine(preferences.LIBRARY_SORT_ORDER.flow()) { list, sortOrder ->
            sortLibraryBooks(list, sortOrder)
        }
        .toState(viewModelScope, listOf())

    fun onLibraryCategoryRefresh(libraryCategory: LibraryCategory) {
        toasty.show(R.string.updating_library_notice)
        workersInteractions.checkForLibraryUpdates(libraryCategory)
    }
}
