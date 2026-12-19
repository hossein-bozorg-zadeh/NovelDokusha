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
 *
 * [onProgress] reports an overall fraction in 0..1. The database accounts for
 * the first 70%, settings for 5% and images for the remaining 25% (or the
 * database/settings take the whole weight when images are not included).
 */
internal object BackupZipWriter {
    private const val DATABASE_WEIGHT = 0.70f
    private const val PREFERENCES_WEIGHT = 0.05f
    private const val IMAGES_WEIGHT = 0.25f

    fun write(
        outputStream: OutputStream,
        openDatabase: () -> InputStream,
        preferencesJson: String?,
        books: Sequence<BackupZipEntry>?,
        databaseBytes: Long? = null,
        booksBytes: Long? = null,
        onStep: (BackupWriter.Step) -> Unit = {},
        onProgress: (Float) -> Unit = {},
    ) {
        onProgress(0f)
        ZipOutputStream(outputStream).use { zip ->
            onStep(BackupWriter.Step.DATABASE)
            zip.putNextEntry(ZipEntry(BackupArchive.DATABASE_FILE_NAME).apply {
                method = ZipOutputStream.DEFLATED
            })
            copyWithProgress(
                input = openDatabase(),
                output = zip,
                totalBytes = databaseBytes,
                onFraction = { fraction ->
                    onProgress(fraction * DATABASE_WEIGHT)
                },
            )
            zip.closeEntry()
            onProgress(DATABASE_WEIGHT)

            if (preferencesJson != null) {
                onStep(BackupWriter.Step.PREFERENCES)
                zip.putNextEntry(ZipEntry(BackupArchive.PREFERENCES_FILE_NAME).apply {
                    method = ZipOutputStream.DEFLATED
                })
                zip.write(preferencesJson.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            val afterPreferences = DATABASE_WEIGHT + PREFERENCES_WEIGHT
            onProgress(afterPreferences)

            if (books != null) {
                onStep(BackupWriter.Step.IMAGES)
                val total = booksBytes ?: 0L
                var copied = 0L
                books.forEach { book ->
                    zip.putNextEntry(ZipEntry(book.name).apply {
                        method = ZipOutputStream.DEFLATED
                    })
                    book.open().use { input ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            zip.write(buffer, 0, read)
                            copied += read
                            if (total > 0) {
                                val fraction = (copied.toFloat() / total.toFloat())
                                    .coerceIn(0f, 1f)
                                onProgress(
                                    afterPreferences + fraction * IMAGES_WEIGHT
                                )
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
        }
        onProgress(1f)
    }

    private fun copyWithProgress(
        input: InputStream,
        output: OutputStream,
        totalBytes: Long?,
        onFraction: (Float) -> Unit,
    ) {
        input.use { stream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var copied = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                copied += read
                if (totalBytes != null && totalBytes > 0) {
                    onFraction((copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                }
            }
        }
    }
}
