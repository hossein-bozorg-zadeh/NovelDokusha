package my.noveldokusha.libraryexplorer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import my.noveldoksuha.coreui.BaseViewModel
import my.noveldoksuha.coreui.components.BookSettingsDialogState
import my.noveldoksuha.data.AppRepository
import my.noveldokusha.core.appPreferences.AppPreferences
import my.noveldokusha.core.appPreferences.LibrarySortOrder
import my.noveldokusha.core.appPreferences.TernaryState
import my.noveldokusha.core.utils.asMutableStateOf
import javax.inject.Inject

@HiltViewModel
internal class LibraryViewModel @Inject constructor(
    appPreferences: AppPreferences,
    private val appRepository: AppRepository,
    stateHandle: SavedStateHandle,
) : BaseViewModel() {
    var bookSettingsDialogState by stateHandle.asMutableStateOf<BookSettingsDialogState>(
        key = "bookSettingsDialogState",
        default = { BookSettingsDialogState.Hide },
    )
    var showBottomSheet by stateHandle.asMutableStateOf("showBottomSheet") { false }

    var readFilter by appPreferences.LIBRARY_FILTER_READ.state(viewModelScope)
    var sortOrder by appPreferences.LIBRARY_SORT_ORDER.state(viewModelScope)

    val hasActiveFilters: Boolean
        get() = hasActiveLibraryFilters(readFilter, sortOrder)

    fun selectReadFilter(filter: TernaryState) {
        readFilter = filter
    }

    fun selectSortOrder(order: LibrarySortOrder) {
        sortOrder = order
    }

    fun resetFilters() {
        readFilter = TernaryState.Inactive
        sortOrder = LibrarySortOrder.LAST_READ_DESC
    }

    fun bookCompletedToggle(bookUrl: String) {
        viewModelScope.launch {
            val book = appRepository.libraryBooks.get(bookUrl) ?: return@launch
            appRepository.libraryBooks.update(book.copy(completed = !book.completed))
        }
    }

    fun removeBook(bookUrl: String) {
        viewModelScope.launch {
            appRepository.libraryBooks.remove(bookUrl)
        }
    }

    fun getBook(bookUrl: String) = appRepository.libraryBooks.getFlow(bookUrl).filterNotNull()
}
