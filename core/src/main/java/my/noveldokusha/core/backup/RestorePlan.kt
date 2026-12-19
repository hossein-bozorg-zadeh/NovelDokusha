package my.noveldokusha.core.backup

import my.noveldokusha.core.appPreferences.PreferencesBackupCodec

/**
 * What a validated backup archive will restore: settings and the book entries
 * to copy. The database and book image bytes are streamed from the archive
 * during restore instead of being held in memory.
 */
class RestorePlan private constructor(
    val preferencesJson: String?,
    val bookEntries: List<String>,
) {
    companion object {
        fun from(metadata: BackupArchive.Metadata): RestorePlan {
            if (!metadata.hasDatabase) {
                throw InvalidBackupArchiveException.MissingDatabase()
            }

            val preferencesJson = metadata.preferencesBytes?.let { bytes ->
                if (bytes.size > BackupArchive.MAX_PREFERENCES_BYTES) {
                    throw InvalidBackupArchiveException.InvalidPreferences(
                        IllegalArgumentException("Preferences backup is too large")
                    )
                }
                val json = String(bytes, Charsets.UTF_8)
                try {
                    PreferencesBackupCodec.decode(json)
                } catch (e: IllegalArgumentException) {
                    throw InvalidBackupArchiveException.InvalidPreferences(e)
                }
                json
            }

            metadata.bookEntries.forEach { name ->
                if (!isSafeBookEntry(name)) {
                    throw InvalidBackupArchiveException.UnsafeBookEntry(name)
                }
            }

            return RestorePlan(
                preferencesJson = preferencesJson,
                bookEntries = metadata.bookEntries,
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

    class InvalidPreferences(cause: Throwable) : InvalidBackupArchiveException(
        "Invalid preferences backup",
        cause,
    )

    class UnsafeBookEntry(val name: String) : InvalidBackupArchiveException(
        "Unsafe book file path: $name"
    )
}
