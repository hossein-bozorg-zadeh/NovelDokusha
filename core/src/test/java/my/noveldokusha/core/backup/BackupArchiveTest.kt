package my.noveldokusha.core.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class BackupArchiveTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `legacy backup without preferences is still readable`() {
        ZipFile(
            zipOf(
                mapOf(
                    BackupArchive.DATABASE_FILE_NAME to "database".toByteArray(),
                    "${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg" to byteArrayOf(1, 2, 3),
                )
            )
        ).use { zip ->
            val metadata = BackupArchive.readMetadata(zip)

            assertTrue(metadata.hasDatabase)
            assertNull(metadata.preferencesBytes)
            assertEquals(
                listOf("${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg"),
                metadata.bookEntries,
            )
        }
    }

    @Test
    fun `preferences json is exposed from a backup archive`() {
        val json = """{"version":1,"values":{"THEME_ID":{"type":"string","value":"Dark"}}}"""
        ZipFile(
            zipOf(
                mapOf(
                    BackupArchive.DATABASE_FILE_NAME to "database".toByteArray(),
                    BackupArchive.PREFERENCES_FILE_NAME to json.toByteArray(),
                )
            )
        ).use { zip ->
            val metadata = BackupArchive.readMetadata(zip)

            assertEquals(json, String(metadata.preferencesBytes!!, Charsets.UTF_8))
        }
    }

    @Test
    fun `oversized preferences entry is truncated to the size limit`() {
        val oversized = ByteArray(BackupArchive.MAX_PREFERENCES_BYTES + 10) { 'a'.code.toByte() }
        ZipFile(
            zipOf(
                mapOf(
                    BackupArchive.DATABASE_FILE_NAME to "database".toByteArray(),
                    BackupArchive.PREFERENCES_FILE_NAME to oversized,
                )
            )
        ).use { zip ->
            val metadata = BackupArchive.readMetadata(zip)

            assertEquals(
                BackupArchive.MAX_PREFERENCES_BYTES + 1,
                metadata.preferencesBytes!!.size,
            )
        }
    }

    @Test
    fun `database and books are streamed out of the archive`() {
        ZipFile(
            zipOf(
                mapOf(
                    BackupArchive.DATABASE_FILE_NAME to "database".toByteArray(),
                    "${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg" to byteArrayOf(1, 2, 3),
                    "${BackupArchive.BOOKS_PREFIX}book-1/extra.txt" to "notes".toByteArray(),
                )
            )
        ).use { zip ->
            val database = ByteArrayOutputStream()
            assertTrue(BackupArchive.copyDatabase(zip, database))
            assertArrayEquals("database".toByteArray(), database.toByteArray())

            val books = mutableMapOf<String, ByteArray>()
            BackupArchive.readBooks(zip) { name, input ->
                books[name] = input.readBytes()
            }
            assertEquals(
                setOf(
                    "${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg",
                    "${BackupArchive.BOOKS_PREFIX}book-1/extra.txt",
                ),
                books.keys,
            )
            assertArrayEquals(byteArrayOf(1, 2, 3), books["${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg"])
            assertArrayEquals("notes".toByteArray(), books["${BackupArchive.BOOKS_PREFIX}book-1/extra.txt"])
        }
    }

    @Test
    fun `copying a database that is not in the archive reports it missing`() {
        ZipFile(
            zipOf(mapOf(BackupArchive.PREFERENCES_FILE_NAME to "{}".toByteArray()))
        ).use { zip ->
            val database = ByteArrayOutputStream()
            assertFalse(BackupArchive.copyDatabase(zip, database))
            assertEquals(0, database.size())
        }
    }

    private fun zipOf(entries: Map<String, ByteArray>): File {
        val file = tempFolder.newFile("backup.zip")
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }
}
