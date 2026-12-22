package my.noveldokusha.scraper.sources

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldokusha.core.LanguageCode
import my.noveldokusha.core.PagedList
import my.noveldokusha.core.Response
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.add
import my.noveldokusha.network.addPath
import my.noveldokusha.network.getRequest
import my.noveldokusha.network.ifCase
import my.noveldokusha.network.toDocument
import my.noveldokusha.network.toJson
import my.noveldokusha.network.toUrlBuilderSafe
import my.noveldokusha.network.tryConnect
import my.noveldokusha.scraper.R
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.TextExtractor
import my.noveldokusha.scraper.domain.BookResult
import my.noveldokusha.scraper.domain.ChapterResult
import okhttp3.Headers
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * freewebnovel.com is server rendered:
 * - catalog and search: `/sort/latest-release/{page}` and `/search?keyword=`
 * - book page: `h1.tit`, `.m-desc .txt .inner`
 * - table of contents: JSON endpoint `?ajax=chapters&page=N&pageSize=100`
 * - chapter: `#article` (title in the first `h4`)
 */
class FreeWebNovel(
    private val networkClient: NetworkClient
) : SourceInterface.Catalog {
    override val id = "free_web_novel"
    override val nameStrId = R.string.source_name_free_web_novel
    override val baseUrl = "https://freewebnovel.com/"
    override val catalogUrl = "https://freewebnovel.com/sort/latest-release"
    override val iconUrl = "https://freewebnovel.com/favicon.ico"
    override val language = LanguageCode.ENGLISH

    override suspend fun getChapterTitle(doc: Document): String? =
        withContext(Dispatchers.Default) { parseChapterTitle(doc) }

    override suspend fun getChapterText(doc: Document): String? =
        withContext(Dispatchers.Default) { parseChapterText(doc) }

    override suspend fun getBookCoverImageUrl(
        bookUrl: String
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            val doc = networkClient.get(bookUrl).toDocument()
            doc.selectFirst("meta[property=og:image]")
                ?.attr("content")
                ?.takeIf { it.isNotBlank() }
                ?: doc.selectFirst(".pic img[src]")?.attr("src")?.let { absoluteUrl(it) }
        }
    }

    override suspend fun getBookDescription(
        bookUrl: String
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            val doc = networkClient.get(bookUrl).toDocument()
            doc.selectFirst(".m-desc .txt .inner")
                ?.let { TextExtractor.get(it).trim() }
                ?.takeIf { it.isNotBlank() }
                ?: doc.selectFirst("meta[name=description]")
                    ?.attr("content")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
        }
    }

    override suspend fun getChapterList(
        bookUrl: String
    ): Response<List<ChapterResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val chapters = mutableListOf<ChapterResult>()
            var page = 1
            var totalPages = 1
            while (page <= totalPages) {
                val json = networkClient.call(
                    getRequest(
                        url = chaptersUrl(bookUrl, page),
                        headers = AJAX_HEADERS,
                    )
                ).use { it.toJson() }
                val root = JsonParser.parseString(json.toString())
                totalPages = root.takeIf { it.isJsonObject }
                    ?.asJsonObject
                    ?.get("totalPage")
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asInt
                    ?: 1
                val html = root.asJsonObject.get("html")?.asString.orEmpty()
                chapters += parseChapterItems(html, baseUrl)
                if (totalPages <= 0 || page >= totalPages || html.isBlank()) break
                page++
            }
            chapters.distinctBy { it.url }
        }
    }

    override suspend fun getCatalogList(
        index: Int
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val page = index + 1
            val url = if (page == 1) catalogUrl else "$catalogUrl/$page"
            val doc = networkClient.get(url).toDocument()
            PagedList(
                list = parseBookCards(doc, baseUrl),
                index = index,
                isLastPage = isLastPage(doc, page),
            )
        }
    }

    override suspend fun getCatalogSearch(
        index: Int,
        input: String
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            if (input.isBlank())
                return@tryConnect PagedList.createEmpty(index = index)

            val page = index + 1
            val url = baseUrl.toUrlBuilderSafe().apply {
                addPath("search")
                add("keyword", input)
                ifCase(page > 1) { add("page", page) }
            }
            val doc = networkClient.get(url).toDocument()
            PagedList(
                list = parseBookCards(doc, baseUrl),
                index = index,
                isLastPage = isLastPage(doc, page),
            )
        }
    }

    private fun chaptersUrl(bookUrl: String, page: Int): String {
        val separator = if (bookUrl.contains('?')) "&" else "?"
        return "$bookUrl${separator}ajax=chapters&page=$page&pageSize=$CHAPTERS_PER_PAGE"
    }

    private fun absoluteUrl(href: String): String =
        if (href.startsWith("http")) href else baseUrl + href.removePrefix("/")

    companion object {
        private const val CHAPTERS_PER_PAGE = 100
        private val AJAX_HEADERS = Headers.Builder()
            .add("X-Requested-With", "XMLHttpRequest")
            .add("Accept", "application/json")
            .build()
        private val pageParam = Regex("""[?&]page=(\d+)""")

        internal fun parseBookCards(
            doc: Document,
            baseUrl: String = "https://freewebnovel.com/",
        ): List<BookResult> =
            doc.select("div.li-row")
                .mapNotNull { row ->
                    val link = row.selectFirst("h3.tit a[href]") ?: return@mapNotNull null
                    val href = link.attr("href").takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    val cover = row.selectFirst(".pic img[src]")?.attr("src")
                        ?.takeIf { it.isNotBlank() }
                        ?.let { if (it.startsWith("http")) it else baseUrl + it.removePrefix("/") }
                        .orEmpty()
                    BookResult(
                        title = link.text().trim(),
                        url = if (href.startsWith("http")) href else baseUrl + href.removePrefix("/"),
                        coverImageUrl = cover,
                    )
                }
                .distinctBy { it.url }

        internal fun parseChapterItems(
            html: String,
            baseUrl: String = "https://freewebnovel.com/",
        ): List<ChapterResult> =
            Jsoup.parse(html)
                .select("a.con[href]")
                .mapNotNull { link ->
                    val href = link.attr("href").takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    val title = link.attr("title").trim().ifBlank { link.text().trim() }
                    if (title.isBlank()) return@mapNotNull null
                    ChapterResult(
                        title = title,
                        url = if (href.startsWith("http")) href else baseUrl + href.removePrefix("/"),
                    )
                }

        internal fun parseChapterTitle(doc: Document): String? =
            (doc.selectFirst("#article h4")
                ?: doc.selectFirst("span.chapter"))
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotBlank() }

        internal fun parseChapterText(doc: Document): String? {
            val article = doc.selectFirst("#article")?.clone() ?: return null
            article.select("h4, script, style, ins, iframe, .adsbygoogle").remove()
            return TextExtractor.get(article).trim().takeIf { it.isNotBlank() }
        }

        private fun isLastPage(doc: Document, page: Int): Boolean {
            val pages = doc.select("a[href]").mapNotNull { link ->
                val href = link.attr("href")
                pageParam.find(href)?.groupValues?.get(1)?.toIntOrNull()
                    ?: Regex("""/sort/latest-release/(\d+)""").find(href)?.groupValues?.get(1)?.toIntOrNull()
            }
            return page >= (pages.maxOrNull() ?: page)
        }
    }
}
