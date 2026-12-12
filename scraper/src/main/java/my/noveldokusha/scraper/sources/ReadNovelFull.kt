package my.noveldokusha.scraper.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldokusha.core.LanguageCode
import my.noveldokusha.core.PagedList
import my.noveldokusha.core.Response
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.add
import my.noveldokusha.network.addPath
import my.noveldokusha.network.toDocument
import my.noveldokusha.network.toUrlBuilderSafe
import my.noveldokusha.network.tryConnect
import my.noveldokusha.network.tryFlatConnect
import my.noveldokusha.scraper.R
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.TextExtractor
import my.noveldokusha.scraper.domain.BookResult
import my.noveldokusha.scraper.domain.ChapterResult
import org.jsoup.nodes.Document

/**
 * Novel main page (chapter list) example:
 * https://readnovelfull.com/reincarnation-of-the-strongest-sword-god-v2.html
 * Chapter url example:
 * https://readnovelfull.com/reincarnation-of-the-strongest-sword-god/chapter-1-starting-over-v1.html
 */
class ReadNovelFull(
    private val networkClient: NetworkClient
) : SourceInterface.Catalog {
    override val id = "read_novel_full"
    override val nameStrId = R.string.source_name_read_novel_full
    override val baseUrl = BASE_URL
    override val catalogUrl = "https://readnovelfull.com/novel-list/most-popular-novel"
    override val language = LanguageCode.ENGLISH

    override suspend fun getChapterTitle(doc: Document): String? = null

    override suspend fun getChapterText(doc: Document): String? = withContext(Dispatchers.Default) {
        val content = doc.selectFirst("#chr-content")
            ?: doc.selectFirst("div.chr-content")
            ?: doc.selectFirst("#chapter-content")
        content?.let { TextExtractor.get(it) }?.takeIf { it.isNotBlank() }
    }

    override suspend fun getBookCoverImageUrl(
        bookUrl: String
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            val doc = networkClient.get(bookUrl).toDocument()
            doc.selectFirst(".book img[src]")
                ?.attr("src")
                ?.takeIf { it.isNotBlank() }
                ?: doc.selectFirst("meta[property=og:image]")
                    ?.attr("content")
                    ?.takeIf { it.isNotBlank() }
        }
    }

    override suspend fun getBookDescription(
        bookUrl: String
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            val doc = networkClient.get(bookUrl).toDocument()
            (doc.selectFirst("#tab-description") ?: doc.selectFirst(".desc-text"))
                ?.let { TextExtractor.get(it) }
                ?.takeIf { it.isNotBlank() }
        }
    }

    override suspend fun getChapterList(
        bookUrl: String
    ): Response<List<ChapterResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val doc = networkClient.get(bookUrl).toDocument()
            val id = doc.selectFirst("#rating")
                ?.attr("data-novel-id")
                ?.takeIf { it.isNotBlank() }
                ?: throw java.io.IOException("Novel id not found on $bookUrl")

            val url = "https://readnovelfull.com/ajax/chapter-archive"
                .toUrlBuilderSafe()
                .add("novelId", id)
                .toString()

            parseChapterList(networkClient.get(url).toDocument())
        }
    }

    override suspend fun getCatalogList(
        index: Int
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryFlatConnect {
            val page = index + 1
            val url = catalogUrl
                .toUrlBuilderSafe()
                .apply {
                    if (page > 1) add("page", page)
                }
            val doc = networkClient.get(url).toDocument()
            parseToBooks(doc, index)
        }
    }

    override suspend fun getCatalogSearch(
        index: Int,
        input: String
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryFlatConnect {
            if (input.isBlank())
                return@tryFlatConnect Response.Success(PagedList.createEmpty(index = index))

            val page = index + 1
            val url = baseUrl
                .toUrlBuilderSafe()
                .addPath("novel-list", "search")
                .apply {
                    add("keyword", input)
                    if (page > 1) add("page", page)
                }.toString()

            val doc = networkClient.get(url).toDocument()
            parseToBooks(doc, index)
        }
    }

    internal suspend fun parseToBooks(
        doc: Document,
        index: Int
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val container = doc.selectFirst(".col-novel-main.archive")
                ?: doc.selectFirst(".col-novel-main")
            val books = container
                ?.select(".row")
                .orEmpty()
                .mapNotNull { row ->
                    val link = row.selectFirst("h3.novel-title a[href]")
                        ?: row.selectFirst(".novel-title a[href]")
                        ?: row.selectFirst(".title a[href]")
                        ?: return@mapNotNull null
                    val title = link.text().trim().takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    BookResult(
                        title = title,
                        url = absoluteUrl(link.attr("href")),
                        coverImageUrl = row.selectFirst("img[src]")?.attr("src").orEmpty()
                    )
                }
                .distinctBy { it.url }

            PagedList(
                list = books,
                index = index,
                isLastPage = isLastCatalogPage(doc)
            )
        }
    }

    /** Links in the AJAX chapter archive; they are all chapter links. */
    internal fun parseChapterList(
        doc: Document,
        baseUrl: String = BASE_URL
    ): List<ChapterResult> =
        doc.select("li a[href*=/chapter-]")
            .mapNotNull { link ->
                val href = link.attr("href").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val title = link.selectFirst(".nchr-text")
                    ?.text()
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: link.attr("title").trim().takeIf { it.isNotBlank() }
                    ?: link.text().trim().takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                ChapterResult(title = title, url = absoluteUrl(href, baseUrl))
            }
            .distinctBy { it.url }

    private fun isLastCatalogPage(doc: Document): Boolean {
        val navigation = doc.selectFirst("ul.pagination") ?: return true
        val next = navigation.selectFirst("li.next")
        if (next != null) {
            return next.hasClass("disabled") || next.selectFirst("a[href]") == null
        }
        return navigation.select("li a[href]").isEmpty()
    }

    private fun absoluteUrl(href: String, baseUrl: String = BASE_URL): String =
        if (href.startsWith("http")) href else baseUrl + href.removePrefix("/")

    companion object {
        const val BASE_URL = "https://readnovelfull.com/"
    }
}
