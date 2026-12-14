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
import my.noveldokusha.network.toJson
import my.noveldokusha.network.toUrlBuilderSafe
import my.noveldokusha.network.tryConnect
import my.noveldokusha.scraper.R
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.TextExtractor
import my.noveldokusha.scraper.domain.BookResult
import my.noveldokusha.scraper.domain.ChapterResult
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Novel main page (chapter list) example:
 * https://lightnovelstranslations.com/the-sage-summoned-to-another-world/
 * Chapter url example:
 * https://lightnovelstranslations.com/the-sage-summoned-to-another-world/the-sage-summoned-to-another-world-volume-1-chapter-1/
 */
class LightNovelsTranslations(
    private val networkClient: NetworkClient
) : SourceInterface.Catalog {
    override val id = "light_novel_translations"
    override val nameStrId = R.string.source_name_light_novel_translations
    override val baseUrl = "https://lightnovelstranslations.com/"
    override val catalogUrl = "https://lightnovelstranslations.com/"
    override val iconUrl =
        "https://c10.patreonusercontent.com/4/patreon-media/p/campaign/458169/797a2e9b03094435947635c4da0fc683/eyJ3IjoyMDB9/1.jpeg?token-time=2145916800&token-hash=2gkkI3EgQqRPh5dQe9uxrULjURfQVm60BHKUdh91MtE%3D"
    override val language = LanguageCode.ENGLISH

    override suspend fun getBookCoverImageUrl(
        bookUrl: String
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            networkClient.get(bookUrl)
                .toDocument()
                .selectFirst(".novel-image img[src]")
                ?.attr("src")
                ?.toUrlBuilderSafe()
                ?.clearQuery()
                ?.toString()
        }
    }

    override suspend fun getBookDescription(
        bookUrl: String,
    ): Response<String?> = withContext(Dispatchers.Default) {
        tryConnect {
            networkClient.get(bookUrl).toDocument()
                .selectFirst(".novel_text")
                ?.let {
                    it.select(".alternate_titles").remove()
                    TextExtractor.get(it).trim()
                }
        }
    }

    override suspend fun getChapterTitle(doc: Document): String? =
        withContext(Dispatchers.Default) {
            (doc.selectFirst(".text_story h2")
                ?: doc.selectFirst("h1")
                ?: doc.selectFirst(".title_story"))
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        }

    override suspend fun getChapterText(doc: Document): String? =
        withContext(Dispatchers.Default) {
            val content = doc.selectFirst(".text_story")?.clone() ?: return@withContext null
            content.select("script, style, ins, iframe, .adsbygoogle").remove()
            content.selectFirst("h2")?.remove()
            TextExtractor.get(content).trim().takeIf { it.isNotBlank() }
        }

    override suspend fun getChapterList(
        bookUrl: String
    ): Response<List<ChapterResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val bookDoc = networkClient.get(bookUrl).toDocument()
            val volumes = bookDoc.select("section.lnt-volume[data-volume]")
                .mapNotNull { it.attr("data-volume").trim().toIntOrNull() }
                .distinct()

            val chapters = mutableListOf<ChapterResult>()
            if (volumes.isEmpty()) {
                chapters += parseChapterItems(bookDoc)
            } else {
                for (volume in volumes) {
                    val inline = bookDoc.selectFirst(
                        "section.lnt-volume[data-volume=$volume] .lnt-chapter-page"
                    )
                    val inlinePage = inline?.attr("data-page")?.toIntOrNull()
                    val total: Int
                    if (inline != null && inlinePage == 1) {
                        chapters += parseChapterItems(inline)
                        total = inline.attr("data-total").toIntOrNull() ?: 0
                    } else {
                        val first = networkClient.get(chapterPageUrl(bookUrl, volume, 1))
                            .toDocument()
                        chapters += parseChapterItems(first)
                        total = first.selectFirst(".lnt-chapter-page[data-total]")
                            ?.attr("data-total")
                            ?.toIntOrNull()
                            ?: 0
                    }

                    val pages = if (total > 0) {
                        ((total + CHAPTERS_PER_PAGE - 1) / CHAPTERS_PER_PAGE).coerceAtLeast(1)
                    } else {
                        1
                    }
                    for (page in 2..pages) {
                        chapters += parseChapterItems(
                            networkClient.get(chapterPageUrl(bookUrl, volume, page)).toDocument()
                        )
                    }
                }
            }

            chapters.distinctBy { it.url }
        }
    }

    private fun chapterPageUrl(bookUrl: String, volume: Int, page: Int): String =
        bookUrl.toUrlBuilderSafe()
            .add("tab", "table_contents")
            .add("lnt_volume", volume.toString())
            .ifCase(page > 1) { add("lnt_page", page.toString()) }
            .toString()

    private fun parseChapterItems(doc: Element): List<ChapterResult> =
        doc.select(".chapter-item a[href]")
            .mapNotNull { link ->
                val url = link.attr("href").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val title = link.text().trim().ifBlank { link.attr("title").trim() }
                if (title.isBlank()) return@mapNotNull null
                ChapterResult(title = title, url = url)
            }

    override suspend fun getCatalogList(
        index: Int
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            val page = index + 1

            val url = "https://lightnovelstranslations.com".toUrlBuilderSafe().apply {
                addPath("read")
                if (page > 1) {
                    addPath("page", page.toString())
                }
                add("sortby", "highest-rated")
            }

            networkClient.get(url).toDocument()
                .let { parseCatalog(it) }
                .let {
                    PagedList(
                        list = it,
                        index = index,
                        isLastPage = it.isEmpty()
                    )
                }
        }
    }

    override suspend fun getCatalogSearch(
        index: Int,
        input: String
    ): Response<PagedList<BookResult>> = withContext(Dispatchers.Default) {
        tryConnect {
            if (input.isBlank() || index > 0)
                return@tryConnect PagedList.createEmpty(index = index)

            val url = "https://lightnovelstranslations.com/wp-admin/admin-ajax.php"
                .toUrlBuilderSafe()
                .apply {
                    add("action", "search_novel_header")
                    add("search_key", input)
                }

            networkClient.get(url)
                .toJson()
                .asJsonArray
                .map { it.asJsonArray }
                .map {
                    BookResult(
                        title = it[1].asString,
                        url = it[2].asString,
                        coverImageUrl = it[3].asString
                    )
                }.let {
                    PagedList(
                        list = it,
                        index = index,
                        isLastPage = true
                    )
                }
        }
    }

    companion object {
        /** The table of contents paginates each volume in chunks of 50. */
        private const val CHAPTERS_PER_PAGE = 50

        internal fun parseCatalog(doc: Document): List<BookResult> =
            doc.select(".read_list-story-item")
                .mapNotNull {
                    val titleElement = it.selectFirst(".wrap_item_content h3 a[href]")
                        ?: it.selectFirst("h3 a[href]")
                        ?: it.selectFirst(".read_list-story-item--title a[href]")
                        ?: return@mapNotNull null

                    BookResult(
                        title = titleElement.text(),
                        url = titleElement.attr("href"),
                        coverImageUrl = it.selectFirst(".item_thumb img[src]")
                            ?.attr("src") ?: "",
                        description = it.selectFirst(".read_list-story-item--short_description")
                            ?.text() ?: ""
                    )
                }
    }
}