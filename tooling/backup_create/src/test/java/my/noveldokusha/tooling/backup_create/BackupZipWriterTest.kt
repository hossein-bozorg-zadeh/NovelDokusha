package my.noveldokusha.tooling.backup_create

import my.noveldokusha.core.backup.BackupArchive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.OutputStream
import java.util.zip.ZipFile

class BackupZipWriterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `writes database settings and book files with progress steps`() {
        val preferences = """{"version":1,"values":{}}"""
        val steps = mutableListOf<BackupWriter.Step>()

        writeZip { output ->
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
        }.use { zip ->
            val entries = zip.entries().asSequence().toList()
            assertEquals(
                listOf(
                    BackupArchive.DATABASE_FILE_NAME,
                    BackupArchive.PREFERENCES_FILE_NAME,
                    "books/book-1/cover.jpg",
                    "books/book-1/extra.txt",
                ),
                entries.map { it.name }
            )
            assertArrayEquals(
                "database-bytes".toByteArray(),
                zip.getInputStream(entries[0]).use { it.readBytes() },
            )
            assertEquals(
                preferences,
                zip.getInputStream(entries[1]).use { it.readBytes() }.toString(Charsets.UTF_8),
            )
            assertArrayEquals(
                byteArrayOf(1, 2, 3),
                zip.getInputStream(entries[2]).use { it.readBytes() },
            )
            assertEquals(
                "notes",
                zip.getInputStream(entries[3]).use { it.readBytes() }.toString(Charsets.UTF_8),
            )
        }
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
        val steps = mutableListOf<BackupWriter.Step>()

        writeZip { output ->
            BackupZipWriter.write(
                outputStream = output,
                openDatabase = { ByteArrayInputStream("database-bytes".toByteArray()) },
                preferencesJson = null,
                books = null,
                onStep = { steps += it },
            )
        }.use { zip ->
            assertEquals(
                listOf(BackupArchive.DATABASE_FILE_NAME),
                zip.entries().asSequence().map { it.name }.toList(),
            )
            assertNull(zip.getEntry(BackupArchive.PREFERENCES_FILE_NAME))
        }
        assertEquals(listOf(BackupWriter.Step.DATABASE), steps)
    }

    @Test
    fun `reports images step even when the books list is empty`() {
        val steps = mutableListOf<BackupWriter.Step>()

        writeZip { output ->
            BackupZipWriter.write(
                outputStream = output,
                openDatabase = { ByteArrayInputStream("database-bytes".toByteArray()) },
                preferencesJson = null,
                books = emptySequence(),
                onStep = { steps += it },
            )
        }.use { zip ->
            assertEquals(
                listOf(BackupArchive.DATABASE_FILE_NAME),
                zip.entries().asSequence().map { it.name }.toList(),
            )
        }
        assertEquals(
            listOf(BackupWriter.Step.DATABASE, BackupWriter.Step.IMAGES),
            steps,
        )
    }

    private fun writeZip(write: (OutputStream) -> Unit): ZipFile {
        val file = tempFolder.newFile("backup.zip")
        file.outputStream().use(write)
        return ZipFile(file)
    }
}
