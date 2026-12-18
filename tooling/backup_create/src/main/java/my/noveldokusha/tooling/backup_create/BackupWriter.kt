package my.noveldokusha.tooling.backup_create

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldoksuha.data.AppRepository
import my.noveldokusha.core.appPreferences.AppPreferences
import my.noveldokusha.feature.local_database.AppDatabase
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject

/**
 * Writes the backup archive. Shared by the manual backup foreground service
 * and the periodic automatic backup worker.
 *
 * The archive contains:
 * - database.sqlite3: Room database (library, chapters, downloaded text)
 * - preferences.json (optional): app settings, see [AppPreferences.exportPreferences]
 * - books/ (optional): book images / extra per-book files
 */
class BackupWriter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appDatabase: AppDatabase,
    private val appRepository: AppRepository,
    private val appPreferences: AppPreferences,
) {

    enum class Step {
        DATABASE,
        PREFERENCES,
        IMAGES,
    }

    suspend fun writeBackup(
        outputStream: OutputStream,
        backupImages: Boolean,
        backupSettings: Boolean = true,
        onStep: (Step) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        val zip = ZipOutputStream(outputStream)

        onStep(Step.DATABASE)
        zip.putNextEntry(ZipEntry(DATABASE_FILE_NAME).apply {
            method = ZipOutputStream.DEFLATED
        })
        context.getDatabasePath(appDatabase.name).inputStream().use {
            it.copyTo(zip)
        }
        zip.closeEntry()

        if (backupSettings) {
            onStep(Step.PREFERENCES)
            zip.putNextEntry(ZipEntry(AppPreferences.PREFERENCES_BACKUP_FILE_NAME).apply {
                method = ZipOutputStream.DEFLATED
            })
            zip.write(appPreferences.exportPreferences().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        if (backupImages) {
            onStep(Step.IMAGES)
            val booksFolder = appRepository.settings.folderBooks
            if (booksFolder.isDirectory) {
                val basePath = booksFolder.toPath().parent
                booksFolder.walkBottomUp()
                    .filter { it.isFile }
                    .forEach { file ->
                        val name = basePath.relativize(file.toPath()).toString()
                        zip.putNextEntry(ZipEntry(name).apply {
                            method = ZipOutputStream.DEFLATED
                        })
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
        }

        zip.finish()
        zip.flush()
    }

    companion object {
        const val DATABASE_FILE_NAME = "database.sqlite3"
    }
}
