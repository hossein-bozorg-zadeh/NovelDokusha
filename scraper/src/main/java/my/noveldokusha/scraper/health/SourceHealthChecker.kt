package my.noveldokusha.scraper.health

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import my.noveldokusha.core.Response
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.toDocument
import my.noveldokusha.scraper.SourceInterface

/**
 * Answers "does this source still work?" for the settings screen.
 *
 * Sources rot silently: the app keeps listing them, and the user only finds out
 * that a catalog, TOC or chapter parser broke when they open a book. This runs
 * the same public API the app uses, staged so the failure point is obvious:
 *
 * 1. catalog page  -> is the site reachable and does the selector still match?
 * 2. chapter list  -> did the TOC markup change?
 * 3. chapter text  -> can a chapter still be downloaded and parsed?
 *
 * Every stage has its own timeout, so one hanging source cannot stall the run.
 */
class SourceHealthChecker(
    private val networkClient: NetworkClient,
    private val catalogTimeoutMs: Long = CATALOG_TIMEOUT_MS,
    private val chaptersTimeoutMs: Long = CHAPTERS_TIMEOUT_MS,
    private val chapterTimeoutMs: Long = CHAPTER_TIMEOUT_MS,
) {

    enum class Status {
        /** Source answered and every requested stage returned content. */
        OK,

        /** Source answered, but returned an empty catalog/TOC/text. */
        EMPTY,

        /** Network, HTTP or parsing failure. */
        FAILED,
    }

    data class Result(
        val sourceId: String,
        val nameStrId: Int,
        val status: Status,
        val durationMs: Long,
        val detail: String,
        val error: String? = null,
    )

    suspend fun check(
        source: SourceInterface.Catalog,
        deep: Boolean = false,
    ): Result {
        val startedAt = System.nanoTime()
        fun elapsedMs() = (System.nanoTime() - startedAt) / 1_000_000

        fun result(
            status: Status,
            detail: String,
            error: String? = null,
        ) = Result(
            sourceId = source.id,
            nameStrId = source.nameStrId,
            status = status,
            durationMs = elapsedMs(),
            detail = detail,
            error = error,
        )

        return try {
            val catalog = withTimeout(catalogTimeoutMs) { source.getCatalogList(0) }
            val books = when (catalog) {
                is Response.Error -> return result(
                    Status.FAILED,
                    "Catalog request failed",
                    catalog.message,
                )
                is Response.Success -> catalog.data.list
            }

            if (books.isEmpty()) {
                return result(Status.EMPTY, "Catalog page parsed but contained no books")
            }

            val catalogDetail = "${books.size} books · first: ${books.first().title.take(60)}"
            if (!deep) {
                return result(Status.OK, catalogDetail)
            }

            val chapters = withTimeout(chaptersTimeoutMs) {
                source.getChapterList(books.first().url)
            }
            val chapterList = when (chapters) {
                is Response.Error -> return result(
                    Status.FAILED,
                    catalogDetail,
                    "Chapter list: ${chapters.message}"
                )
                is Response.Success -> chapters.data
            }

            if (chapterList.isEmpty()) {
                return result(Status.EMPTY, "$catalogDetail · no chapters in the TOC")
            }

            val chapter = chapterList.first()
            val doc = withTimeout(chapterTimeoutMs) {
                networkClient.get(chapter.url).toDocument()
            }
            val text = withTimeout(chapterTimeoutMs) {
                source.getChapterText(doc)
            }.orEmpty()

            if (text.isBlank()) {
                return result(
                    Status.FAILED,
                    "$catalogDetail · ${chapterList.size} chapters",
                    "Chapter text came back empty: ${chapter.url}"
                )
            }

            result(
                Status.OK,
                "$catalogDetail · ${chapterList.size} chapters · ${text.length} chars"
            )
        } catch (e: TimeoutCancellationException) {
            result(
                Status.FAILED,
                "Timed out",
                "The source did not answer within the time limit"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            result(
                Status.FAILED,
                "Check threw an exception",
                e.message ?: e::class.java.simpleName
            )
        }
    }

    companion object {
        // Cloudflare challenges can take up to 45 seconds while the user
        // completes verification, so each stage needs headroom above that.
        const val CATALOG_TIMEOUT_MS = 60_000L
        const val CHAPTERS_TIMEOUT_MS = 75_000L
        const val CHAPTER_TIMEOUT_MS = 60_000L
    }
}
