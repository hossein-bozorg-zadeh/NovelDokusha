package my.noveldoksuha.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldokusha.core.Response
import my.noveldokusha.core.getOrNull
import my.noveldokusha.core.map
import my.noveldokusha.network.AntiBotPage
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.toDocument
import my.noveldokusha.scraper.ChapterDownload
import my.noveldokusha.scraper.Scraper
import my.noveldokusha.scraper.TextExtractor
import my.noveldoksuha.data.merge.ChapterMatcher
import my.noveldokusha.feature.local_database.DAOs.BookSourceDao
import my.noveldokusha.feature.local_database.DAOs.ChapterDao
import my.noveldokusha.feature.local_database.DAOs.ChapterSourceDao
import my.noveldokusha.feature.local_database.tables.Chapter
import net.dankito.readability4j.extended.Readability4JExtended
import org.jsoup.nodes.Document
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloaderRepository @Inject constructor(
    private val scraper: Scraper,
    private val networkClient: NetworkClient,
    private val chapterDao: ChapterDao,
    private val bookSourceDao: BookSourceDao,
    private val chapterSourceDao: ChapterSourceDao,
) {

    suspend fun bookCoverImageUrl(
        bookUrl: String,
    ): Response<String?> = withContext(Dispatchers.Default) {
        val error by lazy {
            """
			Incompatible source.
			
			Can't find compatible source for:
			$bookUrl
		""".trimIndent()
        }

        // Return if can't find compatible source for url
        val scrap = scraper.getCompatibleSourceCatalog(bookUrl)
            ?: return@withContext Response.Error(error, Exception())

        my.noveldokusha.network.tryFlatConnect {
            scrap.getBookCoverImageUrl(bookUrl)
        }
    }

    suspend fun bookDescription(
        bookUrl: String,
    ): Response<String?> = withContext(Dispatchers.Default) {
        val error by lazy {
            """
			Incompatible source.
			
			Can't find compatible source for:
			$bookUrl
		""".trimIndent()
        }

        // Return if can't find compatible source for url
        val scrap = scraper.getCompatibleSourceCatalog(bookUrl)
            ?: return@withContext Response.Error(error, Exception())

        my.noveldokusha.network.tryFlatConnect {
            scrap.getBookDescription(bookUrl)
        }
    }

    suspend fun bookChapter(
        chapterUrl: String,
        onProgress: (Float) -> Unit = {},
    ): Response<ChapterDownload> = withContext(Dispatchers.Default) {
        fetchChapter(chapterUrl, onProgress)?.let { return@withContext Response.Success(it) }

        // The current source failed: try the fallback chapter URLs the user
        // approved when merging this book with another source.
        val alternates = runCatching { chapterSourceDao.getForChapter(chapterUrl) }
            .getOrDefault(emptyList())
            .sortedBy { it.priority }
        for (alternate in alternates) {
            fetchChapter(alternate.sourceChapterUrl, onProgress)?.let { chapter ->
                return@withContext Response.Success(chapter)
            }
        }

        Response.Error(
            """
			Unable to load chapter from url:
			$chapterUrl

			No compatible source returned readable content.
			""".trimIndent(),
            Exception("Unable to load chapter"),
        )
    }

    private suspend fun fetchChapter(
        chapterUrl: String,
        onProgress: (Float) -> Unit,
    ): ChapterDownload? = my.noveldokusha.network.tryFlatConnect {
        val request = my.noveldokusha.network.getRequest(chapterUrl)
        val realUrl = networkClient
            .call(request, followRedirects = true)
            .use { response -> response.request.url.toString() }
        onProgress(0.05f)

        val error by lazy {
            """
				Unable to load chapter from url:
				$chapterUrl
				
				Redirect url:
				$realUrl
				
				Source not supported
			""".trimIndent()
        }

        scraper.getCompatibleSource(realUrl)?.also { source ->
            val doc = networkClient.get(source.transformChapterUrl(realUrl))
                .toDocument { fraction -> onProgress(0.05f + fraction * 0.8f) }
            AntiBotPage.check(realUrl, doc)
            val data = ChapterDownload(
                body = source.getChapterText(doc) ?: return@also,
                title = source.getChapterTitle(doc)
            )
            return@tryFlatConnect Response.Success(data)
        }

        // If no predefined source is found try extracting text with heuristic extraction
        val chapter =
            heuristicChapterExtraction(
                realUrl,
                networkClient.get(realUrl)
                    .toDocument { fraction -> onProgress(0.05f + fraction * 0.8f) }
            )
        when (chapter) {
            null -> Response.Error(
                error,
                Exception("Unable to extract chapter data with heuristics")
            )
            else -> Response.Success(chapter)
        }
    }.getOrNull()

    suspend fun bookChaptersList(
        bookUrl: String,
    ): Response<List<Chapter>> = withContext(Dispatchers.Default) {
        val error by lazy {
            """
			Incompatible source.
			
			Can't find compatible source for:
			$bookUrl
		""".trimIndent()
        }

        val existing = chapterDao.chapters(bookUrl)
        var lastError: Response.Error? = null

        suspend fun trySource(sourceUrl: String): List<Chapter>? {
            val source = scraper.getCompatibleSourceCatalog(sourceUrl) ?: return null
            val response = my.noveldokusha.network.tryFlatConnect {
                source.getChapterList(sourceUrl)
            }
            val candidates = response.getOrNull() ?: run {
                lastError = response as? Response.Error
                return null
            }
            return mergeWithExisting(bookUrl, existing, candidates)
        }

        val primary = trySource(bookUrl)
        if (primary != null) return@withContext Response.Success(primary)

        // Primary source failed: fall back to the approved alternate book
        // bindings. Chapter URLs are canonicalized to the current book rows so
        // read state and downloads are preserved when the list is merged.
        val alternates = runCatching { bookSourceDao.getForBook(bookUrl) }
            .getOrDefault(emptyList())
            .sortedBy { it.priority }
        for (alternate in alternates) {
            trySource(alternate.sourceBookUrl)?.let { return@withContext Response.Success(it) }
        }

        if (scraper.getCompatibleSourceCatalog(bookUrl) == null && alternates.isEmpty())
            Response.Error(error, Exception())
        else
            lastError ?: Response.Error(error, Exception("Unable to load chapters"))
    }

    private fun mergeWithExisting(
        bookUrl: String,
        existing: List<Chapter>,
        candidates: List<my.noveldokusha.scraper.domain.ChapterResult>,
    ): List<Chapter> {
        if (candidates.isEmpty()) return emptyList()
        val match = ChapterMatcher.match(existing, candidates)
        val canonicalByCandidateUrl = match.matched.associate {
            it.alternative.url to it.existing
        }
        val newCandidateUrls = match.newChapters.map { it.result.url }.toSet()
        val existingUrls = existing.map { it.url }.toSet()

        val result = mutableListOf<Chapter>()
        for (candidate in candidates) {
            val canonical = canonicalByCandidateUrl[candidate.url]
            if (canonical != null) {
                result += canonical.copy(
                    position = match.positions[canonical.url] ?: canonical.position
                )
            } else if (candidate.url in newCandidateUrls) {
                result += Chapter(
                    title = candidate.title,
                    url = candidate.url,
                    bookUrl = bookUrl,
                    position = match.positions[candidate.url] ?: 0,
                )
            }
        }
        // Existing chapters not present in this chapter list (for example
        // chapters imported by an earlier merge) keep their place.
        for (chapter in existing) {
            if (chapter.url !in canonicalByCandidateUrl.values.map { it.url }) {
                result += chapter.copy(
                    position = match.positions[chapter.url] ?: chapter.position
                )
            }
        }
        if (existingUrls.isEmpty()) return result.sortedBy { it.position }
        return result.sortedBy { it.position }
    }
}


private fun heuristicChapterExtraction(url: String, document: Document): my.noveldokusha.scraper.ChapterDownload? {
    Readability4JExtended(url, document).parse().also { article ->
        val content = article.articleContent ?: return null
        return my.noveldokusha.scraper.ChapterDownload(
            body = TextExtractor.get(content),
            title = article.title
        )
    }
}
