package my.noveldoksuha.data.merge

import my.noveldokusha.feature.local_database.tables.Chapter
import my.noveldokusha.scraper.domain.ChapterResult

/**
 * Matches chapters from another source against the chapters a book already has.
 *
 * Sources disagree on URLs and on how titles are formatted ("Chapter 12" vs
 * "Ch. 12 – The Gate"), so matching is done on the chapter number (optionally
 * scoped by volume), on special chapter names (prologue/epilogue/…) and
 * finally on the normalized title. Existing rows are never modified apart from
 * their position, which preserves read state, scroll positions and downloads.
 */
object ChapterMatcher {

    data class MatchedChapter(
        val existing: Chapter,
        val alternative: ChapterResult,
        val candidateIndex: Int,
    )

    data class NewChapter(
        val result: ChapterResult,
        val candidateIndex: Int,
    )

    data class MatchResult(
        val matched: List<MatchedChapter>,
        val newChapters: List<NewChapter>,
        /** Every chapter of the merged book (existing URL or new URL) mapped to its merged position. */
        val positions: Map<String, Int>,
    )

    private data class CandidateInfo(val index: Int, val chapter: ChapterResult)

    private data class Key(val volume: String?, val number: String)

    fun match(existing: List<Chapter>, candidates: List<ChapterResult>): MatchResult {
        val existingSorted = existing.sortedWith(compareBy<Chapter> { it.position }.thenBy { it.url })
        val candidateInfos = candidates.mapIndexed { index, chapter -> CandidateInfo(index, chapter) }

        val byKey = HashMap<Key, ArrayDeque<CandidateInfo>>()
        val byNumber = HashMap<String, ArrayDeque<CandidateInfo>>()
        val bySpecial = HashMap<String, ArrayDeque<CandidateInfo>>()
        val byTitle = HashMap<String, ArrayDeque<CandidateInfo>>()
        val byTitleCore = HashMap<String, ArrayDeque<CandidateInfo>>()

        fun register(map: HashMap<String, ArrayDeque<CandidateInfo>>, key: String?, info: CandidateInfo) {
            if (key.isNullOrBlank()) return
            map.getOrPut(key) { ArrayDeque() }.addLast(info)
        }

        for (info in candidateInfos) {
            val title = info.chapter.title
            val url = info.chapter.url
            val volume = extractVolume(title) ?: extractVolume(url)
            val number = extractNumber(title) ?: extractNumberFromUrl(url)
            if (number != null) {
                byKey.getOrPut(Key(volume, number)) { ArrayDeque() }.addLast(info)
                register(byNumber, number, info)
            }
            register(bySpecial, specialKey(title), info)
            register(byTitle, normalizeTitle(title), info)
            register(byTitleCore, coreTitle(title), info)
        }

        // Candidates that exist in more than one volume with the same number
        // must only be matched with a matching volume.
        val numberCollisions = byNumber.filterValues { queue -> queue.map { it.index }.distinct().size > 1 }.keys

        val usedCandidates = HashSet<Int>()
        fun take(queue: ArrayDeque<CandidateInfo>?, predicate: (CandidateInfo) -> Boolean = { true }): CandidateInfo? {
            if (queue == null) return null
            val iterator = queue.iterator()
            while (iterator.hasNext()) {
                val info = iterator.next()
                if (info.index in usedCandidates) continue
                if (!predicate(info)) continue
                iterator.remove()
                usedCandidates += info.index
                return info
            }
            return null
        }

        val matched = mutableListOf<MatchedChapter>()
        val existingMatchedCandidate = HashMap<String, Int>()

        for (chapter in existingSorted) {
            val title = chapter.title
            val url = chapter.url
            val volume = extractVolume(title) ?: extractVolume(url)
            val number = extractNumber(title) ?: extractNumberFromUrl(url)
            var candidate: CandidateInfo? = null
            if (number != null) {
                val volumeQueue = byKey[Key(volume, number)]
                if (volumeQueue != null) {
                    candidate = take(volumeQueue)
                } else if (number !in numberCollisions) {
                    // Sources differ on whether they mention the volume; only
                    // use the number-only bucket when it is unambiguous.
                    candidate = take(byNumber[number]) {
                        val candidateVolume = extractVolume(it.chapter.title)
                            ?: extractVolume(it.chapter.url)
                        volume == null || candidateVolume == null
                    }
                }
            }
            if (candidate == null) candidate = take(bySpecial[specialKey(title)])
            if (candidate == null) candidate = take(byTitle[normalizeTitle(title)])
            if (candidate == null) candidate = take(byTitleCore[coreTitle(title)])
            if (candidate != null) {
                matched += MatchedChapter(
                    existing = chapter,
                    alternative = candidate.chapter,
                    candidateIndex = candidate.index,
                )
                existingMatchedCandidate[chapter.url] = candidate.index
            }
        }

        val newChapters = candidateInfos
            .filter { it.index !in usedCandidates }
            .map { NewChapter(result = it.chapter, candidateIndex = it.index) }

        val positions = mergedPositions(
            existing = existingSorted,
            candidateCount = candidates.size,
            matchedCandidateIndex = existingMatchedCandidate,
            newChapters = newChapters,
        )

        return MatchResult(
            matched = matched,
            newChapters = newChapters,
            positions = positions,
        )
    }

    /**
     * Merged ordering: chapters present in the candidate source follow the
     * candidate order; chapters that only exist in the current book are kept
     * between their old neighbours. The result is renumbered from 0.
     */
    private fun mergedPositions(
        existing: List<Chapter>,
        candidateCount: Int,
        matchedCandidateIndex: Map<String, Int>,
        newChapters: List<NewChapter>,
    ): Map<String, Int> {
        data class Entry(val url: String, val key: Double, val tie: Int)

        val entries = mutableListOf<Entry>()
        newChapters.forEach { nc ->
            entries += Entry(nc.result.url, nc.candidateIndex.toDouble(), nc.candidateIndex)
        }

        val mappedFlags = existing.map { matchedCandidateIndex[it.url] }
        existing.forEachIndexed { i, chapter ->
            val matchedIndex = mappedFlags[i]
            if (matchedIndex != null) {
                entries += Entry(chapter.url, matchedIndex.toDouble(), matchedIndex)
                return@forEachIndexed
            }
            val prevMatched = (i - 1 downTo 0).firstNotNullOfOrNull { j ->
                mappedFlags[j]?.let { j to it }
            }
            val nextMatched = (i + 1 until existing.size).firstNotNullOfOrNull { j ->
                mappedFlags[j]?.let { j to it }
            }
            val key = when {
                prevMatched != null && nextMatched != null -> {
                    val (prevPos, prevCand) = prevMatched
                    val (nextPos, nextCand) = nextMatched
                    val fraction = (i - prevPos).toDouble() / (nextPos - prevPos).toDouble()
                    prevCand + (nextCand - prevCand) * fraction
                }
                prevMatched != null -> {
                    val (prevPos, prevCand) = prevMatched
                    prevCand + 0.5 + (i - prevPos) * 0.0001
                }
                nextMatched != null -> {
                    val (nextPos, nextCand) = nextMatched
                    nextCand - 0.5 - (nextPos - i) * 0.0001
                }
                else -> {
                    // No chapter of this book was matched: keep existing order
                    // before the newly imported chapters.
                    i.toDouble() - existing.size - 0.5
                }
            }
            entries += Entry(chapter.url, key, existing.size + candidateCount + i)
        }

        return entries
            .sortedWith(compareBy<Entry> { it.key }.thenBy { it.tie })
            .mapIndexed { position, entry -> entry.url to position }
            .toMap()
    }

    private val chapterWordPattern = Regex(
        """(?i)\b(?:chapter|chapters|chap|ch|episode|ep)\.?\s*#?\s*(\d+(?:\.\d+)?)"""
    )
    private val hashNumberPattern = Regex("""(?:^|\s)#(\d+(?:\.\d+)?)\b""")
    private val leadingNumberPattern = Regex("""^\s*(\d+(?:\.\d+)?)(?:[\s.:\-–—]|$)""")
    private val urlNumberPattern = Regex("""(?i)(?:chapter|chap|ch|episode|ep)[-_/]?(\d+(?:\.\d+)?)(?:\D|$)""")
    private val volumePattern = Regex("""(?i)\b(?:volume|vol)\.?\s*(\d+)""")
    private val urlVolumePattern = Regex("""(?i)/volume[-_/]?(\d+)(?:\D|$)""")
    private val specialPattern = Regex(
        """(?i)^\s*(?:chapter\s*\d+\s*[-:.]?\s*)?(prologue|epilogue|interlude|afterword|extra|side\s*story)(?:\s*[-:.]?\s*(\d+))?"""
    )
    private val leadingChapterPrefix = Regex(
        """(?i)^\s*(?:chapter|chapters|chap|ch|episode|ep)\.?\s*#?\s*\d+(?:\.\d+)?\s*[-:.–—]?\s*"""
    )
    private val stopWords = setOf("the", "a", "an", "of", "and", "to", "in", "on", "at", "for", "part")

    private fun canonicalNumber(raw: String): String =
        runCatching { java.math.BigDecimal(raw).stripTrailingZeros().toPlainString() }.getOrDefault(raw)

    internal fun extractNumber(title: String): String? {
        chapterWordPattern.find(title)?.let { return canonicalNumber(it.groupValues[1]) }
        hashNumberPattern.find(title)?.let { return canonicalNumber(it.groupValues[1]) }
        leadingNumberPattern.find(title)?.let { return canonicalNumber(it.groupValues[1]) }
        return null
    }

    internal fun extractNumberFromUrl(url: String): String? {
        val slug = url.substringBefore('?').substringBefore('#').substringAfterLast('/').ifBlank { url }
        return urlNumberPattern.find(slug)?.let { canonicalNumber(it.groupValues[1]) }
    }

    internal fun extractVolume(text: String): String? =
        volumePattern.find(text)?.groupValues?.get(1)
            ?: urlVolumePattern.find(text)?.groupValues?.get(1)

    internal fun specialKey(title: String): String? =
        specialPattern.find(title)?.let { match ->
            val name = match.groupValues[1].lowercase().replace(Regex("\\s+"), " ")
            val ordinal = match.groupValues[2]
            if (ordinal.isBlank()) "s:$name" else "s:$name:${canonicalNumber(ordinal)}"
        }

    internal fun normalizeTitle(title: String): String =
        java.text.Normalizer.normalize(title, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    internal fun coreTitle(title: String): String? {
        val withoutPrefix = leadingChapterPrefix.replace(title, " ")
        val normalized = normalizeTitle(withoutPrefix)
            .split(' ')
            .filter { it.isNotBlank() && it !in stopWords }
            .joinToString(" ")
        return normalized.takeIf { it.isNotBlank() }
    }
}
