package my.noveldokusha.scraper

import my.noveldokusha.scraper.sources._1stKissNovel
import my.noveldokusha.scraper.sources.ScribbleHub
import my.noveldokusha.scraper.sources.IndoWebnovel
import my.noveldokusha.scraper.sources.LightNovelWorld
import my.noveldokusha.scraper.sources.LightNovelsTranslations
import my.noveldokusha.scraper.sources.ReadNovelFull
import my.noveldokusha.scraper.sources.NovelUpdates
import my.noveldokusha.scraper.sources.Wuxia
import my.noveldokusha.scraper.sources.WuxiaSpot
import my.noveldokusha.scraper.sources.WuxiaWorldEU
import my.noveldokusha.scraper.sources.WuxiaWorld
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

    @Test
    fun `wuxiaworld reads catalog cards`() {
        val books = WuxiaWorld.parseBookCards(load("wuxiaworld_catalog.html"))

        assertEquals(2, books.size)
        assertEquals("I Fell into the Martial World with Instant Kill", books[0].title)
        assertEquals(
            "https://wuxiaworld.site/novel/i-fell-into-the-martial-world-with-instant-kill",
            books[0].url
        )
        assertTrue(
            books[0].coverImageUrl.startsWith(
                "https://cdn.wuxiaworld.site/wp-content/uploads/2026/12/i-fell-into-the-martial-world"
            )
        )
        assertEquals("Hiding Tunnels in Xianxia", books[1].title)
    }

    @Test
    fun `wuxiaworld reads the one-request chapter list`() {
        val chapters = WuxiaWorld.parseChapterList(load("wuxiaworld_chapters.html"))

        assertEquals(3, chapters.size)
        assertEquals("Chapter 1", chapters[0].title)
        assertEquals(
            "https://wuxiaworld.site/novel/the-reincarnated-doctor-wants-a-divorce/chapter-1",
            chapters[0].url
        )
        assertEquals("Chapter 3", chapters[2].title)
    }

    @Test
    fun `wuxiaworld reads chapter text and title`() = runBlocking {
        val source = WuxiaWorld(TestNetworkClient(""))
        val doc = load("wuxiaworld_chapter.html")

        assertEquals("Chapter 1", source.getChapterTitle(doc))
        val text = source.getChapterText(doc).orEmpty()
        assertTrue(text.contains("When Wen Xi opened her eyes again"))
        assertTrue(text.contains("ordinary medical worker"))
    }

    @Test
    fun `wuxiaworld reads cover and description from the novel page`() = runBlocking {
        val html = javaClass.getResourceAsStream("/fixtures/wuxiaworld_novel.html")!!
            .bufferedReader().use { it.readText() }
        val source = WuxiaWorld(TestNetworkClient(html))

        val cover = (source.getBookCoverImageUrl("https://wuxiaworld.site/novel/x") as Response.Success).data
        val description = (source.getBookDescription("https://wuxiaworld.site/novel/x") as Response.Success).data

        assertTrue(cover.orEmpty().contains("thumb_64302a87010ec"))
        assertTrue(description.orEmpty().contains("After witnessing her husband having an affair"))
    }

    @Test
    fun `wuxiaworld follows chapter pagination`() = runBlocking {
        val pageOne = fixtureText("wuxiaworld_chapters.html")
        val pageTwo = fixtureText("wuxiaworld_chapters_page2.html")
        val client = TestNetworkClient(pageOne) { url ->
            if (url.contains("page=2")) pageTwo else pageOne
        }

        val chapters = (WuxiaWorld(client)
            .getChapterList("https://wuxiaworld.site/novel/the-reincarnated-doctor-wants-a-divorce")
            as Response.Success).data

        assertEquals(4, chapters.size)
        assertEquals("Chapter 4", chapters[3].title)
        assertTrue(client.requestedUrls.any { it.contains("chapters?page=2") })
    }

    @Test
    fun `lightnovelstranslations reads the new catalog cards`() = runBlocking {
        val books = LightNovelsTranslations.parseCatalog(load("lnt_catalog.html"))

        assertEquals(2, books.size)
        assertEquals("Faceless Dropout", books[0].title)
        assertEquals(
            "https://lightnovelstranslations.com/novel/faceless-dropout/",
            books[0].url
        )
        assertTrue(books[0].coverImageUrl.contains("Faithless-Dropout"))
        assertEquals("I got a Cheat and Moved to Another World, so I Want to Live as I Like", books[1].title)
    }

    @Test
    fun `lightnovelstranslations walks every volume of the table of contents`() = runBlocking {
        val source = LightNovelsTranslations(TestNetworkClient(fixtureText("lnt_toc.html")))

        val chapters = (source.getChapterList("https://lightnovelstranslations.com/novel/x/") as Response.Success).data

        assertEquals(listOf("Chapter 1", "Chapter 2", "Chapter 51", "Chapter 52"), chapters.map { it.title })
        assertTrue(chapters[0].url.endsWith("/chapter-1/"))
    }

    @Test
    fun `lightnovelstranslations reads chapter title and text`() = runBlocking {
        val source = LightNovelsTranslations(TestNetworkClient(""))
        val doc = load("lnt_chapter.html")

        assertEquals("Chapter 1", source.getChapterTitle(doc))
        val text = source.getChapterText(doc).orEmpty()
        assertTrue(text.contains("Satou Tarou"))
    }

    @Test
    fun `lightnovelworld follows chapter pagination`() = runBlocking {
        val pageOne = fixtureText("lightnovelworld_chapters.html")
        val pageTwo = fixtureText("lightnovelworld_chapters_page2.html")
        val client = TestNetworkClient(pageOne) { url ->
            if (url.endsWith("/page-2")) pageTwo else pageOne
        }

        val chapters = (LightNovelWorld(client)
            .getChapterList("https://www.lightnovelworld.com/novel/the-devil-does-not-need-to-be-defeated")
            as Response.Success).data

        assertEquals(
            listOf("Chapter 0", "Chapter 1", "Chapter 2", "Chapter 3"),
            chapters.map { it.title }
        )
        assertEquals(
            "https://www.lightnovelworld.com/novel/the-devil-does-not-need-to-be-defeated/1349-chapter-1",
            chapters[1].url
        )
        assertTrue(client.requestedUrls.any {
            it == "https://www.lightnovelworld.com/novel/the-devil-does-not-need-to-be-defeated/chapters/page-2"
        })
        assertTrue(client.requestedUrls.none { it.contains("/page-1/page-") })
    }

    @Test
    fun `lightnovelworld stops when pagination repeats`() = runBlocking {
        val client = TestNetworkClient(fixtureText("lightnovelworld_chapters.html"))

        val chapters = (LightNovelWorld(client)
            .getChapterList("https://www.lightnovelworld.com/novel/the-devil-does-not-need-to-be-defeated")
            as Response.Success).data

        assertEquals(2, chapters.size)
        assertEquals(2, client.requestedUrls.size)
    }

    @Test
    fun `indowebnovel reads chapters oldest first`() = runBlocking {
        val source = IndoWebnovel(TestNetworkClient(fixtureText("indowebnovel_book.html")))

        val chapters = (source.getChapterList("https://indowebnovel.id/series/never-die-extra/") as Response.Success).data

        assertEquals(2, chapters.size)
        assertTrue(chapters[0].url.endsWith("never-die-extra-chapter-499-bahasa-indonesia/"))
        assertTrue(chapters[1].url.endsWith("never-die-extra-chapter-500-bahasa-indonesia/"))
    }

    @Test
    fun `indowebnovel reads chapter title and text`() = runBlocking {
        val source = IndoWebnovel(TestNetworkClient(""))
        val doc = load("indowebnovel_chapter.html")

        assertEquals(
            "Never Die Extra – Chapter 1: Prologue. Evan D. Sherden, Dream Bahasa Indonesia",
            source.getChapterTitle(doc)
        )
        assertTrue(source.getChapterText(doc).contains("Suatu hari di bulan Maret"))
    }

    @Test
    fun `1stkissnovel prefers the chapter list on the book page`() = runBlocking {
        val bookUrl = "https://1stkissnovel.org/novel/the-rise-of-the-demon-king/"
        val client = TestNetworkClient(fixtureText("1stkissnovel_book.html"))

        val chapters = (_1stKissNovel(client).getChapterList(bookUrl) as Response.Success).data

        assertEquals(
            listOf("Chapter 1: The Fallen Crown", "Chapter 2: A Silent Oath", "Chapter 3: The Ancient Gate"),
            chapters.map { it.title }
        )
        assertEquals(
            "https://1stkissnovel.org/novel/the-rise-of-the-demon-king/chapter-1/",
            chapters[0].url
        )
        assertEquals(listOf(bookUrl), client.requestedUrls)
    }

    @Test
    fun `1stkissnovel falls back to the ajax chapter endpoint`() = runBlocking {
        val bookUrl = "https://1stkissnovel.org/novel/the-rise-of-the-demon-king/"
        val client = TestNetworkClient("") { url ->
            if (url.endsWith("/ajax/chapters")) {
                fixtureText("1stkissnovel_ajax_chapters.html")
            } else {
                "<html><body><div class=\"listing-chapters_wrap\"></div></body></html>"
            }
        }

        val chapters = (_1stKissNovel(client).getChapterList(bookUrl) as Response.Success).data

        assertEquals(
            listOf("Chapter 1: The Fallen Crown", "Chapter 2: A Silent Oath", "Chapter 3: The Ancient Gate"),
            chapters.map { it.title }
        )
        assertEquals(
            listOf(bookUrl, "${bookUrl}ajax/chapters"),
            client.requestedUrls
        )
    }

    @Test
    fun `1stkissnovel follows book page pagination and keeps reading order`() = runBlocking {
        val bookUrl = "https://1stkissnovel.org/novel/the-rise-of-the-demon-king/"
        val page2Url = "${bookUrl}page/2/"
        val client = TestNetworkClient("") { url ->
            when (url) {
                bookUrl -> fixtureText("1stkissnovel_book_paginated_page1.html")
                page2Url -> fixtureText("1stkissnovel_book_paginated_page2.html")
                else -> ""
            }
        }

        val chapters = (_1stKissNovel(client).getChapterList(bookUrl) as Response.Success).data

        assertEquals(
            listOf(
                "Chapter 1: The Fallen Crown",
                "Chapter 2: A Silent Oath",
                "Chapter 3: The Ancient Gate",
                "Chapter 4: Ashes of the Court",
                "Chapter 5: The Broken Seal",
            ),
            chapters.map { it.title }
        )
        assertEquals(listOf(bookUrl, page2Url), client.requestedUrls)
    }

    @Test
    fun `1stkissnovel resolves relative nextpostslink pagination`() = runBlocking {
        val bookUrl = "https://1stkissnovel.org/novel/the-rise-of-the-demon-king/"
        val page2Url = "${bookUrl}page/2/"
        val client = TestNetworkClient("") { url ->
            when (url) {
                bookUrl -> """
                    <html><body>
                    <ul class="main version-chap">
                        <li class="wp-manga-chapter">
                            <a href="${bookUrl}chapter-2/">Chapter 2: A Silent Oath</a>
                        </li>
                    </ul>
                    <div class="wp-pagenavi">
                        <a class="nextpostslink" href="/novel/the-rise-of-the-demon-king/page/2/">Next</a>
                    </div>
                    </body></html>
                """.trimIndent()
                page2Url -> """
                    <html><body>
                    <ul class="main version-chap">
                        <li class="wp-manga-chapter">
                            <a href="${bookUrl}chapter-1/">Chapter 1: The Fallen Crown</a>
                        </li>
                    </ul>
                    </body></html>
                """.trimIndent()
                else -> ""
            }
        }

        val chapters = (_1stKissNovel(client).getChapterList(bookUrl) as Response.Success).data

        assertEquals(
            listOf("Chapter 1: The Fallen Crown", "Chapter 2: A Silent Oath"),
            chapters.map { it.title }
        )
        assertEquals(listOf(bookUrl, page2Url), client.requestedUrls)
    }

    @Test
    fun `1stkissnovel ignores pagination that points back to the current page`() = runBlocking {
        val bookUrl = "https://1stkissnovel.org/novel/the-rise-of-the-demon-king/"
        val client = TestNetworkClient("") {
            """
            <html><body>
            <ul class="main version-chap">
                <li class="wp-manga-chapter">
                    <a href="https://1stkissnovel.org/novel/the-rise-of-the-demon-king/chapter-1/">Chapter 1: The Fallen Crown</a>
                </li>
            </ul>
            <div class="nav-links"><a class="next page-numbers" href="$bookUrl">Next</a></div>
            </body></html>
            """.trimIndent()
        }

        val chapters = (_1stKissNovel(client).getChapterList(bookUrl) as Response.Success).data

        assertEquals(listOf("Chapter 1: The Fallen Crown"), chapters.map { it.title })
        assertEquals(listOf(bookUrl), client.requestedUrls)
    }

    private fun fixtureText(name: String): String =
        javaClass.getResourceAsStream("/fixtures/$name")!!
            .bufferedReader()
            .use { it.readText() }
}
