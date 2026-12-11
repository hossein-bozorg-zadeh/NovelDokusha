package my.noveldokusha.scraper.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldokusha.core.LanguageCode
import my.noveldokusha.core.PagedList
import my.noveldokusha.core.Response
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.postPayload
import my.noveldokusha.network.postRequest
import my.noveldokusha.network.toDocument
import my.noveldokusha.network.tryConnect
import my.noveldokusha.scraper.AdaptiveSelectors
import my.noveldokusha.scraper.R
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.TextExtractor
import my.noveldokusha.scraper.domain.BookResult
import my.noveldokusha.scraper.domain.ChapterResult
import org.jsoup.nodes.Document

/**
 * Source for https://www.wuxiaspot.com
 *
 * Everything is server rendered. The chapter list is split in pages of 100 and
 * loaded through `/e/extend/fy.php?page=N&wjm={slug}`; the chapter text is in
 * `div.chapter-content`.
 */
class WuxiaSpot(
    private val networkClient: NetworkClient
) : SourceInterface.Catalog {
    override val id = "wuxiaspot"
    override val nameStrId = R.string.source_name_wuxiaspot
    override val baseUrl = BASE_URL
    override val catalogUrl = "https://www.wuxiaspot.com/list/all/all-newstime-0.html"
    override val iconUrl = "https://www.wuxiaspot.com/favicon.ico"
    override val language = LanguageCode.ENGLISH

    override suspend fun getBookCoverImageUrl(bookUrl: String): Response<String?> =
        withContext(Dispatchers.Default) {
            tryConnect {
                val doc = networkClient.get(bookUrl).toDocument()
                AdaptiveSelectors
                    .selectFirst(doc, "wuxiaspot.cover", "figure.cover img", ".novel-cover img", ".cover img")
                    ?.let { it.attr("data-src").ifBlank { it.attr("src") } }
                    ?.takeIf { it.isNotBlank() }
            }
        }

    override suspend fun getBookDescription(bookUrl: String): Response<String?> =
        withContext(Dispatchers.Default) {
            tryConnect {
                val doc = networkClient.get(bookUrl).toDocument()
                AdaptiveSelectors
                    .selectFirst(doc, "wuxiaspot.summary", "div.summary div.content", "#info .content")
                    ?.let { TextExtractor.get(it).trim() }
                    ?.takeIf { it.isNotBlank() }
            }
        }

    override suspend fun getChapterTitle(doc: Document): String =
        withContext(Dispatchers.Default) { parseChapterTitle(doc) }

    override suspend fun getChapterText(doc: Document): String =
        withContext(Dispatchers.Default) { parseChapterText(doc) }

    override suspend fun getChapterList(bookUrl: String): Response<List<ChapterResult>> =
        withContext(Dispatchers.Default) {
            tryConnect {
                val bookDoc = networkClient.get(bookUrl).toDocument()
                val slug = bookUrl
                    .substringAfterLast("/novel/")
                    .substringBefore(".")
                val chapters = parseChapterList(bookDoc).toMutableList()

                for (page in 1..chapterPages(bookDoc)) {
                    val pageUrl = "${BASE_URL}e/extend/fy.php?page=$page&wjm=$slug"
                    parseChapterList(networkClient.get(pageUrl).toDocument())
                        .let { chapters.addAll(it) }
                }

                chapters
                    .distinctBy { it.url }
                    .sortedBy { chapterNumber(it.url) }
            }
        }

    override suspend fun getCatalogList(index: Int): Response<PagedList<BookResult>> =
        withContext(Dispatchers.Default) {
            tryConnect {
                val url = "${BASE_URL}list/all/all-newstime-$index.html"
                val doc = networkClient.get(url).toDocument()
                val next = index + 1
                PagedList(
                    list = parseBookCards(doc),
                    index = index,
                    isLastPage = doc.selectFirst("a[href*=\"all-newstime-$next.html\"]") == null
                )
            }
        }

    override suspend fun getCatalogSearch(
        index: Int,
        input: String
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val response = networkClient.call(
                postRequest("${BASE_URL}e/search/index.php").postPayload {
                    add("show", "title")
                    add("tempid", "1")
                    add("tbname", "news")
                    add("keyboard", input)
                },
                followRedirects = true
            )
            val searchId = response.request.url.queryParameter("searchid")
            val landingDoc = response.toDocument()
            val doc = if (index > 0 && searchId != null) {
                val pageUrl = "${BASE_URL}e/search/result/index.php?page=$index&searchid=$searchId"
                networkClient.get(pageUrl).toDocument()
            } else {
                landingDoc
            }
            PagedList(
                list = parseBookCards(doc),
                index = index,
                isLastPage = searchId == null ||
                    doc.selectFirst("a[href*=\"page=${index + 1}&\"]") == null
            )
        }
    }

    companion object {
        const val BASE_URL = "https://www.wuxiaspot.com/"

        private val pageParam = Regex("""[?&]page=(\d+)""")
        private val chapterNumberRegex = Regex("""_(\d+)\.html""")

        private fun absoluteUrl(href: String, baseUrl: String): String =
            if (href.startsWith("http")) href else baseUrl + href.removePrefix("/")

        internal fun parseBookCards(
            doc: Document,
            baseUrl: String = BASE_URL
        ): List<BookResult> =
            AdaptiveSelectors
                .select(doc, "wuxiaspot.books", "li.novel-item > a[href]", "li.novel-item a[href]")
                .mapNotNull { link ->
                    val href = link.attr("href").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val title = link.selectFirst("h4.novel-title")?.text()
                        ?.takeIf { it.isNotBlank() }
                        ?: link.attr("title").takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    val cover = link.selectFirst("img")
                        ?.let { it.attr("data-src").ifBlank { it.attr("src") } }
                        ?.takeIf { it.isNotBlank() }
                        ?: ""
                    BookResult(
                        title = title,
                        url = absoluteUrl(href, baseUrl),
                        coverImageUrl = cover
                    )
                }
                .distinctBy { it.url }

        internal fun parseChapterList(
            doc: Document,
            baseUrl: String = BASE_URL
        ): List<ChapterResult> =
            AdaptiveSelectors
                .select(
                    doc,
                    "wuxiaspot.chapters",
                    "ul.chapter-list li a[href]",
                    ".chapter-list li a[href]"
                )
                .mapNotNull { link ->
                    val href = link.attr("href").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val title = link.selectFirst("strong.chapter-title")?.text()
                        ?.takeIf { it.isNotBlank() }
                        ?: link.attr("title").takeIf { it.isNotBlank() }
                        ?: link.text()
                    ChapterResult(title = title, url = absoluteUrl(href, baseUrl))
                }

        internal fun parseChapterTitle(doc: Document): String =
            AdaptiveSelectors.text(
                doc,
                "wuxiaspot.chapter.title",
                "header.chapter-header .titles h2",
                ".titles h2",
                "h2"
            ) ?: ""

        internal fun parseChapterText(doc: Document): String =
            AdaptiveSelectors
                .selectFirst(
                    doc,
                    "wuxiaspot.chapter.text",
                    "div.chapter-content",
                    "#chapter-content",
                    ".chapter-content"
                )
                ?.apply {
                    select("script, style, ins, iframe, div[align=center]").remove()
                }
                ?.let { TextExtractor.get(it).trim() }
                ?: ""

        internal fun chapterPages(doc: Document): Int =
            AdaptiveSelectors
                .select(doc, "wuxiaspot.chapter.pages", "a[href*=\"fy.php\"]", "a[href*=fy.php]")
                .mapNotNull { pageParam.find(it.attr("href"))?.groupValues?.get(1)?.toIntOrNull() }
                .maxOrNull()
                ?: 0

        internal fun chapterNumber(url: String): Int =
            chapterNumberRegex.find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }
}
