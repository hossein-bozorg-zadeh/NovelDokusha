package my.noveldokusha.scraper.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import my.noveldokusha.core.LanguageCode
import my.noveldokusha.core.PagedList
import my.noveldokusha.core.Response
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.ifCase
import my.noveldokusha.network.postPayload
import my.noveldokusha.network.postRequest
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
import java.io.IOException

/**
 * Source for https://www.scribblehub.com
 *
 * The site is server rendered and paginates with plain query parameters:
 * - catalog: `/series-finder/?sf=1&sh=all&sort=all&order=desc&pg=N`
 * - table of contents: `/series/{id}/{slug}/?toc=N` (15 chapters per page,
 *   total page count published as `items:` in the pagination script)
 *
 * Chapter pages are behind a Cloudflare managed challenge. The app solves it
 * through [my.noveldokusha.network.interceptors.CloudFareVerificationInterceptor],
 * so the first chapter open may take a few extra seconds.
 */
class ScribbleHub(
    private val networkClient: NetworkClient
) : SourceInterface.Catalog {
    override val id = "scribblehub"
    override val nameStrId = R.string.source_name_scribble_hub
    override val baseUrl = BASE_URL
    override val catalogUrl = "${BASE_URL}series-finder/?sf=1&sh=all&sort=all&order=desc"
    override val iconUrl = "${BASE_URL}favicon.ico"
    override val language = LanguageCode.ENGLISH

    override suspend fun getBookCoverImageUrl(bookUrl: String): Response<String?> =
        withContext(Dispatchers.Default) {
            tryConnect {
                AdaptiveSelectors
                    .selectFirst(
                        networkClient.get(bookUrl).toDocument(),
                        "scribblehub.cover",
                        "div.fic_image img[src]",
                        "div.fic_image img[data-src]"
                    )
                    ?.let { it.attr("src").ifBlank { it.attr("data-src") } }
                    ?.takeIf { it.isNotBlank() }
            }
        }

    override suspend fun getBookDescription(bookUrl: String): Response<String?> =
        withContext(Dispatchers.Default) {
            tryConnect {
                AdaptiveSelectors
                    .selectFirst(
                        networkClient.get(bookUrl).toDocument(),
                        "scribblehub.description",
                        "div.wi_fic_desc",
                        "div.fic_desc",
                        "meta[name=description]"
                    )
                    ?.let {
                        if (it.tagName() == "meta") it.attr("content")
                        else TextExtractor.get(it)
                    }
                    ?.trim()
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
                // The site exposes the complete TOC through one admin-ajax call.
                // That replaces one request per 15 chapters: a 400 chapter book
                // used to make 27 round trips before the list appeared.
                val completeList = loadCompleteChapterList(bookUrl)
                if (!completeList.isNullOrEmpty()) {
                    return@tryConnect completeList
                }

                // Fallback for when the endpoint is blocked or changes shape.
                val firstDoc = networkClient.get(bookUrl).toDocument()
                val totalPages = tocPages(firstDoc)
                val chapters = mutableListOf<ChapterResult>()

                // The TOC is rendered newest-first, 15 chapters per page, so the
                // oldest page must be read first to end up with an ascending list.
                // If a page fails (rate limit, challenge), keep the chapters that
                // were already collected instead of losing the whole book.
                for (page in totalPages downTo 2) {
                    val pageUrl = bookUrl.toUrlBuilderSafe()
                        .appendQueryParameter("toc", page.toString())
                        .toString()
                    val pageChapters = try {
                        parseChapterList(networkClient.get(pageUrl).toDocument())
                    } catch (e: IOException) {
                        Timber.w(e, "Could not load TOC page $page of $bookUrl")
                        break
                    }
                    if (pageChapters.isEmpty()) break
                    chapters.addAll(pageChapters)
                }
                chapters.addAll(parseChapterList(firstDoc))

                chapters.distinctBy { it.url }
            }
        }

    override suspend fun getCatalogList(index: Int): Response<PagedList<BookResult>> =
        withContext(Dispatchers.Default) {
            tryConnect {
                val page = index + 1
                val url = catalogUrl.toUrlBuilderSafe()
                    .ifCase(page > 1) { appendQueryParameter("pg", page.toString()) }
                    .toString()
                val books = parseBookCards(networkClient.get(url).toDocument())
                PagedList(
                    list = books,
                    index = index,
                    isLastPage = books.size < ITEMS_PER_CATALOG_PAGE
                )
            }
        }

    override suspend fun getCatalogSearch(
        index: Int,
        input: String
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val query = input.trim()
            // The livesearch endpoint returns a single ranked list, not pages.
            if (query.isBlank() || index > 0) {
                return@tryConnect PagedList(
                    list = emptyList(),
                    index = index,
                    isLastPage = true
                )
            }

            val liveResults = searchLive(query)
            val books = if (!liveResults.isNullOrEmpty()) {
                liveResults
            } else {
                // Fallback: search the browse page and match titles locally.
                val url = catalogUrl.toUrlBuilderSafe().toString()
                val response = networkClient.call(
                    postRequest(url).postPayload {
                        add("seriescontains", query)
                        add("series_text", query)
                    },
                    followRedirects = true
                )
                parseBookCards(response.toDocument())
                    .filter { it.title.contains(query, ignoreCase = true) }
            }

            PagedList(
                list = books,
                index = index,
                isLastPage = true
            )
        }
    }

    /** Search through the site's own livesearch endpoint (the one the header uses). */
    private suspend fun searchLive(query: String): List<BookResult>? = try {
        val response = networkClient.call(
            postRequest(AJAX_URL).postPayload {
                add("action", "wi_ajaxsearchmain")
                add("strOne", query)
                add("strType", "series")
            },
            followRedirects = true
        )
        if (!response.isSuccessful) {
            Timber.w("ScribbleHub search returned HTTP ${response.code} for '$query'")
            response.close()
            null
        } else {
            parseSearchResults(response.toDocument()).takeIf { it.isNotEmpty() }
        }
    } catch (e: IOException) {
        Timber.w(e, "ScribbleHub livesearch failed for '$query'")
        null
    }

    /**
     * Reads the complete chapter list from `wp-admin/admin-ajax.php`.
     *
     * `pagenum = -1` asks the site for all chapters in one HTML fragment. The
     * fragment uses exactly the same `ol.toc_ol li.toc_w` markup as the page,
     * so [parseChapterList] handles both.
     */
    private suspend fun loadCompleteChapterList(bookUrl: String): List<ChapterResult>? {
        val seriesId = seriesId(bookUrl) ?: return null
        return try {
            val response = networkClient.call(
                postRequest(AJAX_URL).postPayload {
                    add("action", "wi_getreleases_pagination")
                    add("pagenum", "-1")
                    add("mypostid", seriesId)
                },
                followRedirects = true
            )
            if (!response.isSuccessful) {
                Timber.w("ScribbleHub complete TOC returned HTTP ${response.code} for $bookUrl")
                response.close()
                return null
            }
            parseChapterList(response.toDocument()).takeIf { it.isNotEmpty() }
        } catch (e: IOException) {
            Timber.w(e, "ScribbleHub complete TOC failed for $bookUrl")
            null
        }
    }

    companion object {
        const val BASE_URL = "https://www.scribblehub.com/"
        private const val AJAX_URL = BASE_URL + "wp-admin/admin-ajax.php"
        private const val CHAPTERS_PER_TOC_PAGE = 15
        private const val ITEMS_PER_CATALOG_PAGE = 25

    /** `/series/{id}/{slug}/` -> `{id}`; used by the all-at-once TOC endpoint. */
    internal fun seriesId(bookUrl: String): String? =
        Regex("""/series/(\d+)""").find(bookUrl)?.groupValues?.get(1)

    internal fun parseBookCards(
        doc: Document,
        baseUrl: String = BASE_URL
    ): List<BookResult> =
        AdaptiveSelectors
            .select(doc, "scribblehub.books", "div.search_main_box", "div.search_main_box.with_img")
            .mapNotNull { box ->
                val link = box.selectFirst("div.search_title a[href]")
                    ?: box.selectFirst("a[href*=\"/series/\"]")
                    ?: return@mapNotNull null
                val title = link.text().trim().takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val cover = box.selectFirst("div.search_img img")
                    ?.let { it.attr("src").ifBlank { it.attr("data-src") } }
                    .orEmpty()
                BookResult(
                    title = title,
                    url = absoluteUrl(link.attr("href"), baseUrl),
                    coverImageUrl = cover
                )
            }
            .distinctBy { it.url }

    /** `li.sh-ri` entries returned by `wi_ajaxsearchmain`. */
    internal fun parseSearchResults(
        doc: Document,
        baseUrl: String = BASE_URL
    ): List<BookResult> =
        AdaptiveSelectors
            .select(doc, "scribblehub.search", "li.sh-ri", "div.sh-ri")
            .mapNotNull { item ->
                val link = item.selectFirst("a[href*=\"/series/\"]")
                    ?: return@mapNotNull null
                // `.sh-t` holds just the title; the anchor text also contains
                // author and chapter count, so prefer the dedicated element.
                val title = item.selectFirst(".sh-t")
                    ?.text()
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: link.text().trim().takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val cover = item.selectFirst("img.sh-cov")
                    ?.let { it.attr("src").ifBlank { it.attr("data-src") } }
                    .orEmpty()
                BookResult(
                    title = title,
                    url = absoluteUrl(link.attr("href"), baseUrl),
                    coverImageUrl = cover
                )
            }
            .distinctBy { it.url }

    internal fun parseChapterList(
        doc: Document,
        baseUrl: String = BASE_URL
    ): List<ChapterResult> {
        val entries = AdaptiveSelectors
            .select(doc, "scribblehub.chapters", "ol.toc_ol li.toc_w", "ol.toc_ol li")
            .mapNotNull { item ->
                val link = item.selectFirst("a.toc_a[href]")
                    ?: item.selectFirst("a[href]")
                    ?: return@mapNotNull null
                val title = link.text().trim().takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val order = item.attr("order").toIntOrNull()
                ChapterResult(
                    title = title,
                    url = absoluteUrl(link.attr("href"), baseUrl)
                ) to order
            }

        // The list is rendered newest-first. Sort by the explicit `order`
        // attribute when the site provides it, otherwise just reverse.
        val ordered = if (entries.all { it.second != null }) {
            entries.sortedBy { it.second ?: Int.MAX_VALUE }
        } else {
            entries.reversed()
        }
        return ordered.map { it.first }
    }

    internal fun parseChapterTitle(doc: Document): String =
        AdaptiveSelectors.text(
            doc,
            "scribblehub.chapter.title",
            "div.chapter-title",
            "div#chapter-title",
            "h1.chapter-title",
            "h1"
        ).orEmpty()

    internal fun parseChapterText(doc: Document): String =
        AdaptiveSelectors
            .selectFirst(
                doc,
                "scribblehub.chapter.text",
                "div#chp_raw",
                "div.chp_raw",
                "#chp_raw"
            )
            ?.apply {
                select(
                    "script, style, ins, iframe, " +
                            "div[class*=ads], div[class*=wi_ads], .wi_ads"
                ).remove()
            }
            ?.let { TextExtractor.get(it).trim() }
            .orEmpty()

    /** Total number of TOC pages, read from the inline pagination setup. */
    internal fun tocPages(doc: Document): Int {
        Regex("""items:\s*(\d+)""").find(doc.outerHtml())
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()
            ?.let { return it }

        val totalChapters = AdaptiveSelectors.text(doc, "scribblehub.chapter.count", "span.cnt_toc")
            ?.toIntOrNull()
            ?: return 1
        return ((totalChapters - 1) / CHAPTERS_PER_TOC_PAGE) + 1
    }

    private fun absoluteUrl(href: String, baseUrl: String): String =
        if (href.startsWith("http")) href else baseUrl + href.removePrefix("/")
    }
}
