package my.noveldokusha.scraper.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldokusha.core.LanguageCode
import my.noveldokusha.core.PagedList
import my.noveldokusha.core.Response
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.add
import my.noveldokusha.network.addPath
import my.noveldokusha.network.ifCase
import my.noveldokusha.network.postRequest
import my.noveldokusha.network.toDocument
import my.noveldokusha.network.toUrlBuilderSafe
import my.noveldokusha.network.tryConnect
import my.noveldokusha.scraper.R
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.TextExtractor
import my.noveldokusha.scraper.domain.BookResult
import my.noveldokusha.scraper.domain.ChapterResult
import org.jsoup.nodes.Document
import timber.log.Timber
import java.io.IOException
import java.net.URI

class _1stKissNovel(
    private val networkClient: NetworkClient
) : SourceInterface.Catalog {
    override val id = "1stkissnovel"
    override val nameStrId = R.string.source_name_1stkissnovel
    override val catalogUrl = "https://1stkissnovel.org/novel/?m_orderby=alphabet"
    override val baseUrl = "https://1stkissnovel.org/"
    override val iconUrl =
        "https://1stkissnovel.org/wp-content/uploads/2023/04/cropped-Im-3-32x32.png"
    override val language = LanguageCode.ENGLISH


    override suspend fun getBookCoverImageUrl(
        bookUrl: String
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            networkClient.get(bookUrl).toDocument()
                .selectFirst("div.summary_image")
                ?.selectFirst("img[src]")
                ?.attr("src")
        }
    }

    override suspend fun getBookDescription(
        bookUrl: String
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            networkClient.get(bookUrl).toDocument()
                .selectFirst(".summary__content.show-more")
                ?.let { TextExtractor.get(it) }
        }
    }

    override suspend fun getChapterList(
        bookUrl: String
    ): Response<List<ChapterResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            // Prefer the server-rendered table of contents on the book page.
            // The site often blocks the admin-ajax endpoint, and when it does
            // not block it both responses use the same chapter markup.
            val pageChapters = try {
                loadBookPageChapters(bookUrl)
            } catch (e: IOException) {
                Timber.w(e, "Could not load 1stKissNovel chapters from $bookUrl")
                emptyList()
            }

            if (pageChapters.isNotEmpty()) return@tryConnect pageChapters

            // Built as a string so the JVM unit tests do not need Android's
            // Uri.Builder (same reason as LightNovelWorld's chapter list).
            val ajaxUrl = bookUrl.trimEnd('/') + "/ajax/chapters"
            parseChapterList(networkClient.call(postRequest(ajaxUrl)).toDocument())
        }
    }

    /**
     * Reads the book-page TOC and follows explicit pagination links (WordPress
     * `nav-links` / `wp-pagenavi`) when a long book splits its chapters over
     * several pages. Pages are collected newest-first and reversed once so the
     * returned list is always oldest-first, even across page boundaries.
     */
    private suspend fun loadBookPageChapters(bookUrl: String): List<ChapterResult> {
        val newestFirst = mutableListOf<ChapterResult>()
        val visited = mutableSetOf<String>()
        var url: String? = bookUrl
        var page = 0
        while (url != null && page < MAX_CHAPTER_PAGES) {
            if (!visited.add(url)) break
            val doc = networkClient.get(url).toDocument()
            newestFirst += parseChapterListNewestFirst(doc)
            url = nextChapterListPageUrl(doc, url)
            page++
        }
        return newestFirst.distinctBy { it.url }.asReversed()
    }

    internal fun nextChapterListPageUrl(doc: Document, currentUrl: String): String? {
        val href = nextPageSelectors.firstNotNullOfOrNull { selector ->
            doc.selectFirst(selector)?.attr("href")?.trim()?.takeIf { it.isNotBlank() }
        } ?: return null
        val resolved = runCatching { URI(currentUrl).resolve(href).toString() }.getOrNull()
            ?: return null
        if (!resolved.startsWith("http://") && !resolved.startsWith("https://")) return null
        return resolved.takeIf { it != currentUrl }
    }

    private fun parseChapterListNewestFirst(doc: Document): List<ChapterResult> =
        doc.select(".wp-manga-chapter a[href]")
            .map {
                ChapterResult(
                    title = it.text(),
                    url = it.attr("href")
                )
            }

    internal fun parseChapterList(doc: Document): List<ChapterResult> =
        parseChapterListNewestFirst(doc).asReversed()

    private companion object {
        const val MAX_CHAPTER_PAGES = 100
        val nextPageSelectors = listOf(
            "a.next.page-numbers[href]",
            "a.nextpostslink[href]",
            ".nav-links a.next[href]",
            ".pagination a.next[href]",
            "a.next[href]",
        )
    }

    override suspend fun getCatalogList(
        index: Int
    ) = withContext(Dispatchers.Default) {
        tryConnect {
            val url = when (val page = index + 1) {
                1 -> catalogUrl
                else -> baseUrl
                    .toUrlBuilderSafe()
                    .addPath("novel", "page", page.toString())
                    .add("m_orderby", "alphabet")
                    .toString()
            }

            val doc = networkClient.get(url).toDocument()
            doc.select(".page-item-detail")
                .mapNotNull { it.selectFirst("a[href]") }
                .map {
                    val coverImageUrl = it.selectFirst("img[src]")?.attr("src")
                    BookResult(
                        title = it.attr("title"),
                        url = it.attr("href"),
                        coverImageUrl = coverImageUrl ?: "",
                    )
                }
                .let {
                    PagedList(
                        list = it,
                        index = index,
                        isLastPage = isLastPage(doc)
                    )
                }
        }
    }

    override suspend fun getCatalogSearch(
        index: Int,
        input: String
    ) = withContext(Dispatchers.Default) {
        tryConnect {
            val page = index + 1
            val url = baseUrl
                .toUrlBuilderSafe()
                .ifCase(page != 1) { addPath("page", page.toString()) }
                .add("s", input)
                .add("post_type", "wp-manga")

            val doc = networkClient.get(url).toDocument()
            doc.select(".row.c-tabs-item__content")
                .mapNotNull { it.selectFirst("a[href]") }
                .map {
                    val coverImageUrl = it.selectFirst("img[src]")?.attr("src")
                    BookResult(
                        title = it.attr("title"),
                        url = it.attr("href"),
                        coverImageUrl = coverImageUrl ?: "",
                    )
                }
                .let {
                    PagedList(
                        list = it,
                        index = index,
                        isLastPage = isLastPage(doc)
                    )
                }
        }
    }

    private fun isLastPage(doc: Document) = when (val nav = doc.selectFirst("div.wp-pagenavi")) {
        null -> true
        else -> nav.children().last()?.`is`(".current") ?: true
    }
}