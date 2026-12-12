package my.noveldokusha.scraper

import my.noveldokusha.scraper.sources.ScribbleHub
import my.noveldokusha.scraper.sources.ReadNovelFull
import my.noveldokusha.scraper.sources.NovelUpdates
import my.noveldokusha.scraper.sources.Wuxia
import my.noveldokusha.scraper.sources.WuxiaSpot
import my.noveldokusha.scraper.sources.WuxiaWorldEU
import kotlinx.coroutines.runBlocking
import my.noveldokusha.core.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Offline fixture tests for the scrapers. These run on the JVM, never touch the
 * network, and are the regression net for markup changes (Scrapling's
 * "development mode / replay" idea).
 */
class SourceParsingTest {

    private fun load(name: String): Document {
        val html = requireNotNull(javaClass.getResourceAsStream("/fixtures/$name")) {
            "Missing fixture $name"
        }.bufferedReader().use { it.readText() }
        return Jsoup.parse(html)
    }

    @Before
    fun resetAdaptiveSelectors() {
        AdaptiveSelectors.reset()
    }

    @Test
    fun `wuxiaworldeu reads book cards`() {
        val books = WuxiaWorldEU.parseBookCards(load("wuxiaworldeu_books.html"))

        assertEquals(2, books.size)
        assertEquals("Shadow Slave", books[0].title)
        assertEquals("https://www.wuxiaworld.eu/novel/shadow-slave", books[0].url)
        assertEquals("https://cdn.wuxiaworld.eu/covers/v1/shadow-240.webp", books[0].coverImageUrl)
        assertEquals("", books[1].coverImageUrl)
    }

    @Test
    fun `wuxiaworldeu reads chapter list and cleans titles`() {
        val chapters = WuxiaWorldEU.parseChapterList(load("wuxiaworldeu_chapters.html"))

        assertEquals(3, chapters.size)
        assertEquals("Chapter 1: Game Start", chapters[0].title)
        assertEquals("Chapter 3: Third", chapters[2].title)
        assertEquals(
            "https://www.wuxiaworld.eu/chapter/armipotent-1",
            chapters[0].url
        )
    }

    @Test
    fun `wuxiaworldeu reads chapter title and text`() {
        val doc = load("wuxiaworldeu_chapter.html")

        assertEquals("Chapter 1 - Game Start", WuxiaWorldEU.parseChapterTitle(doc))
        assertTrue(WuxiaWorldEU.parseChapterText(doc).contains("Pudong, Shanghai"))
    }

    @Test
    fun `wuxiaspot reads book cards`() {
        val books = WuxiaSpot.parseBookCards(load("wuxiaspot_books.html"))

        assertEquals(2, books.size)
        assertEquals("Emperor of the Source", books[0].title)
        assertEquals(
            "https://www.wuxiaspot.com/novel/emperor-of-the-source.html",
            books[0].url
        )
        assertEquals("/d/file/p2026/knhkmv5b33l.jpg", books[0].coverImageUrl)
    }

    @Test
    fun `wuxiaspot reads chapter list and pagination`() {
        val doc = load("wuxiaspot_chapters.html")
        val chapters = WuxiaSpot.parseChapterList(doc)

        assertEquals(2, chapters.size)
        assertEquals("Chapter 1: Awakening Ceremony", chapters[0].title)
        assertEquals(
            "https://www.wuxiaspot.com/novel/emperor-of-the-source_1.html",
            chapters[0].url
        )
        assertEquals(5, WuxiaSpot.chapterPages(doc))
        assertEquals(2, WuxiaSpot.chapterNumber(chapters[1].url))
    }

    @Test
    fun `wuxiaspot removes ads from chapter text`() {
        val text = WuxiaSpot.parseChapterText(load("wuxiaspot_chapter.html"))

        assertTrue(text.contains("2316, Earth."))
        assertTrue(!text.contains("page_01.js"))
    }

    @Test
    fun `adaptive selector falls back when primary markup disappears`() {
        val doc = load("wuxiaspot_chapter_alt.html")

        assertEquals("Chapter 9: Fallback", WuxiaSpot.parseChapterTitle(doc))
        assertTrue(WuxiaSpot.parseChapterText(doc).contains("fallback still works"))
    }

    @Test
    fun `scribblehub reads catalog cards`() {
        val books = ScribbleHub.parseBookCards(load("scribblehub_books.html"))

        assertEquals(2, books.size)
        assertEquals("Dungeons and Dalliances", books[0].title)
        assertEquals(
            "https://www.scribblehub.com/series/662502/dungeons-and-dalliances/",
            books[0].url
        )
        assertEquals(
            "https://cdn.scribblehub.com/seriesimg/mid/33/mid_662502.jpg",
            books[0].coverImageUrl
        )
        assertEquals("https://www.scribblehub.com/series/135885/all-my-toys/", books[1].url)
    }

    @Test
    fun `scribblehub sorts the table of contents oldest first`() {
        val chapters = ScribbleHub.parseChapterList(load("scribblehub_chapters.html"))

        assertEquals(3, chapters.size)
        assertEquals("7.111 – Dungeon Day", chapters[0].title)
        assertEquals("7.113 – Portal Demonstrations II", chapters[2].title)
    }

    @Test
    fun `scribblehub reads the complete TOC fragment returned by admin-ajax`() {
        val chapters = ScribbleHub.parseChapterList(load("scribblehub_toc_all.html"))

        assertEquals(15, chapters.size)
        assertEquals("7.43 – Reunited", chapters[0].title)
        assertEquals("7.57 – Street Show", chapters[14].title)
        assertEquals(
            "https://www.scribblehub.com/read/662502-dungeons-and-dalliances/chapter/1399222/",
            chapters[14].url
        )
    }

    @Test
    fun `scribblehub reads the livesearch result fragment`() {
        val books = ScribbleHub.parseSearchResults(load("scribblehub_search.html"))

        assertEquals(2, books.size)
        assertEquals("Dungeons and Dalliances", books[0].title)
        assertEquals("https://www.scribblehub.com/series/135885/all-my-toys/", books[1].url)
        assertEquals(
            "https://cdn.scribblehub.com/seriesimg/mid/33/mid_662502.jpg",
            books[0].coverImageUrl
        )
    }

    @Test
    fun `scribblehub extracts the series id from a book url`() {
        assertEquals(
            "662502",
            ScribbleHub.seriesId("https://www.scribblehub.com/series/662502/dungeons-and-dalliances/")
        )
        assertEquals(null, ScribbleHub.seriesId("https://www.scribblehub.com/series/"))
    }

    @Test
    fun `scribblehub reads a real chapter page and strips ads`() {
        val doc = load("scribblehub_chapter_real.html")

        assertEquals("Chapter 1: Triggs", ScribbleHub.parseChapterTitle(doc))
        val text = ScribbleHub.parseChapterText(doc)
        assertTrue(text.contains("This dream again"))
        assertTrue(text.contains("The young man moaned"))
        assertTrue(!text.contains("Advertisement"))
    }

    @Test
    fun `scribblehub reads toc page count from pagination script`() {
        val doc = load("scribblehub_chapters.html")

        assertEquals(26, ScribbleHub.tocPages(doc))
    }

    @Test
    fun `scribblehub falls back to chapter count when script is missing`() {
        val doc = load("scribblehub_toc_fallback.html")

        assertEquals(3, ScribbleHub.tocPages(doc))
    }

    @Test
    fun `scribblehub strips ads from chapter text`() {
        val doc = load("scribblehub_chapter.html")

        assertEquals("7.113 - Portal Demonstrations II", ScribbleHub.parseChapterTitle(doc))
        val text = ScribbleHub.parseChapterText(doc)
        assertTrue(text.contains("Natalie stepped through it"))
        assertTrue(!text.contains("Advertisement"))
        assertTrue(!text.contains("page_01.js"))
    }

    @Test
    fun `readnovelfull reads catalog cards and detects a next page`() = runBlocking {
        val source = ReadNovelFull(TestNetworkClient(""))

        val response = source.parseToBooks(load("readnovelfull_books.html"), index = 0)
        val page = (response as Response.Success).data

        assertEquals(2, page.list.size)
        assertEquals("World Defying Dan God", page.list[0].title)
        assertEquals(
            "https://readnovelfull.com/world-defying-dan-god-v1.html",
            page.list[0].url
        )
        assertEquals(
            "https://img.readnovelfull.com/thumb/t-200x89/World-Defying-Dan-God-I9g93loiB3.jpg",
            page.list[0].coverImageUrl
        )
        assertFalse(page.isLastPage)
    }

    @Test
    fun `readnovelfull reads the chapter archive`() {
        val chapters = ReadNovelFull(TestNetworkClient(""))
            .parseChapterList(load("readnovelfull_chapters.html"))

        assertEquals(3, chapters.size)
        assertEquals("Chapter 1 - Another Monday Morning", chapters[0].title)
        assertEquals(
            "https://readnovelfull.com/the-primal-hunter/chapter-1-another-monday-morning.html",
            chapters[0].url
        )
    }

    @Test
    fun `readnovelfull reads chapter text`() = runBlocking {
        val source = ReadNovelFull(TestNetworkClient(""))

        val text = source.getChapterText(load("readnovelfull_chapter.html")).orEmpty()

        assertTrue(text.contains("It was just another boring Monday morning"))
        assertTrue(text.contains("Jake, previously enjoying the sweet embrace"))
    }

    @Test
    fun `readnovelfull reads cover and description from the series page`() = runBlocking {
        val html = javaClass.getResourceAsStream("/fixtures/readnovelfull_series.html")!!
            .bufferedReader().use { it.readText() }
        val source = ReadNovelFull(TestNetworkClient(html))

        val cover = (source.getBookCoverImageUrl("https://readnovelfull.com/book.html") as Response.Success).data
        val description = (source.getBookDescription("https://readnovelfull.com/book.html") as Response.Success).data

        assertEquals(
            "https://img.readnovelfull.com/thumb/t-300x439/the-primal-hunter-1755834259.jpg",
            cover
        )
        assertTrue(description.orEmpty().contains("On just another normal Monday"))
    }

    @Test
    fun `readnovelfull reports a missing novel id instead of crashing`() = runBlocking {
        val source = ReadNovelFull(TestNetworkClient("<html><body>no rating</body></html>"))

        val response = source.getChapterList("https://readnovelfull.com/book.html")

        assertTrue(response is Response.Error)
    }

    @Test
    fun `wuxia reports a missing novel id instead of crashing`() = runBlocking {
        val source = Wuxia(TestNetworkClient("<html><body>no chapters</body></html>"))

        val response = source.getChapterList("https://www.wuxia.blog/novel/x")

        assertTrue(response is Response.Error)
    }

    @Test
    fun `novelupdates reports a missing novel id instead of crashing`() = runBlocking {
        val source = NovelUpdates(TestNetworkClient("<html><body>no form</body></html>"))

        val response = source.getChapterList("https://www.novelupdates.com/series/x/")

        assertTrue(response is Response.Error)
    }
}
