package my.noveldokusha.features.chapterslist

import my.noveldokusha.feature.local_database.ChapterWithContext
import my.noveldokusha.feature.local_database.tables.Chapter
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterFiltersTest {
    private fun chapter(
        title: String,
        read: Boolean = false,
        downloaded: Boolean = false,
    ) = ChapterWithContext(
        chapter = Chapter(
            title = title,
            url = title,
            bookUrl = "book",
            position = 0,
            read = read,
        ),
        downloaded = downloaded,
        lastReadChapter = false,
    )

    @Test
    fun filtersByQueryReadStateAndDownload() {
        val one = chapter("Chapter One", read = true, downloaded = true)
        val two = chapter("Chapter Two", read = false, downloaded = true)
        val three = chapter("Bonus", read = false, downloaded = false)
        val chapters = listOf(one, two, three)

        assertEquals(chapters, filterChapters(chapters, "", ChapterFilter.ALL))
        assertEquals(listOf(two, three), filterChapters(chapters, "", ChapterFilter.UNREAD))
        assertEquals(listOf(one), filterChapters(chapters, "", ChapterFilter.READ))
        assertEquals(listOf(one, two), filterChapters(chapters, "", ChapterFilter.DOWNLOADED))
        assertEquals(listOf(two), filterChapters(chapters, "two", ChapterFilter.UNREAD))
        assertEquals(listOf(three), filterChapters(chapters, "bonus", ChapterFilter.ALL))
    }
}
