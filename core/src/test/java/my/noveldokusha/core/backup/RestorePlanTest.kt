package my.noveldokusha.core.backup

import my.noveldokusha.core.appPreferences.PreferencesBackupCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RestorePlanTest {

    @Test
    fun `splits a complete archive into preferences and book files`() {
        val preferences = PreferencesBackupCodec.encode(
            mapOf("THEME_ID" to "Dark", "READER_FONT_SIZE" to 16.5f)
        )
        val plan = RestorePlan.from(
            metadata(
                preferencesBytes = preferences.toByteArray(),
                bookEntries = listOf("${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg"),
            )
        )

        assertEquals(preferences, plan.preferencesJson)
        assertEquals(
            listOf("${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg"),
            plan.bookEntries,
        )
    }

    @Test
    fun `legacy archive without preferences produces a database only plan`() {
        val plan = RestorePlan.from(
            metadata(
                bookEntries = listOf("${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg"),
            )
        )

        assertNull(plan.preferencesJson)
        assertEquals(1, plan.bookEntries.size)
    }

    @Test
    fun `missing database is rejected before anything is restored`() {
        assertThrows(InvalidBackupArchiveException.MissingDatabase::class.java) {
            RestorePlan.from(metadata(hasDatabase = false, preferencesBytes = "{}".toByteArray()))
        }
    }

    @Test
    fun `invalid preferences are rejected before the database is restored`() {
        val invalid = """{"version":1,"values":{"READER_FONT_SIZE":{"type":"float","value":"nope"}}}"""
        assertThrows(InvalidBackupArchiveException.InvalidPreferences::class.java) {
            RestorePlan.from(metadata(preferencesBytes = invalid.toByteArray()))
        }
    }

    @Test
    fun `oversized preferences are rejected`() {
        val oversized = ByteArray(BackupArchive.MAX_PREFERENCES_BYTES + 1) { ' '.code.toByte() }
        assertThrows(InvalidBackupArchiveException.InvalidPreferences::class.java) {
            RestorePlan.from(metadata(preferencesBytes = oversized))
        }
    }

    @Test
    fun `book entries escaping the books folder are rejected`() {
        listOf(
            "books/../escape.txt",
            "books/book/../../escape.txt",
            "books/",
        ).forEach { name ->
            assertThrows(name, InvalidBackupArchiveException.UnsafeBookEntry::class.java) {
                RestorePlan.from(metadata(bookEntries = listOf(name)))
            }
        }
    }

    private fun metadata(
        hasDatabase: Boolean = true,
        preferencesBytes: ByteArray? = null,
        bookEntries: List<String> = emptyList(),
    ) = BackupArchive.Metadata(
        hasDatabase = hasDatabase,
        preferencesBytes = preferencesBytes,
        bookEntries = bookEntries,
    )
}
