package my.noveldokusha.features.chapterslist

import my.noveldokusha.feature.local_database.ChapterWithContext

internal enum class ChapterFilter {
    ALL,
    UNREAD,
    READ,
    DOWNLOADED,
}

internal fun filterChapters(
    chapters: List<ChapterWithContext>,
    query: String,
    filter: ChapterFilter,
): List<ChapterWithContext> {
    val trimmed = query.trim()
    return chapters.filter { item ->
        val matchesQuery = trimmed.isEmpty() ||
            item.chapter.title.contains(trimmed, ignoreCase = true)
        val matchesFilter = when (filter) {
            ChapterFilter.ALL -> true
            ChapterFilter.UNREAD -> !item.chapter.read
            ChapterFilter.READ -> item.chapter.read
            ChapterFilter.DOWNLOADED -> item.downloaded
        }
        matchesQuery && matchesFilter
    }
}
