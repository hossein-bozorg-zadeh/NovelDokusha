package my.noveldokusha.libraryexplorer

import my.noveldokusha.core.appPreferences.LibrarySortOrder
import my.noveldokusha.core.appPreferences.TernaryState
import my.noveldokusha.feature.local_database.BookWithContext

internal fun filterLibraryBooksByTitle(
    books: List<BookWithContext>,
    query: String,
): List<BookWithContext> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return books
    return books.filter { it.book.title.contains(trimmed, ignoreCase = true) }
}

internal fun applyLibraryReadFilter(
    books: List<BookWithContext>,
    filter: TernaryState,
): List<BookWithContext> = when (filter) {
    TernaryState.Active -> books.filter { it.chaptersCount == it.chaptersReadCount }
    TernaryState.Inverse -> books.filter { it.chaptersCount != it.chaptersReadCount }
    TernaryState.Inactive -> books
}

internal fun sortLibraryBooks(
    books: List<BookWithContext>,
    sortOrder: LibrarySortOrder,
): List<BookWithContext> = when (sortOrder) {
    LibrarySortOrder.LAST_READ_DESC -> books.sortedByDescending { it.book.lastReadEpochTimeMilli }
    LibrarySortOrder.LAST_READ_ASC -> books.sortedBy { it.book.lastReadEpochTimeMilli }
    LibrarySortOrder.TITLE_ASC -> books.sortedWith(
        compareBy<BookWithContext> { it.book.title.lowercase() }
            .thenBy { it.book.url }
    )
    LibrarySortOrder.TITLE_DESC -> books.sortedWith(
        compareByDescending<BookWithContext> { it.book.title.lowercase() }
            .thenBy { it.book.url }
    )
}

internal fun hasActiveLibraryFilters(
    filter: TernaryState,
    sortOrder: LibrarySortOrder,
): Boolean = filter != TernaryState.Inactive || sortOrder != LibrarySortOrder.LAST_READ_DESC
