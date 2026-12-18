package my.noveldokusha.tooling.backup_create

import my.noveldokusha.core.backup.BackupArchive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class BackupZipWriterTest {

    @Test
    fun `writes database settings and book files with progress steps`() {
        val preferences = """{"version":1,"values":{}}"""
        val output = ByteArrayOutputStream()
        val steps = mutableListOf<BackupWriter.Step>()

        BackupZipWriter.write(
            outputStream = output,
            openDatabase = { ByteArrayInputStream("database-bytes".toByteArray()) },
            preferencesJson = preferences,
            books = sequenceOf(
                BackupZipEntry("books/book-1/cover.jpg") {
                    ByteArrayInputStream(byteArrayOf(1, 2, 3))
                },
                BackupZipEntry("books/book-1/extra.txt") {
                    ByteArrayInputStream("notes".toByteArray())
                },
            ),
            onStep = { steps += it },
        )

        val entries = BackupArchive.read(ByteArrayInputStream(output.toByteArray()))
        assertEquals(
            listOf(
                BackupArchive.DATABASE_FILE_NAME,
                BackupArchive.PREFERENCES_FILE_NAME,
                "books/book-1/cover.jpg",
                "books/book-1/extra.txt",
            ),
            entries.map { it.name }
        )
        assertArrayEquals("database-bytes".toByteArray(), entries[0].bytes)
        assertEquals(preferences, String(entries[1].bytes, Charsets.UTF_8))
        assertArrayEquals(byteArrayOf(1, 2, 3), entries[2].bytes)
        assertEquals("notes", String(entries[3].bytes, Charsets.UTF_8))
        assertEquals(
            listOf(
                BackupWriter.Step.DATABASE,
                BackupWriter.Step.PREFERENCES,
                BackupWriter.Step.IMAGES,
            ),
            steps,
        )
    }

    @Test
    fun `omits preferences for a legacy style archive without settings`() {
        val output = ByteArrayOutputStream()
        val steps = mutableListOf<BackupWriter.Step>()

        BackupZipWriter.write(
            outputStream = output,
            openDatabase = { ByteArrayInputStream("database-bytes".toByteArray()) },
            preferencesJson = null,
            books = null,
            onStep = { steps += it },
        )

        val entries = BackupArchive.read(ByteArrayInputStream(output.toByteArray()))
        assertEquals(listOf(BackupArchive.DATABASE_FILE_NAME), entries.map { it.name })
        assertNull(BackupArchive.preferenceJson(entries))
        assertEquals(listOf(BackupWriter.Step.DATABASE), steps)
    }

    @Test
    fun `reports images step even when the books list is empty`() {
        val output = ByteArrayOutputStream()
        val steps = mutableListOf<BackupWriter.Step>()

        BackupZipWriter.write(
            outputStream = output,
            openDatabase = { ByteArrayInputStream("database-bytes".toByteArray()) },
            preferencesJson = null,
            books = emptySequence(),
            onStep = { steps += it },
        )

        val entries = BackupArchive.read(ByteArrayInputStream(output.toByteArray()))
        assertEquals(listOf(BackupArchive.DATABASE_FILE_NAME), entries.map { it.name })
        assertEquals(
            listOf(BackupWriter.Step.DATABASE, BackupWriter.Step.IMAGES),
            steps,
        )
    }
}
