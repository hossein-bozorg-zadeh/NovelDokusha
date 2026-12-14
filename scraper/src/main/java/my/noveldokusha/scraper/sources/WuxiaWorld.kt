package my.noveldokusha.scraper.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldokusha.core.LanguageCode
import my.noveldokusha.core.PagedList
import my.noveldokusha.core.Response
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.add
import my.noveldokusha.network.ifCase
import my.noveldokusha.network.toDocument
import my.noveldokusha.network.toUrlBuilderSafe
import my.noveldokusha.network.tryConnect
import my.noveldokusha.scraper.R
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.TextExtractor
import my.noveldokusha.scraper.domain.BookResult
import my.noveldokusha.scraper.domain.ChapterResult
import org.jsoup.nodes.Document

/**
 * wuxiaworld.site was rebuilt as a Next.js site (the old Madara markup is
 * gone), so this is a rewrite against the new DOM:
 *
 * - catalog/search: `/novels-list`, filtered with `?search=`
 * - book page: `/novel/<slug>` (synopsis in `#novel-synopsis-content`)
 * - table of contents: `/novel/<slug>/chapters` (50 chapters per page)
 * - chapter text: `article.chapter-content .content-rendered`
 */
class WuxiaWorld(
    private val networkClient: NetworkClient
) : SourceInterface.Catalog {
    override val id = "wuxia_world"
    override val nameStrId = R.string.source_name_wuxia_world
    override val baseUrl = BASE_URL
    override val catalogUrl = "${BASE_URL}novels-list"
    override val iconUrl = "https://wuxiaworld.site/favicon.ico"
    override val language = LanguageCode.ENGLISH

    override suspend fun getChapterTitle(
        doc: Document
    ): String? = withContext(Dispatchers.Default) {
        doc.selectFirst("article.chapter-content h1, h1")
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    override suspend fun getChapterText(
        doc: Document
    ): String? = withContext(Dispatchers.Default) {
        (doc.selectFirst("article.chapter-content .content-rendered")
            ?: doc.selectFirst("div.content-rendered"))
            ?.let { TextExtractor.get(it) }
            ?.takeIf { it.isNotBlank() }
    }

    override suspend fun getBookCoverImageUrl(
        bookUrl: String
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            networkClient.get(bookUrl).toDocument()
                .selectFirst("meta[property=og:image]")
                ?.attr("content")
                ?.takeIf { it.isNotBlank() }
        }
    }

    override suspend fun getBookDescription(
        bookUrl: String
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            networkClient.get(bookUrl).toDocument()
                .selectFirst("#novel-synopsis-content")
                ?.let { TextExtractor.get(it) }
                ?.takeIf { it.isNotBlank() }
        }
    }

    override suspend fun getChapterList(
        bookUrl: String
    ): Response<List<ChapterResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val base = bookUrl.trimEnd('/') + "/chapters"
            val first = networkClient.get(base).toDocument()
            val chapters = parseChapterList(first).toMutableList()
            val lastPage = lastChapterPage(first)
            for (page in 2..lastPage) {
                chapters += parseChapterList(
                    networkClient.get("$base?page=$page").toDocument()
                )
            }
            chapters.distinctBy { it.url }
        }
    }

    override suspend fun getCatalogList(
        index: Int
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val page = index + 1
            val url = catalogUrl
                .toUrlBuilderSafe()
                .ifCase(page > 1) { add("page", page) }
            val doc = networkClient.get(url).toDocument()
            PagedList(
                list = parseBookCards(doc),
                index = index,
                isLastPage = doc.selectFirst("a[href*=\"page=${page + 1}\"]") == null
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
            val url = catalogUrl
                .toUrlBuilderSafe()
                .add("search", input)
                .ifCase(page > 1) { add("page", page) }
            val doc = networkClient.get(url).toDocument()
            PagedList(
                list = parseBookCards(doc),
                index = index,
                isLastPage = doc.selectFirst("a[href*=\"page=${page + 1}\"]") == null
            )
        }
    }

    companion object {
        const val BASE_URL = "https://wuxiaworld.site/"

        internal fun parseBookCards(
            doc: Document,
            baseUrl: String = BASE_URL
        ): List<BookResult> =
            doc.select("a[aria-label][href^=\"/novel/\"]")
                .mapNotNull { link ->
                    val title = link.attr("aria-label").trim().takeIf { it.isNotBlank() }
                        ?: link.selectFirst("h3")?.text()?.trim()?.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    val href = link.attr("href").takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    BookResult(
                        title = title,
                        url = absoluteUrl(href, baseUrl),
                        coverImageUrl = resolveCoverUrl(
                            link.parent()?.selectFirst("img[src]")?.attr("src"),
                            baseUrl
                        )
                    )
                }
                .distinctBy { it.url }

        internal fun parseChapterList(
            doc: Document,
            baseUrl: String = BASE_URL
        ): List<ChapterResult> =
            doc.select("a[href*=\"/chapter-\"]")
                .mapNotNull { link ->
                    val href = link.attr("href").takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    val title = link.selectFirst("span.font-medium")
                        ?.text()
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: link.clone().also { it.selectFirst("span.font-mono")?.remove() }
                            .text()
                            .trim()
                            .takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    ChapterResult(title = title, url = absoluteUrl(href, baseUrl))
                }
                .distinctBy { it.url }

        /**
         * Next.js serves covers through `/_next/image?url=<percent-encoded>`.
         * Resolve that to the real CDN URL so the image loader gets something usable.
         */
        internal fun resolveCoverUrl(src: String?, baseUrl: String = BASE_URL): String {
            val value = src?.trim().orEmpty()
            if (value.isBlank()) return ""
            if (value.startsWith("http")) return value
            val mark = "/_next/image"
            if (value.contains(mark)) {
                val query = value.substringAfter('?', "")
                val encoded = query.split('&')
                    .firstOrNull { it.startsWith("url=") }
                    ?.removePrefix("url=")
                if (!encoded.isNullOrBlank()) {
                    val decoded = java.net.URLDecoder.decode(encoded, "UTF-8")
                    if (decoded.startsWith("http")) return decoded
                }
            }
            return absoluteUrl(value, baseUrl)
        }

        private fun absoluteUrl(href: String, baseUrl: String): String =
            if (href.startsWith("http")) href else baseUrl + href.removePrefix("/")

        private val pageParam = Regex("""[?&]page=(\d+)""")

        /** The `/chapters` page paginates at 50 chapters; read the highest page link. */
        internal fun lastChapterPage(doc: Document): Int =
            doc.select("a[href*=page=]")
                .mapNotNull { pageParam.find(it.attr("href"))?.groupValues?.get(1)?.toIntOrNull() }
                .maxOrNull()
                ?: 1
    }
}
