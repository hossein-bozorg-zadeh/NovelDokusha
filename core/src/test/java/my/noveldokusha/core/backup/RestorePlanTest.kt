package my.noveldokusha.core.backup

import my.noveldokusha.core.appPreferences.PreferencesBackupCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RestorePlanTest {

    @Test
    fun `splits a complete archive into database preferences and book files`() {
        val preferences = PreferencesBackupCodec.encode(
            mapOf("THEME_ID" to "Dark", "READER_FONT_SIZE" to 16.5f)
        )
        val plan = RestorePlan.from(
            listOf(
                BackupArchive.Entry("ignored.txt", "ignored".toByteArray()),
                BackupArchive.Entry(BackupArchive.DATABASE_FILE_NAME, "database".toByteArray()),
                BackupArchive.Entry(BackupArchive.PREFERENCES_FILE_NAME, preferences.toByteArray()),
                BackupArchive.Entry("${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg", byteArrayOf(1, 2, 3)),
            )
        )

        assertArrayEquals("database".toByteArray(), plan.database)
        assertEquals(preferences, plan.preferencesJson)
        assertEquals(
            listOf("${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg"),
            plan.books.map { it.name }
        )
        assertArrayEquals(byteArrayOf(1, 2, 3), plan.books.single().bytes)
    }

    @Test
    fun `legacy archive without preferences produces a database only plan`() {
        val plan = RestorePlan.from(
            listOf(
                BackupArchive.Entry(BackupArchive.DATABASE_FILE_NAME, "database".toByteArray()),
                BackupArchive.Entry("${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg", byteArrayOf(4)),
            )
        )

        assertArrayEquals("database".toByteArray(), plan.database)
        assertNull(plan.preferencesJson)
        assertEquals(1, plan.books.size)
    }

    @Test
    fun `missing database is rejected before anything is restored`() {
        assertThrows(InvalidBackupArchiveException.MissingDatabase::class.java) {
            RestorePlan.from(
                listOf(BackupArchive.Entry(BackupArchive.PREFERENCES_FILE_NAME, "{}".toByteArray()))
            )
        }
    }

    @Test
    fun `invalid preferences are rejected before the database is restored`() {
        val invalid = """{"version":1,"values":{"READER_FONT_SIZE":{"type":"float","value":"nope"}}}"""
        assertThrows(InvalidBackupArchiveException.InvalidPreferences::class.java) {
            RestorePlan.from(
                listOf(
                    BackupArchive.Entry(BackupArchive.DATABASE_FILE_NAME, "database".toByteArray()),
                    BackupArchive.Entry(BackupArchive.PREFERENCES_FILE_NAME, invalid.toByteArray()),
                )
            )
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
                RestorePlan.from(
                    listOf(
                        BackupArchive.Entry(BackupArchive.DATABASE_FILE_NAME, "database".toByteArray()),
                        BackupArchive.Entry(name, byteArrayOf(1)),
                    )
                )
            }
        }
    }
}
