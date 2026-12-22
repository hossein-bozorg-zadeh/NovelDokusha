package my.noveldokusha.scraper.sources

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldokusha.core.LanguageCode
import my.noveldokusha.core.PagedList
import my.noveldokusha.core.Response
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.toDocument
import my.noveldokusha.network.toJson
import my.noveldokusha.network.tryConnect
import my.noveldokusha.scraper.R
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.TextExtractor
import my.noveldokusha.scraper.domain.BookResult
import my.noveldokusha.scraper.domain.ChapterResult
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * dragonholictranslations.com is a WordPress site with JSON endpoints:
 * - catalog: WP REST `/wp-json/wp/v2/series?page=N` (`_embed` for covers)
 * - search: `/api/search?q=`
 * - series metadata: WP REST `/wp-json/wp/v2/series?slug=<slug>`
 * - table of contents: `/api/chapters?series_id=<id>&load_all=1&sort_order=asc`
 * - chapter: `.chapter-content`, title in `main h1`
 */
class Dragonholic(
    private val networkClient: NetworkClient
) : SourceInterface.Catalog {
    override val id = "dragonholic"
    override val nameStrId = R.string.source_name_dragonholic
    override val baseUrl = "https://dragonholictranslations.com/"
    override val catalogUrl = "https://dragonholictranslations.com/wp-json/wp/v2/series"
    override val iconUrl = "https://dragonholictranslations.com/favicon.ico"
    override val language = LanguageCode.ENGLISH

    override suspend fun getChapterTitle(doc: Document): String? =
        withContext(Dispatchers.Default) { parseChapterTitle(doc) }

    override suspend fun getChapterText(doc: Document): String? =
        withContext(Dispatchers.Default) { parseChapterText(doc) }

    override suspend fun getBookCoverImageUrl(
        bookUrl: String
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            val series = fetchSeriesByUrl(bookUrl)
                ?: return@tryConnect null
            embeddedFeaturedImage(series)
        }
    }

    override suspend fun getBookDescription(
        bookUrl: String
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            val series = fetchSeriesByUrl(bookUrl)
                ?: return@tryConnect null
            val html = series.obj("content")?.str("rendered").orEmpty()
            if (html.isBlank()) return@tryConnect null
            val doc = Jsoup.parse(html)
            TextExtractor.get(doc.body()).replace("\u200B", "").trim().takeIf { it.isNotBlank() }
        }
    }

    override suspend fun getChapterList(
        bookUrl: String
    ): Response<List<ChapterResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val slug = bookSlug(bookUrl)
            val series = fetchSeriesBySlug(slug) ?: return@tryConnect emptyList()
            val seriesId = series.long("id") ?: return@tryConnect emptyList()
            val url = "${baseUrl}api/chapters?series_id=$seriesId&load_all=1&sort_order=asc"
            val json = networkClient.get(url).use { it.toJson() }
            parseChapterList(json, bookUrl)
        }
    }

    override suspend fun getCatalogList(
        index: Int
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val page = index + 1
            val url = "$catalogUrl?per_page=$CATALOG_PAGE_SIZE&page=$page&_embed=1" +
                "&_fields=id,slug,link,title,excerpt,featured_media,_links,_embedded"
            val json = networkClient.get(url).use { it.toJson() }
            val list = parseCatalog(json)
            PagedList(
                list = list,
                index = index,
                isLastPage = list.size < CATALOG_PAGE_SIZE,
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

            val encoded = java.net.URLEncoder.encode(input, "UTF-8")
            val url = "${baseUrl}api/search?q=$encoded"
            val json = networkClient.get(url).use { it.toJson() }
            PagedList(list = parseSearchResults(json), index = index, isLastPage = true)
        }
    }

    private suspend fun fetchSeriesBySlug(slug: String): JsonObject? {
        val url = "$catalogUrl?slug=$slug&_embed=1" +
            "&_fields=id,slug,link,title,content,featured_media,_links,_embedded"
        val json = networkClient.get(url).use { it.toJson() }
        return json.takeIf { it.isJsonArray }?.asJsonArray?.firstOrNull()
            ?.takeIf { it.isJsonObject }?.asJsonObject
    }

    private suspend fun fetchSeriesByUrl(bookUrl: String): JsonObject? =
        fetchSeriesBySlug(bookSlug(bookUrl))

    companion object {
        private const val CATALOG_PAGE_SIZE = 20
        private val zeroWidth = Regex("[\u200B\u200C\u200D\uFEFF]")
        private val whitespace = Regex("\\s+")

        internal fun parseChapterTitle(doc: Document): String? {
            val title = doc.selectFirst("main h1")?.text() ?: doc.selectFirst("h1")?.text()
            return title?.let(::cleanText)?.takeIf { it.isNotBlank() }
        }

        internal fun parseChapterText(doc: Document): String? {
            val content = doc.selectFirst(".chapter-content")?.clone() ?: return null
            content.select("script, style, ins, iframe, .adsbygoogle").remove()
            return TextExtractor.get(content).trim().takeIf { it.isNotBlank() }
        }

        internal fun parseSearchResults(json: JsonElement): List<BookResult> =
            buildList {
                json.obj()?.get("results")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { element ->
                    if (!element.isJsonObject) return@forEach
                    val item = element.asJsonObject
                    if (item.str("type") != null && item.str("type") != "series") return@forEach
                    val title = cleanText(item.str("title") ?: return@forEach)
                    val bookUrl = item.str("url") ?: return@forEach
                    if (title.isBlank()) return@forEach
                    add(
                        BookResult(
                            title = title,
                            url = bookUrl,
                            coverImageUrl = item.str("thumbnail").orEmpty(),
                            description = cleanText(item.str("excerpt").orEmpty()),
                        )
                    )
                }
            }.distinctBy { it.url }

        internal fun bookSlug(bookUrl: String): String =
            bookUrl.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/')

        internal fun cleanText(value: String): String =
            Jsoup.parse(value).text().replace(zeroWidth, "").replace(whitespace, " ").trim()

        internal fun parseCatalog(
            json: JsonElement,
        ): List<BookResult> {
            if (!json.isJsonArray) return emptyList()
            return json.asJsonArray.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                val item = element.asJsonObject
                val title = cleanText(item.obj("title")?.str("rendered").orEmpty())
                val url = item.str("link")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (title.isBlank()) return@mapNotNull null
                val excerptHtml = item.obj("excerpt")?.str("rendered").orEmpty()
                BookResult(
                    title = title,
                    url = url,
                    coverImageUrl = embeddedFeaturedImage(item).orEmpty(),
                    description = if (excerptHtml.isBlank()) "" else cleanText(excerptHtml),
                )
            }
        }

        internal fun parseChapterList(
            json: JsonElement,
            bookUrl: String,
        ): List<ChapterResult> {
            val chapters = json.obj()?.get("chapters")?.takeIf { it.isJsonArray }?.asJsonArray
                ?: return emptyList()
            val seriesBase = bookUrl.substringBefore('?').substringBefore('#').trimEnd('/') + "/"
            return chapters.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                val item = element.asJsonObject
                val slug = item.str("slug")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val heading = cleanText(item.str("heading") ?: item.str("name").orEmpty())
                val subtitle = cleanText(item.str("subtitle").orEmpty())
                val title = when {
                    subtitle.isBlank() -> heading
                    heading.isBlank() -> subtitle
                    subtitle.startsWith(heading, ignoreCase = true) -> subtitle
                    else -> "$heading: $subtitle"
                }.ifBlank { cleanText(item.str("name").orEmpty()) }
                if (title.isBlank()) return@mapNotNull null
                val url = if (slug.startsWith("http")) slug else seriesBase + slug.trim('/') + "/"
                ChapterResult(title = title, url = url)
            }.distinctBy { it.url }
        }

        private fun embeddedFeaturedImage(series: JsonObject): String? {
            val embedded = series.obj("_embedded") ?: return null
            val media = embedded.get("wp:featuredmedia")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
                ?: return null
            val source = media.str("source_url")?.takeIf { it.isNotBlank() }
                ?: media.obj("media_details")?.obj("sizes")?.obj("full")?.str("source_url")
                ?: return null
            return source
        }
    }
}

private fun JsonElement.obj(): JsonObject? = takeIf { it.isJsonObject }?.asJsonObject
private fun JsonObject.obj(key: String): JsonObject? = get(key)?.obj()
private fun JsonObject.str(key: String): String? =
    get(key)?.takeIf { it.isJsonPrimitive }?.asString
private fun JsonObject.long(key: String): Long? =
    get(key)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asLong }.getOrNull() }

