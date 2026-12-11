package my.noveldokusha.scraper.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldokusha.core.LanguageCode
import my.noveldokusha.core.PagedList
import my.noveldokusha.core.Response
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.ifCase
import my.noveldokusha.network.toDocument
import my.noveldokusha.network.toUrlBuilderSafe
import my.noveldokusha.network.tryConnect
import my.noveldokusha.scraper.AdaptiveSelectors
import my.noveldokusha.scraper.R
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.TextExtractor
import my.noveldokusha.scraper.domain.BookResult
import my.noveldokusha.scraper.domain.ChapterResult
import org.jsoup.nodes.Document

/**
 * Source for https://www.wuxiaworld.eu
 *
 * The site is server rendered (Next.js SSR), so no JS execution is needed.
 * Chapters are paginated 100 per page through `/novel/{slug}?page=N#chapters`,
 * and the actual text lives in `#chapter-content`.
 */
class WuxiaWorldEU(
    private val networkClient: NetworkClient
) : SourceInterface.Catalog {
    override val id = "wuxia_world_eu"
    override val nameStrId = R.string.source_name_wuxia_world_eu
    override val baseUrl = BASE_URL
    override val catalogUrl = "https://www.wuxiaworld.eu/browse"
    override val iconUrl = "https://www.wuxiaworld.eu/favicon.ico"
    override val language = LanguageCode.ENGLISH

    override suspend fun getBookCoverImageUrl(bookUrl: String): Response<String?> =
        withContext(Dispatchers.Default) {
            tryConnect {
                networkClient.get(bookUrl).toDocument()
                    .selectFirst("meta[property=og:image]")
                    ?.attr("content")
                    ?.takeIf { it.isNotBlank() }
            }
        }

    override suspend fun getBookDescription(bookUrl: String): Response<String?> =
        withContext(Dispatchers.Default) {
            tryConnect {
                val doc = networkClient.get(bookUrl).toDocument()
                AdaptiveSelectors
                    .selectFirst(doc, "wuxiaworldeu.synopsis", "#synopsis-text", "[id*=synopsis]", ".synopsis")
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
                val firstDoc = networkClient.get(bookUrl).toDocument()
                val lastPage = lastChapterPage(firstDoc)
                val chapters = parseChapterList(firstDoc).toMutableList()

                for (page in 2..lastPage) {
                    val pageUrl = bookUrl.toUrlBuilderSafe()
                        .appendQueryParameter("page", page.toString())
                        .toString()
                    parseChapterList(networkClient.get(pageUrl).toDocument())
                        .let { chapters.addAll(it) }
                }

                chapters.distinctBy { it.url }
            }
        }

    override suspend fun getCatalogList(index: Int): Response<PagedList<BookResult>> =
        withContext(Dispatchers.Default) {
            tryConnect {
                val page = index + 1
                val url = catalogUrl
                    .toUrlBuilderSafe()
                    .ifCase(page > 1) { appendQueryParameter("page", page.toString()) }
                    .toString()
                val doc = networkClient.get(url).toDocument()
                val hasNextPage = doc.selectFirst("a[href*=\"page=${page + 1}\"]") != null
                PagedList(
                    list = parseBookCards(doc),
                    index = index,
                    isLastPage = !hasNextPage
                )
            }
        }

    override suspend fun getCatalogSearch(
        index: Int,
        input: String
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val page = index + 1
            val url = "$BASE_URL/search"
                .toUrlBuilderSafe()
                .appendQueryParameter("q", input)
                .ifCase(page > 1) { appendQueryParameter("page", page.toString()) }
                .toString()
            val doc = networkClient.get(url).toDocument()
            PagedList(
                list = parseBookCards(doc),
                index = index,
                isLastPage = doc.selectFirst("a[href*=\"page=${page + 1}\"]") == null
            )
        }
    }

    companion object {
        const val BASE_URL = "https://www.wuxiaworld.eu/"

        private fun absoluteUrl(href: String, baseUrl: String): String =
            if (href.startsWith("http")) href else baseUrl + href.removePrefix("/")

        internal fun parseBookCards(
            doc: Document,
            baseUrl: String = BASE_URL
        ): List<BookResult> =
            AdaptiveSelectors
                .select(doc, "wuxiaworldeu.books", "a[href^=\"/novel/\"]", "a[href*=\"/novel/\"]")
                .mapNotNull { link ->
                    val title = link.selectFirst("h3")?.text()
                        ?.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    val href = link.attr("href").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val cover = link.selectFirst("img")
                        ?.attr("src")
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
                    "wuxiaworldeu.chapters",
                    "ol[aria-label^=\"Chapters of\"] li a[href]",
                    "ol[aria-label*=\"Chapters\"] li a[href]"
                )
                .mapNotNull { link ->
                    val href = link.attr("href").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val number = link.parent()?.attr("data-n").orEmpty()
                    val name = link.selectFirst("span.min-w-0")
                        ?.text()
                        ?.trim()
                        ?.trimStart(',', ':', '-', '–', '—', ' ')
                        ?.trim()
                        .orEmpty()
                    val title = when {
                        number.isNotBlank() && name.isNotBlank() -> "Chapter $number: $name"
                        number.isNotBlank() -> "Chapter $number"
                        name.isNotBlank() -> name
                        else -> link.text()
                    }
                    ChapterResult(title = title, url = absoluteUrl(href, baseUrl))
                }

        internal fun parseChapterTitle(doc: Document): String =
            AdaptiveSelectors.text(
                doc,
                "wuxiaworldeu.chapter.title",
                "h1.reader-title",
                ".reader-title",
                "h1"
            ) ?: ""

        internal fun parseChapterText(doc: Document): String =
            AdaptiveSelectors
                .selectFirst(
                    doc,
                    "wuxiaworldeu.chapter.text",
                    "#chapter-content",
                    ".reader-text",
                    "#chapter-content p",
                    ".reader-text p"
                )
                ?.let { TextExtractor.get(it).trim() }
                ?: ""

        internal fun lastChapterPage(doc: Document): Int {
            val regex = Regex("""[?&]page=(\d+)""")
            return doc.select("a[href*=page=]")
                .mapNotNull { regex.find(it.attr("href"))?.groupValues?.get(1)?.toIntOrNull() }
                .maxOrNull()
                ?: 1
        }
    }
}
