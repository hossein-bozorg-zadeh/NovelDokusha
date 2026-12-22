package my.noveldoksuha.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import my.noveldokusha.core.LanguageCode
import my.noveldokusha.core.Response
import my.noveldokusha.core.getOrNull
import my.noveldokusha.feature.local_database.AppDatabase
import my.noveldokusha.feature.local_database.DAOs.BookSourceDao
import my.noveldokusha.feature.local_database.DAOs.ChapterBodyDao
import my.noveldokusha.feature.local_database.DAOs.ChapterDao
import my.noveldokusha.feature.local_database.DAOs.ChapterSourceDao
import my.noveldokusha.feature.local_database.tables.BookSource
import my.noveldokusha.feature.local_database.tables.Chapter
import my.noveldokusha.feature.local_database.tables.ChapterSource
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.tryFlatConnect
import my.noveldokusha.scraper.Scraper
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.domain.BookResult
import my.noveldokusha.scraper.domain.ChapterResult
import my.noveldoksuha.data.merge.ChapterMatcher
import java.text.Normalizer
import javax.inject.Inject
import javax.inject.Singleton

data class SourceSearchHit(
    val sourceId: String,
    val sourceNameStrId: Int,
    val sourceBaseUrl: String,
    val book: BookResult,
)

data class MergePreview(
    val sourceId: String,
    val sourceNameStrId: Int,
    val sourceBaseUrl: String,
    val sourceBookUrl: String,
    val sourceBookTitle: String,
    val sourceCoverUrl: String,
    /** Chapters the alternate source returned, in its own order. */
    val candidates: List<ChapterResult>,
    val match: ChapterMatcher.MatchResult,
    val existingChapters: List<Chapter>,
    val totalExisting: Int,
    val matchedCount: Int,
    val newCount: Int,
    /** Existing chapters stay canonical, so their read state is never touched. */
    val readPreserved: Int,
    /** Existing downloaded chapter bodies stay keyed by the canonical chapter URL. */
    val downloadedPreserved: Int,
    val alreadyBound: Boolean,
    val matchedSamples: List<Pair<String, String>>,
    val newSamples: List<String>,
)

data class MergeApplication(
    val sourceId: String,
    val sourceNameStrId: Int,
    val matchedCount: Int,
    val newCount: Int,
    val addedChapterUrls: List<String>,
)

/**
 * Multi-source finder and merge engine.
 *
 * Search runs over the app's built-in English sources. A merge is always
 * previewed first and only applied after the user approves it. Approved
 * fallbacks are stored as [BookSource] (book level) and [ChapterSource]
 * (chapter level) rows that [DownloaderRepository] uses when the primary
 * source fails. Existing chapters keep their URL, read state, position and
 * downloaded body; only unmatched chapters of the alternate source are added.
 */
@Singleton
class SourceMergeRepository @Inject constructor(
    private val scraper: Scraper,
    private val networkClient: NetworkClient,
    private val appDatabase: AppDatabase,
    private val chapterDao: ChapterDao,
    private val chapterBodyDao: ChapterBodyDao,
    private val bookSourceDao: BookSourceDao,
    private val chapterSourceDao: ChapterSourceDao,
) {
    /** English catalog sources available for finder search. */
    fun searchableSources(): List<SourceInterface.Catalog> =
        scraper.sourcesCatalogsList
            .filter { it.language == LanguageCode.ENGLISH }
            .filter { it.id != "local" && it.baseUrl.startsWith("http") }

    suspend fun search(
        title: String,
        excludeBookUrl: String? = null,
    ): List<SourceSearchHit> = withContext(Dispatchers.Default) {
        val query = title.trim()
        if (query.isBlank()) return@withContext emptyList()
        val excludedHost = excludeBookUrl?.let(::hostOf)

        val results = coroutineScope {
            searchableSources()
                .filter { source -> excludedHost == null || hostOf(source.baseUrl) != excludedHost }
                .map { source ->
                    async {
                        val response = withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                            runCatching { source.getCatalogSearch(index = 0, input = query) }.getOrNull()
                        }
                        val books = response?.getOrNull()?.list.orEmpty()
                            .filter { it.url.isNotBlank() && it.title.isNotBlank() }
                            .filter { it.url != excludeBookUrl }
                        books.map { book ->
                            SourceSearchHit(
                                sourceId = source.id,
                                sourceNameStrId = source.nameStrId,
                                sourceBaseUrl = source.baseUrl,
                                book = book,
                            )
                        }
                    }
                }
                .awaitAll()
                .flatten()
        }

        val normalizedQuery = normalize(title)
        results
            .distinctBy { it.book.url }
            .sortedWith(
                compareByDescending<SourceSearchHit> { normalize(it.book.title) == normalizedQuery }
                    .thenByDescending { normalize(it.book.title).contains(normalizedQuery) || normalizedQuery.contains(normalize(it.book.title)) }
                    .thenBy { it.sourceId }
                    .thenBy { it.book.title }
            )
    }

    suspend fun previewMerge(
        bookUrl: String,
        hit: SourceSearchHit,
    ): Response<MergePreview> = withContext(Dispatchers.Default) {
        val source = scraper.sourcesCatalogsList.find { it.id == hit.sourceId }
            ?: scraper.getCompatibleSourceCatalog(hit.book.url)
            ?: return@withContext Response.Error(
                "Source is no longer available",
                Exception("Source not found"),
            )
        val response = withTimeoutOrNull(PREVIEW_TIMEOUT_MS) {
            tryFlatConnect { source.getChapterList(hit.book.url) }
        } ?: return@withContext Response.Error(
            "Timed out loading chapters from the alternate source",
            Exception("Timeout"),
        )
        val candidates = response.getOrNull()
            ?: return@withContext Response.Error(
                (response as? Response.Error)?.message ?: "Unable to load chapters from the alternate source",
                (response as? Response.Error)?.exception ?: Exception("Unable to load chapters"),
            )

        val existing = chapterDao.chapters(bookUrl).sortedBy { it.position }
        val match = ChapterMatcher.match(existing, candidates)
        val bindings = bookSourceDao.getForBook(bookUrl)
        val downloadedUrls = chapterBodyDao.getExistingUrls(existing.map { it.url }).toSet()
        Response.Success(MergePreview(
            sourceId = source.id,
            sourceNameStrId = source.nameStrId,
            sourceBaseUrl = source.baseUrl,
            sourceBookUrl = hit.book.url,
            sourceBookTitle = hit.book.title,
            sourceCoverUrl = hit.book.coverImageUrl,
            candidates = candidates,
            match = match,
            existingChapters = existing,
            totalExisting = existing.size,
            matchedCount = match.matched.size,
            newCount = match.newChapters.size,
            readPreserved = existing.count { it.read },
            downloadedPreserved = existing.count { it.url in downloadedUrls },
            alreadyBound = bindings.any { it.sourceId == source.id },
            matchedSamples = match.matched.take(5).map { it.existing.title to it.alternative.title },
            newSamples = match.newChapters.take(8).map { it.result.title },
        ))
    }

    /** Applies an approved preview. Idempotent: re-merging the same source replaces its mappings. */
    suspend fun applyMerge(
        bookUrl: String,
        preview: MergePreview,
    ): Response<MergeApplication> = withContext(Dispatchers.Default) {
        runCatching {
            appDatabase.transaction {
                val existingBindings = bookSourceDao.getForBook(bookUrl)
                val bound = existingBindings.firstOrNull { it.sourceId == preview.sourceId }
                val priority = bound?.priority
                    ?: ((existingBindings.maxOfOrNull { it.priority } ?: 0) + 1)
                bookSourceDao.insertReplace(
                    BookSource(
                        bookUrl = bookUrl,
                        sourceId = preview.sourceId,
                        sourceBookUrl = preview.sourceBookUrl,
                        priority = priority,
                        createdAt = bound?.createdAt?.takeIf { it > 0 }
                            ?: System.currentTimeMillis(),
                    )
                )

                // Existing chapters stay canonical; only their position may be
                // adjusted so merged order is consistent.
                val updatedExisting = preview.existingChapters.map { chapter ->
                    chapter.copy(
                        position = preview.match.positions[chapter.url] ?: chapter.position
                    )
                }
                if (updatedExisting.isNotEmpty()) chapterDao.update(updatedExisting)

                val matchedMappings = preview.match.matched.map { matched ->
                    ChapterSource(
                        chapterUrl = matched.existing.url,
                        sourceId = preview.sourceId,
                        sourceChapterUrl = matched.alternative.url,
                        priority = priority,
                    )
                }
                chapterSourceDao.removeForBookAndSource(bookUrl, preview.sourceId)
                if (matchedMappings.isNotEmpty()) chapterSourceDao.insertReplace(matchedMappings)

                val newChapters = preview.match.newChapters.map { newChapter ->
                    Chapter(
                        title = newChapter.result.title,
                        url = newChapter.result.url,
                        bookUrl = bookUrl,
                        position = preview.match.positions[newChapter.result.url] ?: 0,
                    )
                }
                val existingUrls = preview.existingChapters.map { it.url }.toSet()
                val toInsert = newChapters.filter { it.url !in existingUrls }
                if (toInsert.isNotEmpty()) chapterDao.insertReplace(toInsert)

                MergeApplication(
                    sourceId = preview.sourceId,
                    sourceNameStrId = preview.sourceNameStrId,
                    matchedCount = matchedMappings.size,
                    newCount = toInsert.size,
                    addedChapterUrls = toInsert.map { it.url },
                )
            }
        }.fold(
            onSuccess = { Response.Success(it) },
            onFailure = { Response.Error("Unable to apply merge: ${it.message}", it as? Exception ?: Exception(it)) },
        )
    }

    suspend fun sourcesForBook(bookUrl: String): List<BookSource> =
        bookSourceDao.getForBook(bookUrl)

    companion object {
        private const val SEARCH_TIMEOUT_MS = 25_000L
        private const val PREVIEW_TIMEOUT_MS = 45_000L

        private fun hostOf(url: String): String? =
            runCatching { java.net.URI(url).host?.lowercase() }.getOrNull()

        private fun normalize(value: String): String =
            Normalizer.normalize(value, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim()
    }
}
