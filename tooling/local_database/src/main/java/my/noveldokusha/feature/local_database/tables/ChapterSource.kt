package my.noveldokusha.feature.local_database.tables

import androidx.room.Entity

/**
 * Maps a canonical chapter (kept with its original URL so read state,
 * position and downloaded bodies survive) to the same chapter on a fallback
 * source approved by the user.
 */
@Entity(primaryKeys = ["chapterUrl", "sourceId"])
data class ChapterSource(
    val chapterUrl: String,
    val sourceId: String,
    val sourceChapterUrl: String,
    val priority: Int = 1,
)
