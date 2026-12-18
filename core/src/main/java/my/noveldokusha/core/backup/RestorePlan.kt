package my.noveldokusha.core.backup

import my.noveldokusha.core.appPreferences.PreferencesBackupCodec

/**
 * The contents of a backup archive split into restore targets and validated
 * before any database, preference or file write happens. In particular,
 * invalid settings are rejected before the database is restored so the user
 * never sees a "Backup restored" result for an archive that is going to fail
 * on its preferences.
 */
class RestorePlan private constructor(
    val database: ByteArray,
    val preferencesJson: String?,
    val books: List<BookFile>,
) {
    class BookFile(val name: String, val bytes: ByteArray)

    companion object {
        fun from(entries: List<BackupArchive.Entry>): RestorePlan {
            val database = entries.firstOrNull { it.name == BackupArchive.DATABASE_FILE_NAME }
                ?: throw InvalidBackupArchiveException.MissingDatabase()

            val preferencesJson = BackupArchive.preferenceJson(entries)?.also { json ->
                try {
                    PreferencesBackupCodec.decode(json)
                } catch (e: IllegalArgumentException) {
                    throw InvalidBackupArchiveException.InvalidPreferences(e)
                }
            }

            val books = entries
                .filter { it.name.startsWith(BackupArchive.BOOKS_PREFIX) }
                .map { entry ->
                    if (!isSafeBookEntry(entry.name)) {
                        throw InvalidBackupArchiveException.UnsafeBookEntry(entry.name)
                    }
                    BookFile(entry.name, entry.bytes)
                }

            return RestorePlan(
                database = database.bytes,
                preferencesJson = preferencesJson,
                books = books,
            )
        }

        private fun isSafeBookEntry(name: String): Boolean {
            val relative = name.removePrefix(BackupArchive.BOOKS_PREFIX)
            if (relative.isBlank()) return false
            return relative.split('/').all { it.isNotBlank() && it != "." && it != ".." }
        }
    }
}

sealed class InvalidBackupArchiveException(
    message: String,
    cause: Throwable? = null,
) : IllegalArgumentException(message, cause) {
    class MissingDatabase : InvalidBackupArchiveException(
        "Backup archive does not contain ${BackupArchive.DATABASE_FILE_NAME}"
    )

    class InvalidPreferences(cause: IllegalArgumentException) : InvalidBackupArchiveException(
        "Invalid preferences backup",
        cause,
    )

    class UnsafeBookEntry(val name: String) : InvalidBackupArchiveException(
        "Unsafe book file path: $name"
    )
}
