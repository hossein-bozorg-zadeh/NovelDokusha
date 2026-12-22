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
 * novelphoenix.com uses the NovelFire template:
 * - catalog/search: `/latest-release-novels?page=N`, `/search?keyword=&page=N`
 * - book page: `.novel-title`, `.summary .content`, `meta[property=og:image]`
 * - table of contents: `/novel/<slug>/chapters?page=N` (100 chapters per page,
 *   the page selector lists every page in `<option>` tags)
 * - chapter: `#content`, title in `.chapter-title`
 */
class NovelPhoenix(
    private val networkClient: NetworkClient
) : SourceInterface.Catalog {
    override val id = "novel_phoenix"
    override val nameStrId = R.string.source_name_novel_phoenix
    override val baseUrl = "https://novelphoenix.com/"
    override val catalogUrl = "https://novelphoenix.com/latest-release-novels"
    override val iconUrl = "https://novelphoenix.com/favicon.ico"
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
            networkClient.get(bookUrl).toDocument()
                .selectFirst(".summary .content")
                ?.let { TextExtractor.get(it).trim() }
                ?.takeIf { it.isNotBlank() }
        }
    }

    override suspend fun getChapterList(
        bookUrl: String
    ): Response<List<ChapterResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val base = bookUrl.trimEnd('/') + "/chapters"
            val first = networkClient.get("$base?page=1").toDocument()
            val lastPage = lastChapterPage(first)
            val chapters = parseChapterList(first, baseUrl).toMutableList()
            for (page in 2..lastPage) {
                chapters += parseChapterList(
                    networkClient.get("$base?page=$page").toDocument(),
                    baseUrl,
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
            val url = catalogUrl.toUrlBuilderSafe().apply {
                ifCase(page > 1) { add("page", page) }
            }
            val doc = networkClient.get(url).toDocument()
            PagedList(
                list = parseBookCards(doc, baseUrl),
                index = index,
                isLastPage = doc.selectFirst("a[rel=next]") == null,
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
                isLastPage = doc.selectFirst("a[rel=next]") == null,
            )
        }
    }

    companion object {
        private val pageParam = Regex("""chapters\?page=(\d+)""")

        internal fun parseChapterTitle(doc: Document): String? =
            doc.selectFirst(".chapter-title")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotBlank() }

        internal fun parseChapterText(doc: Document): String? {
            val content = doc.selectFirst("#content")?.clone() ?: return null
            content.select("script, style, ins, iframe, .adsbygoogle, a[href*=report]").remove()
            return TextExtractor.get(content).trim().takeIf { it.isNotBlank() }
        }

        internal fun parseBookCards(
            doc: Document,
            baseUrl: String = "https://novelphoenix.com/",
        ): List<BookResult> =
            doc.select("li.novel-item").mapNotNull { item ->
                val link = item.selectFirst("a[href^=\"/novel/\"]")
                    ?: item.selectFirst("a[href*=\"/novel/\"]")
                    ?: return@mapNotNull null
                val title = item.selectFirst(".novel-title")?.text()?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: link.attr("title").trim().takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val href = link.attr("href").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val cover = item.selectFirst("img[data-src]")?.attr("data-src")
                    ?.takeIf { it.isNotBlank() }
                    ?: item.selectFirst("img[src]")?.attr("src")?.takeIf { it.isNotBlank() }
                BookResult(
                    title = title,
                    url = absoluteUrl(href, baseUrl),
                    coverImageUrl = cover?.let { absoluteUrl(it, baseUrl) }.orEmpty(),
                )
            }.distinctBy { it.url }

        internal fun parseChapterList(
            doc: Document,
            baseUrl: String = "https://novelphoenix.com/",
        ): List<ChapterResult> =
            doc.select("ul.chapter-list li a[href]").mapNotNull { link ->
                val href = link.attr("href").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val number = link.selectFirst(".chapter-no")?.text()?.trim().orEmpty()
                val name = link.selectFirst(".chapter-title")?.text()?.trim().orEmpty()
                val title = listOf(number, name)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                    .ifBlank { link.text().trim() }
                if (title.isBlank()) return@mapNotNull null
                ChapterResult(title = title, url = absoluteUrl(href, baseUrl))
            }.distinctBy { it.url }

        internal fun lastChapterPage(doc: Document): Int =
            doc.select("option[value*=chapters?page=]").mapNotNull { option ->
                pageParam.find(option.attr("value"))?.groupValues?.get(1)?.toIntOrNull()
            }.maxOrNull() ?: 1

        private fun absoluteUrl(href: String, baseUrl: String): String =
            if (href.startsWith("http")) href else baseUrl + href.removePrefix("/")
    }
}
