package my.noveldokusha.tooling.backup_create

import my.noveldokusha.core.backup.BackupArchive
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class BackupZipEntry(
    val name: String,
    val open: () -> InputStream,
)

/**
 * Pure zip writing for backup archives, kept free of Android types so it can
 * be exercised by JVM tests. [BackupWriter] supplies the database, settings
 * and book image streams; tests supply in-memory streams.
 */
internal object BackupZipWriter {
    fun write(
        outputStream: OutputStream,
        openDatabase: () -> InputStream,
        preferencesJson: String?,
        books: Sequence<BackupZipEntry>?,
        onStep: (BackupWriter.Step) -> Unit = {},
    ) {
        ZipOutputStream(outputStream).use { zip ->
            onStep(BackupWriter.Step.DATABASE)
            zip.putNextEntry(ZipEntry(BackupArchive.DATABASE_FILE_NAME).apply {
                method = ZipOutputStream.DEFLATED
            })
            openDatabase().use { it.copyTo(zip) }
            zip.closeEntry()

            if (preferencesJson != null) {
                onStep(BackupWriter.Step.PREFERENCES)
                zip.putNextEntry(ZipEntry(BackupArchive.PREFERENCES_FILE_NAME).apply {
                    method = ZipOutputStream.DEFLATED
                })
                zip.write(preferencesJson.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            if (books != null) {
                onStep(BackupWriter.Step.IMAGES)
                books.forEach { book ->
                    zip.putNextEntry(ZipEntry(book.name).apply {
                        method = ZipOutputStream.DEFLATED
                    })
                    book.open().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }
}
