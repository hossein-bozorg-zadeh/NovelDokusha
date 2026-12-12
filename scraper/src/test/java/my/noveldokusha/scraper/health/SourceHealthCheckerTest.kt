package my.noveldokusha.scraper.health

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import my.noveldokusha.core.LanguageCode
import my.noveldokusha.core.PagedList
import my.noveldokusha.core.Response
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.domain.BookResult
import my.noveldokusha.scraper.domain.ChapterResult
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SourceHealthCheckerTest {

    private val checker = SourceHealthChecker(
        networkClient = FakeNetworkClient(),
        catalogTimeoutMs = 500,
        chaptersTimeoutMs = 500,
        chapterTimeoutMs = 500,
    )

    @Test
    fun `ok when the catalog returns books`() = runBlocking {
        val result = checker.check(FakeSource(books = listOf(book("Shadow Slave"))))

        assertEquals(SourceHealthChecker.Status.OK, result.status)
        assertTrue(result.detail.contains("1 books"))
        assertTrue(result.detail.contains("Shadow Slave"))
    }

    @Test
    fun `empty when the catalog page has no cards`() = runBlocking {
        val result = checker.check(FakeSource(books = emptyList()))

        assertEquals(SourceHealthChecker.Status.EMPTY, result.status)
    }

    @Test
    fun `failed when the catalog request returns an error`() = runBlocking {
        val result = checker.check(
            FakeSource(catalogError = Response.Error("HTTP 503", IOException("503")))
        )

        assertEquals(SourceHealthChecker.Status.FAILED, result.status)
        assertEquals("HTTP 503", result.error)
    }

    @Test
    fun `deep check verifies chapters and chapter text`() = runBlocking {
        val result = checker.check(
            FakeSource(
                books = listOf(book("Shadow Slave")),
                chapters = listOf(ChapterResult("Chapter 1", "https://example.com/c1")),
                chapterText = "Sunny opened the gate.",
            ),
            deep = true,
        )

        assertEquals(SourceHealthChecker.Status.OK, result.status)
        assertTrue(result.detail.contains("1 chapters"))
        assertTrue(result.detail.contains("22 chars"))
    }

    @Test
    fun `deep check fails when chapter text is blank`() = runBlocking {
        val result = checker.check(
            FakeSource(
                books = listOf(book("Shadow Slave")),
                chapters = listOf(ChapterResult("Chapter 1", "https://example.com/c1")),
                chapterText = "  ",
            ),
            deep = true,
        )

        assertEquals(SourceHealthChecker.Status.FAILED, result.status)
        assertTrue(result.error.orEmpty().contains("empty"))
    }

    @Test
    fun `a hanging source times out instead of stalling the run`() = runBlocking {
        val result = checker.check(FakeSource(books = listOf(book("Slow")), catalogDelayMs = 5_000))

        assertEquals(SourceHealthChecker.Status.FAILED, result.status)
        assertEquals("Timed out", result.detail)
    }

    private fun book(title: String) = BookResult(title = title, url = "https://example.com/$title")

    private class FakeSource(
        private val books: List<BookResult> = emptyList(),
        private val chapters: List<ChapterResult> = emptyList(),
        private val chapterText: String = "",
        private val catalogError: Response.Error? = null,
        private val catalogDelayMs: Long = 0,
    ) : SourceInterface.Catalog {
        override val id = "fake"
        override val nameStrId = 0
        override val baseUrl = "https://example.com/"
        override val catalogUrl = "https://example.com/catalog"
        override val language = LanguageCode.ENGLISH

        override suspend fun getChapterList(bookUrl: String): Response<List<ChapterResult>> =
            Response.Success(chapters)

        override suspend fun getCatalogList(index: Int): Response<PagedList<BookResult>> {
            if (catalogDelayMs > 0) delay(catalogDelayMs)
            catalogError?.let { return it }
            return Response.Success(
                PagedList(list = books, index = index, isLastPage = true)
            )
        }

        override suspend fun getCatalogSearch(
            index: Int,
            input: String
        ): Response<PagedList<BookResult>> = Response.Success(
            PagedList(list = emptyList(), index = index, isLastPage = true)
        )

        override suspend fun getChapterText(doc: Document): String = chapterText
    }

    private class FakeNetworkClient : NetworkClient {
        override suspend fun call(request: Request.Builder, followRedirects: Boolean): okhttp3.Response =
            throw UnsupportedOperationException()

        override suspend fun get(url: String): okhttp3.Response {
            val request = Request.Builder().url(url).build()
            return okhttp3.Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(
                    "<html><body><div id=\"chp_raw\"><p>Sunny opened the gate.</p></div></body></html>"
                        .toResponseBody("text/html".toMediaType())
                )
                .build()
        }

        override suspend fun get(url: android.net.Uri.Builder): okhttp3.Response =
            get(url.build().toString())
    }
}
