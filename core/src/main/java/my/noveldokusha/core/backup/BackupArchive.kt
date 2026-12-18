package my.noveldokusha.core.backup

import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Entry names and reading logic shared by backup creation, restore and tests.
 * Backups written before `preferences.json` was introduced are still valid:
 * they simply have no preferences entry.
 */
object BackupArchive {
    const val DATABASE_FILE_NAME = "database.sqlite3"
    const val PREFERENCES_FILE_NAME = "preferences.json"
    const val BOOKS_PREFIX = "books/"

    class Entry(val name: String, val bytes: ByteArray)

    /** Reads a backup zip into memory. The supplied stream is closed. */
    fun read(inputStream: InputStream): List<Entry> =
        ZipInputStream(inputStream).use { zip ->
            buildList {
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory) {
                        add(Entry(entry.name, zip.readBytes()))
                    }
                }
            }
        }

    /** Returns the preferences JSON, or null for legacy backups without it. */
    fun preferenceJson(entries: List<Entry>): String? =
        entries.firstOrNull { it.name == PREFERENCES_FILE_NAME }
            ?.let { String(it.bytes, Charsets.UTF_8) }
}
