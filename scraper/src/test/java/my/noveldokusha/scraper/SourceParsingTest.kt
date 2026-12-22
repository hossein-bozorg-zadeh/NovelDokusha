package my.noveldokusha.scraper

import com.google.gson.JsonParser
import my.noveldokusha.scraper.sources.Dragonholic
import my.noveldokusha.scraper.sources.FreeWebNovel
import my.noveldokusha.scraper.sources.NovelPhoenix
import my.noveldokusha.scraper.sources.ReLibrary
import my.noveldokusha.scraper.sources.ScribbleHub
import my.noveldokusha.scraper.sources.LightNovelWorld
import my.noveldokusha.scraper.sources.LightNovelsTranslations
import my.noveldokusha.scraper.sources.ReadNovelFull
import my.noveldokusha.scraper.sources.NovelUpdates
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
    fun `freewebnovel reads catalog cards`() {
        val books = FreeWebNovel.parseBookCards(load("freewebnovel_books.html"))

        assertEquals(2, books.size)
        assertEquals("Shadow Slave", books[0].title)
        assertEquals("https://freewebnovel.com/novel/shadow-slave", books[0].url)
        assertEquals("https://freewebnovel.com/files/article/image/1/1991/1991s.jpg", books[0].coverImageUrl)
    }

    @Test
    fun `freewebnovel reads chapter ajax and chapter text`() {
        val chapters = FreeWebNovel.parseChapterItems(
            JsonParser.parseString(fixtureText("freewebnovel_chapters.json")).asJsonObject["html"].asString
        )
        assertEquals(listOf("Chapter 1: Nightmare Begins", "Chapter 2: Slave Caravan"), chapters.map { it.title })
        assertEquals("https://freewebnovel.com/novel/shadow-slave/chapter-1", chapters[0].url)

        val doc = load("freewebnovel_chapter.html")
        assertEquals("Chapter 1: Nightmare Begins", FreeWebNovel.parseChapterTitle(doc))
        val text = FreeWebNovel.parseChapterText(doc).orEmpty()
        assertTrue(text.contains("rusty bench"))
        assertTrue(!text.contains("ad()"))
        assertTrue(!text.contains("Chapter 1: Nightmare Begins"))
    }

    @Test
    fun `freewebnovel reads cover, description and paged chapter list`() = runBlocking {
        val chapterJson = fixtureText("freewebnovel_chapters.json")
        val client = TestNetworkClient("") { url ->
            when {
                url.contains("ajax=chapters") -> chapterJson
                else -> fixtureText("freewebnovel_novel.html")
            }
        }
        val source = FreeWebNovel(client)

        val cover = (source.getBookCoverImageUrl("https://freewebnovel.com/novel/shadow-slave") as Response.Success).data
        assertEquals("https://freewebnovel.com/files/article/image/1/1991/1991s.jpg", cover)
        val description = (source.getBookDescription("https://freewebnovel.com/novel/shadow-slave") as Response.Success).data.orEmpty()
        assertTrue(description.contains("Growing up in poverty"))

        val chapters = (source.getChapterList("https://freewebnovel.com/novel/shadow-slave") as Response.Success).data
        assertEquals(2, chapters.size)
        assertTrue(client.requestedUrls.any { it.contains("ajax=chapters") && it.contains("page=1") })
    }

    @Test
    fun `novelphoenix reads catalog cards, chapters and chapter text`() {
        val books = NovelPhoenix.parseBookCards(load("novelphoenix_books.html"))
        assertEquals(2, books.size)
        assertEquals("Shadow Slave", books[0].title)
        assertEquals("https://novelphoenix.com/novel/shadow-slave", books[0].url)
        assertEquals("https://novelphoenix.com/server-1/shadow-slave.jpg", books[0].coverImageUrl)
        assertEquals("https://novelphoenix.com/server-1/necromancer-of-the-shadows.jpg", books[1].coverImageUrl)

        val chapterDoc = load("novelphoenix_chapters.html")
        val chapters = NovelPhoenix.parseChapterList(chapterDoc)
        assertEquals(listOf("Ch. 1 Nightmare Begins", "Ch. 2 Slave Caravan"), chapters.map { it.title })
        assertEquals("https://novelphoenix.com/novel/shadow-slave/chapter-1", chapters[0].url)
        assertEquals(33, NovelPhoenix.lastChapterPage(chapterDoc))

        val chapter = load("novelphoenix_chapter.html")
        assertEquals("Chapter 1 - 1: Nightmare Begins", NovelPhoenix.parseChapterTitle(chapter))
        val text = NovelPhoenix.parseChapterText(chapter).orEmpty()
        assertTrue(text.contains("rusty bench"))
        assertTrue(!text.contains("ads()"))
    }

    @Test
    fun `novelphoenix reads cover and description`() = runBlocking {
        val source = NovelPhoenix(TestNetworkClient(fixtureText("novelphoenix_novel.html")))
        val cover = (source.getBookCoverImageUrl("https://novelphoenix.com/novel/shadow-slave") as Response.Success).data
        assertEquals("https://novelphoenix.com/server-1/shadow-slave.jpg", cover)
        val description = (source.getBookDescription("https://novelphoenix.com/novel/shadow-slave") as Response.Success).data.orEmpty()
        assertTrue(description.contains("Growing up in poverty"))
        assertTrue(!description.contains("Summary"))
    }

    @Test
    fun `relibrary reads catalog, search, chapters and cleaned chapter text`() {
        val books = ReLibrary.parseBookCards(load("relibrary_catalog.html"))
        assertEquals(2, books.size)
        assertEquals("Alchemist Startover", books[0].title)
        assertEquals("https://re-library.com/translations/alchemist-startover/", books[0].url)
        assertTrue(books[0].description.contains("orphan"))

        val results = ReLibrary.parseSearchResults(
            JsonParser.parseString(fixtureText("relibrary_search.json"))
        )
        assertEquals(1, results.size)
        assertEquals("Destiny Unchain Online", results[0].title)
        assertEquals("https://re-library.com/translations/destiny-unchain-online/", results[0].url)

        val novel = load("relibrary_novel.html")
        val chapters = ReLibrary.parseChapterList(novel, "https://re-library.com/translations/destiny-unchain-online/")
        assertEquals(3, chapters.size)
        assertEquals("Prologue 1 - Guild Ranking Competition", chapters[0].title)
        assertEquals(
            "https://re-library.com/translations/destiny-unchain-online/volume-18/chapter-359-recapturing-the-old-imperial-capital/",
            chapters[2].url
        )
        assertEquals("Chapter 359: Recapturing the Old Imperial Capital", chapters[2].title)

        val chapter = load("relibrary_chapter.html")
        assertEquals("Chapter 1 – Into the Virtual World", ReLibrary.parseChapterTitle(chapter))
        val text = ReLibrary.parseChapterText(chapter).orEmpty()
        assertTrue(text.contains("full-dive Virtual Reality"))
        assertTrue(text.contains("The story begins in the virtual world."))
        assertTrue(!text.contains("Leave a comment"))
        assertTrue(!text.contains("Previous"))
        assertTrue(!text.contains("Author: Resn"))
        assertTrue(!text.contains("Share on Facebook"))
        assertTrue(!text.contains("Support Us"))
        assertTrue(!text.contains("Project GB"))
    }

    @Test
    fun `relibrary reads cover and description`() = runBlocking {
        val source = ReLibrary(TestNetworkClient(fixtureText("relibrary_novel.html")))
        val cover = (source.getBookCoverImageUrl("https://re-library.com/translations/destiny-unchain-online/") as Response.Success).data
        assertEquals("https://re-library.com/wp-content/uploads/2023/04/Destiny-Unchain-Online-Resized.jpg", cover)
        val description = (source.getBookDescription("https://re-library.com/translations/destiny-unchain-online/") as Response.Success).data.orEmpty()
        assertTrue(description.contains("VRMMORPG"))
    }

    @Test
    fun `dragonholic reads catalog, search, chapters and chapter text`() = runBlocking {
        val catalog = Dragonholic.parseCatalog(JsonParser.parseString(fixtureText("dragonholic_catalog.json")))
        assertEquals(1, catalog.size)
        assertEquals("Reborn as the Demonic Cult Leader: Please Stop Hugging Me", catalog[0].title)
        assertEquals(
            "https://dragonholictranslations.com/series/reborn-as-the-demonic-cult-leader-please-stop-hugging-me/",
            catalog[0].url
        )
        assertEquals(
            "https://dragonholictranslations.com/wp-content/uploads/2026/12/cover.jpg",
            catalog[0].coverImageUrl
        )

        val search = Dragonholic.parseSearchResults(JsonParser.parseString(fixtureText("dragonholic_search.json")))
        assertEquals(1, search.size)
        assertEquals("The Prince’s Shadow Guard Ran Away", search[0].title)
        assertEquals(
            "https://dragonholictranslations.com/series/the-princes-shadow-guard-ran-away/",
            search[0].url
        )

        val chapters = Dragonholic.parseChapterList(
            JsonParser.parseString(fixtureText("dragonholic_chapters.json")),
            "https://dragonholictranslations.com/series/the-princes-shadow-guard-ran-away/",
        )
        assertEquals(2, chapters.size)
        assertEquals("Chapter 1: Double-Tapped in the Temples", chapters[0].title)
        assertEquals(
            "https://dragonholictranslations.com/series/the-princes-shadow-guard-ran-away/chapter-1/",
            chapters[0].url
        )
        assertEquals("Chapter 2", chapters[1].title)

        val chapter = load("dragonholic_chapter.html")
        assertEquals("Chapter 1 : Double-Tapped in the Temples", Dragonholic.parseChapterTitle(chapter))
        val text = Dragonholic.parseChapterText(chapter).orEmpty()
        assertTrue(text.contains("soul transmigrated"))
        assertTrue(!text.contains("querySelector"))

        val seriesJson = fixtureText("dragonholic_series.json")
        val chaptersJson = fixtureText("dragonholic_chapters.json")
        val client = TestNetworkClient("") { url ->
            if (url.contains("/api/chapters")) chaptersJson else seriesJson
        }
        val source = Dragonholic(client)
        val bookUrl = "https://dragonholictranslations.com/series/the-princes-shadow-guard-ran-away/"
        val cover = (source.getBookCoverImageUrl(bookUrl) as Response.Success).data
        assertEquals("https://dragonholictranslations.com/wp-content/uploads/2026/12/rrss55-1-240x300.png", cover)
        val description = (source.getBookDescription(bookUrl) as Response.Success).data.orEmpty()
        assertTrue(description.contains("Secret Guard"))
        val fetchedChapters = (source.getChapterList(bookUrl) as Response.Success).data
        assertEquals(2, fetchedChapters.size)
        assertTrue(client.requestedUrls.any { it.contains("/api/chapters") && it.contains("series_id=860581") })
    }

    private fun fixtureText(name: String): String =
        javaClass.getResourceAsStream("/fixtures/$name")!!
            .bufferedReader()
            .use { it.readText() }
}
