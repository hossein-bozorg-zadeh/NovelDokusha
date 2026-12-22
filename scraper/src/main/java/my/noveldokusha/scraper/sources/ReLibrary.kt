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
import my.noveldokusha.network.toJson
import my.noveldokusha.network.toUrlBuilderSafe
import my.noveldokusha.network.tryConnect
import my.noveldokusha.scraper.R
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.TextExtractor
import my.noveldokusha.scraper.domain.BookResult
import my.noveldokusha.scraper.domain.ChapterResult
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * re-library.com is a WordPress site:
 * - catalog: `/translations/` (single page listing with `.repi-item` cards)
 * - search: WP REST `/wp-json/wp/v2/search?subtype=page`, keeping the two
 *   segment novel hub URLs (`/translations/<slug>/`, `/originals/<slug>/`)
 * - book page: `h1.entry-title`, meta description/og:image, chapter links in
 *   `.entry-content` below the novel path
 * - chapter: `.entry-content` after removing navigation/ads/sharing blocks
 */
class ReLibrary(
    private val networkClient: NetworkClient
) : SourceInterface.Catalog {
    override val id = "re_library"
    override val nameStrId = R.string.source_name_re_library
    override val baseUrl = "https://re-library.com/"
    override val catalogUrl = "https://re-library.com/translations/"
    override val iconUrl = "https://re-library.com/favicon.ico"
    override val language = LanguageCode.ENGLISH

    override suspend fun getChapterTitle(doc: Document): String? =
        withContext(Dispatchers.Default) { parseChapterTitle(doc) }

    override suspend fun getChapterText(doc: Document): String? =
        withContext(Dispatchers.Default) { parseChapterText(doc) }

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
            val doc = networkClient.get(bookUrl).toDocument()
            (doc.selectFirst("meta[property=og:description]")
                ?: doc.selectFirst("meta[name=description]"))
                ?.attr("content")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        }
    }

    override suspend fun getChapterList(
        bookUrl: String
    ): Response<List<ChapterResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val doc = networkClient.get(bookUrl).toDocument()
            parseChapterList(doc, bookUrl)
        }
    }

    override suspend fun getCatalogList(
        index: Int
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            if (index > 0) return@tryConnect PagedList.createEmpty(index = index)
            val doc = networkClient.get(catalogUrl).toDocument()
            PagedList(
                list = parseBookCards(doc, baseUrl),
                index = index,
                isLastPage = true,
            )
        }
    }

    override suspend fun getCatalogSearch(
        index: Int,
        input: String
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            if (input.isBlank() || index > 0)
                return@tryConnect PagedList.createEmpty(index = index)

            val url = baseUrl.toUrlBuilderSafe().apply {
                addPath("wp-json", "wp", "v2", "search")
                add("search", input)
                add("per_page", "50")
                add("subtype", "page")
                add("_fields", "title,url")
            }
            val body = networkClient.get(url).use { it.toJson() }
            PagedList(list = parseSearchResults(body), index = index, isLastPage = true)
        }
    }

    companion object {
        private val unlockSuffix = Regex("""\s*\(Unlocks on [^)]*\)\s*$""", RegexOption.IGNORE_CASE)

        internal fun parseChapterTitle(doc: Document): String? =
            doc.selectFirst("h1.entry-title")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotBlank() }

        internal fun parseChapterText(doc: Document): String? {
            val content = doc.selectFirst(".entry-content")?.clone() ?: return null
            content.select(
                "script, style, ins, iframe, .adsbygoogle, .sharedaddy, .code-block, " +
                    ".PageLink, #fixed, .wpulike, .pvc-container, .su-button, " +
                    ".jp-relatedposts, .wpcnt, .relibrary-content-footer, .rl-subpages"
            ).remove()
            return TextExtractor.get(content).trim().takeIf { it.isNotBlank() }
        }

        internal fun parseChapterList(doc: Document, bookUrl: String): List<ChapterResult> {
            val prefix = if (bookUrl.endsWith("/")) bookUrl else "$bookUrl/"
            return doc.select(".entry-content a[href]")
                .mapNotNull { link ->
                    val href = link.attr("href").substringBefore('#').substringBefore('?')
                    if (!href.startsWith(prefix)) return@mapNotNull null
                    val rest = href.removePrefix(prefix).trim('/')
                    if (rest.isBlank()) return@mapNotNull null
                    val title = link.text().replace(unlockSuffix, "").trim()
                    if (title.isBlank()) return@mapNotNull null
                    ChapterResult(title = title, url = href)
                }
                .distinctBy { it.url }
        }

        internal fun parseSearchResults(json: com.google.gson.JsonElement): List<BookResult> =
            buildList {
                json.takeIf { it.isJsonArray }?.asJsonArray?.forEach { element ->
                    if (!element.isJsonObject) return@forEach
                    val obj = element.asJsonObject
                    val rawUrl = obj.get("url")?.takeIf { it.isJsonPrimitive }?.asString ?: return@forEach
                    val path = rawUrl.substringAfter("re-library.com/", "").trim('/').split('/')
                    if (path.size != 2) return@forEach
                    if (path[0] != "translations" && path[0] != "originals") return@forEach
                    val rawTitle = obj.get("title")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                    val title = Jsoup.parse(rawTitle).text().trim()
                    if (title.isBlank()) return@forEach
                    add(BookResult(title = title, url = rawUrl))
                }
            }.distinctBy { it.url }

        internal fun parseBookCards(
            doc: Document,
            baseUrl: String = "https://re-library.com/",
        ): List<BookResult> =
            doc.select("article.repi-item, .repi-item").mapNotNull { item ->
                val link = item.selectFirst(".repi-title a[href]") ?: return@mapNotNull null
                val href = link.attr("href").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val cover = item.selectFirst("img.repi-thumb[src]")?.attr("src")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { if (it.startsWith("http")) it else baseUrl + it.removePrefix("/") }
                    .orEmpty()
                BookResult(
                    title = link.text().trim(),
                    url = if (href.startsWith("http")) href else baseUrl + href.removePrefix("/"),
                    coverImageUrl = cover,
                    description = item.selectFirst(".repi-excerpt")?.text()?.trim().orEmpty(),
                )
            }.distinctBy { it.url }
    }
}
