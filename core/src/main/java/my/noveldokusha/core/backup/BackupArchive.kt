package my.noveldokusha.core.backup

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipFile

/**
 * Entry names and streaming access shared by backup creation, restore and
 * tests. Backups written before `preferences.json` was introduced are still
 * valid: they simply have no preferences entry.
 *
 * Restore reads archive metadata first and then streams the database and book
 * images straight from the [ZipFile] to disk, so large backups never have to
 * fit in memory.
 */
object BackupArchive {
    const val DATABASE_FILE_NAME = "database.sqlite3"
    const val PREFERENCES_FILE_NAME = "preferences.json"
    const val BOOKS_PREFIX = "books/"

    /** Settings exports are only a few KB; larger entries are treated as invalid. */
    const val MAX_PREFERENCES_BYTES = 2 * 1024 * 1024

    class Metadata(
        val hasDatabase: Boolean,
        val preferencesBytes: ByteArray?,
        val bookEntries: List<String>,
    )

    /** Reads entry names, settings and book paths without loading bulk contents. */
    fun readMetadata(zip: ZipFile): Metadata {
        var hasDatabase = false
        var preferences: ByteArray? = null
        val books = mutableListOf<String>()
        for (entry in zip.entries()) {
            if (entry.isDirectory) continue
            when {
                entry.name == DATABASE_FILE_NAME -> hasDatabase = true
                entry.name == PREFERENCES_FILE_NAME -> {
                    preferences = zip.getInputStream(entry).use { input ->
                        readAtMost(input, MAX_PREFERENCES_BYTES + 1)
                    }
                }

                entry.name.startsWith(BOOKS_PREFIX) -> books += entry.name
            }
        }
        return Metadata(
            hasDatabase = hasDatabase,
            preferencesBytes = preferences,
            bookEntries = books,
        )
    }

    /**
     * Streams the database entry into [output]. Returns false when the archive
     * has no database entry.
     */
    fun copyDatabase(zip: ZipFile, output: OutputStream): Boolean {
        val entry = zip.entries().asSequence()
            .firstOrNull { !it.isDirectory && it.name == DATABASE_FILE_NAME }
            ?: return false
        zip.getInputStream(entry).use { it.copyTo(output) }
        return true
    }

    /** Streams every book entry, closing its stream after [onBook] returns. */
    fun readBooks(zip: ZipFile, onBook: (name: String, input: InputStream) -> Unit) {
        for (entry in zip.entries()) {
            if (entry.isDirectory || !entry.name.startsWith(BOOKS_PREFIX)) continue
            zip.getInputStream(entry).use { input -> onBook(entry.name, input) }
        }
    }

    private fun readAtMost(input: InputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (output.size() < limit) {
            val read = input.read(buffer, 0, minOf(buffer.size, limit - output.size()))
            if (read < 0) break
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }
}
