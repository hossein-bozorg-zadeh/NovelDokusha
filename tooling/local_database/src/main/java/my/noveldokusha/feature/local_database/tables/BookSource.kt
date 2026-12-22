package my.noveldokusha.feature.local_database.tables

import androidx.room.Entity

/**
 * Binds a library book to an approved alternate scraper source. Lower priority
 * values are tried first when the primary source fails to load a chapter list.
 */
@Entity(primaryKeys = ["bookUrl", "sourceId"])
data class BookSource(
    val bookUrl: String,
    val sourceId: String,
    val sourceBookUrl: String,
    val priority: Int = 0,
    val createdAt: Long = 0,
)
