package my.noveldokusha.core.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupArchiveTest {

    @Test
    fun `legacy backup without preferences is still readable`() {
        val zip = zipOf(
            mapOf(
                BackupArchive.DATABASE_FILE_NAME to "database".toByteArray(),
                "${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg" to byteArrayOf(1, 2, 3),
            )
        )

        val entries = BackupArchive.read(ByteArrayInputStream(zip))

        assertEquals(
            listOf(BackupArchive.DATABASE_FILE_NAME, "${BackupArchive.BOOKS_PREFIX}book-1/cover.jpg"),
            entries.map { it.name }
        )
        assertArrayEquals("database".toByteArray(), entries.first().bytes)
        assertNull(BackupArchive.preferenceJson(entries))
    }

    @Test
    fun `preferences json is exposed from a backup archive`() {
        val json = """{"version":1,"values":{"THEME_ID":{"type":"string","value":"Dark"}}}"""
        val zip = zipOf(
            mapOf(
                BackupArchive.DATABASE_FILE_NAME to "database".toByteArray(),
                BackupArchive.PREFERENCES_FILE_NAME to json.toByteArray(),
            )
        )

        val entries = BackupArchive.read(ByteArrayInputStream(zip))

        assertEquals(json, BackupArchive.preferenceJson(entries))
    }

    private fun zipOf(entries: Map<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
