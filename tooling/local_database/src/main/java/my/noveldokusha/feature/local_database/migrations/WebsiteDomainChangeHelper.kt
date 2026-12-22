package my.noveldokusha.feature.local_database.migrations

import androidx.sqlite.db.SupportSQLiteDatabase

@Suppress("UnusedReceiverParameter")
internal fun MigrationsList.websiteDomainChangeHelper(
    it: SupportSQLiteDatabase,
    oldDomain: String,
    newDomain: String,
) = rewriteDomain(it, mapOf(oldDomain to newDomain))

/**
 * Rewrites stored URLs/columns that reference old scraper domains. Runs as
 * plain SQL updates so it works on every Room migration that changes a
 * source's domain.
 */
@Suppress("UnusedReceiverParameter")
internal fun MigrationsList.rewriteDomain(
    it: SupportSQLiteDatabase,
    replacements: Map<String, String>,
) {
    fun expression(columnName: String): String =
        replacements.entries.fold(columnName) { acc, (oldDomain, newDomain) ->
            "REPLACE($acc, '$oldDomain', '$newDomain')"
        }

    fun condition(columnName: String): String =
        replacements.keys.joinToString(" OR ") { oldDomain ->
            "$columnName LIKE '%$oldDomain%'"
        }

    fun update(table: String, columns: List<String>) {
        val set = columns.joinToString(", ") { "$it = ${expression(it)}" }
        val where = columns.joinToString(" OR ") { condition(it) }
        it.execSQL("UPDATE $table SET $set WHERE $where")
    }

    update("Book", listOf("url", "coverImageUrl"))
    update("Chapter", listOf("url", "bookUrl"))
    update("ChapterBody", listOf("url"))
}
