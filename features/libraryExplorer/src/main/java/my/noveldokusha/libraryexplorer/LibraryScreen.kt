package my.noveldokusha.libraryexplorer

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import my.noveldoksuha.coreui.components.BookSettingsDialog
import my.noveldoksuha.coreui.components.BookSettingsDialogState
import my.noveldoksuha.coreui.components.TopAppBarSearch
import my.noveldoksuha.coreui.theme.ColorNotice
import my.noveldokusha.navigation.NavigationRouteViewModel
import my.noveldokusha.feature.local_database.BookMetadata

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    navigationRouteViewModel: NavigationRouteViewModel = viewModel()
) {
    val libraryModel: LibraryViewModel = viewModel()

    val context by rememberUpdatedState(LocalContext.current)
    var showDropDown by remember { mutableStateOf(false) }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
        snapAnimationSpec = null,
        flingAnimationSpec = null
    )
    val activeFilters = libraryModel.hasActiveFilters

    fun openBook(book: my.noveldokusha.feature.local_database.tables.Book) {
        navigationRouteViewModel.chapters(
            context = context,
            bookMetadata = BookMetadata(
                title = book.title,
                url = book.url
            )
        ).let(context::startActivity)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            if (searchActive) {
                TopAppBarSearch(
                    focusRequester = searchFocusRequester,
                    searchTextInput = searchQuery,
                    onSearchTextChange = { searchQuery = it },
                    onClose = {
                        searchActive = false
                        searchQuery = ""
                    },
                    onTextDone = {},
                    containerColor = MaterialTheme.colorScheme.surface,
                    placeholderText = stringResource(R.string.search_library),
                )
            } else {
                TopAppBar(
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    title = {
                        Text(
                            text = stringResource(id = R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall
                        )
                    },
                    actions = {
                        IconButton(onClick = { searchActive = true }) {
                            Icon(
                                Icons.Filled.Search,
                                stringResource(R.string.search_library)
                            )
                        }
                        IconButton(
                            onClick = { libraryModel.showBottomSheet = !libraryModel.showBottomSheet }
                        ) {
                            BadgedBox(
                                badge = {
                                    if (activeFilters) {
                                        Badge(containerColor = ColorNotice)
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Filled.FilterList,
                                    stringResource(R.string.filter),
                                    tint = if (activeFilters) ColorNotice else LocalContentColor.current
                                )
                            }
                        }
                        IconButton(
                            onClick = { showDropDown = !showDropDown }
                        ) {
                            Box {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    stringResource(R.string.options_panel)
                                )
                                LibraryDropDown(
                                    expanded = showDropDown,
                                    onDismiss = { showDropDown = false }
                                )
                            }
                        }
                    }
                )
            }
        },
        content = { innerPadding ->
            LibraryScreenBody(
                tabs = LibraryTab.entries,
                innerPadding = innerPadding,
                topAppBarState = scrollBehavior.state,
                searchQuery = searchQuery,
                hasActiveFilters = activeFilters,
                onClearAll = {
                    searchQuery = ""
                    searchActive = false
                    libraryModel.resetFilters()
                },
                onBookClick = { book ->
                    openBook(book.book)
                },
                onBookLongClick = {
                    libraryModel.bookSettingsDialogState = BookSettingsDialogState.Show(
                        book = it.book,
                        chaptersCount = it.chaptersCount,
                        chaptersReadCount = it.chaptersReadCount,
                    )
                }
            )
        }
    )

    // Book selected options dialog
    when (val state = libraryModel.bookSettingsDialogState) {
        is BookSettingsDialogState.Show -> {
            val book = libraryModel.getBook(state.book.url)
                .collectAsState(initial = state.book)
                .value

            BookSettingsDialog(
                book = book,
                chaptersReadCount = state.chaptersReadCount,
                chaptersCount = state.chaptersCount,
                onDismiss = { libraryModel.bookSettingsDialogState = BookSettingsDialogState.Hide },
                onToggleCompleted = { libraryModel.bookCompletedToggle(state.book.url) },
                onOpenBook = {
                    libraryModel.bookSettingsDialogState = BookSettingsDialogState.Hide
                    openBook(book)
                },
                onFindOtherSources = {
                    libraryModel.bookSettingsDialogState = BookSettingsDialogState.Hide
                    navigationRouteViewModel.sourceFinder(
                        context = context,
                        bookUrl = book.url,
                        bookTitle = book.title,
                    ).let(context::startActivity)
                },
                onRemoveFromLibrary = {
                    libraryModel.bookSettingsDialogState = BookSettingsDialogState.Hide
                    libraryModel.removeBook(state.book.url)
                }
            )
        }

        else -> Unit
    }

    LibraryBottomSheet(
        visible = libraryModel.showBottomSheet,
        onDismiss = { libraryModel.showBottomSheet = false }
    )
}
