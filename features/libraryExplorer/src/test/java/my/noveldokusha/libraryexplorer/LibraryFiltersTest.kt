package my.noveldokusha.libraryexplorer

import my.noveldokusha.core.appPreferences.LibrarySortOrder
import my.noveldokusha.core.appPreferences.TernaryState
import my.noveldokusha.feature.local_database.BookWithContext
import my.noveldokusha.feature.local_database.tables.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFiltersTest {
    private fun book(
        title: String,
        url: String = title,
        total: Int = 10,
        read: Int = 0,
        lastRead: Long = 0,
    ) = BookWithContext(
        book = Book(
            title = title,
            url = url,
            lastReadEpochTimeMilli = lastRead,
        ),
        chaptersCount = total,
        chaptersReadCount = read,
    )

    @Test
    fun titleSearchMatchesCaseInsensitiveAndIgnoresBlank() {
        val books = listOf(book("The Beginning"), book("Another Story"))
        assertEquals(books, filterLibraryBooksByTitle(books, "  "))
        assertEquals(listOf("The Beginning"), filterLibraryBooksByTitle(books, "begin").map { it.book.title })
    }

    @Test
    fun readFilterSplitsFinishedAndUnreadBooks() {
        val finished = book("Finished", read = 10)
        val unread = book("Unread", read = 2)
        val books = listOf(finished, unread)
        assertEquals(listOf(finished), applyLibraryReadFilter(books, TernaryState.Active))
        assertEquals(listOf(unread), applyLibraryReadFilter(books, TernaryState.Inverse))
        assertEquals(books, applyLibraryReadFilter(books, TernaryState.Inactive))
    }

    @Test
    fun sortOrdersWork() {
        val a = book("Alpha", lastRead = 10)
        val b = book("beta", lastRead = 20)
        val c = book("Gamma", lastRead = 30)
        val books = listOf(b, c, a)
        assertEquals(
            listOf(c, b, a),
            sortLibraryBooks(books, LibrarySortOrder.LAST_READ_DESC)
        )
        assertEquals(
            listOf(a, b, c),
            sortLibraryBooks(books, LibrarySortOrder.LAST_READ_ASC)
        )
        assertEquals(
            listOf(a, b, c),
            sortLibraryBooks(books, LibrarySortOrder.TITLE_ASC)
        )
        assertEquals(
            listOf(c, b, a),
            sortLibraryBooks(books, LibrarySortOrder.TITLE_DESC)
        )
    }

    @Test
    fun activeFiltersOnlyWhenNonDefault() {
        assertFalse(hasActiveLibraryFilters(TernaryState.Inactive, LibrarySortOrder.LAST_READ_DESC))
        assertTrue(hasActiveLibraryFilters(TernaryState.Active, LibrarySortOrder.LAST_READ_DESC))
        assertTrue(hasActiveLibraryFilters(TernaryState.Inactive, LibrarySortOrder.TITLE_ASC))
    }
}
