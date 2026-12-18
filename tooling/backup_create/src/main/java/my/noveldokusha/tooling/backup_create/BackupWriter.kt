package my.noveldokusha.tooling.backup_create

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldoksuha.data.AppRepository
import my.noveldokusha.core.appPreferences.AppPreferences
import my.noveldokusha.core.backup.BackupArchive
import my.noveldokusha.feature.local_database.AppDatabase
import java.io.OutputStream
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
        val books: Sequence<BackupZipEntry>? = if (backupImages) {
            val booksFolder = appRepository.settings.folderBooks
            if (booksFolder.isDirectory) {
                val basePath = booksFolder.toPath().parent
                booksFolder.walkBottomUp()
                    .filter { it.isFile }
                    .map { file ->
                        BackupZipEntry(basePath.relativize(file.toPath()).toString()) {
                            file.inputStream()
                        }
                    }
            } else {
                emptySequence()
            }
        } else {
            null
        }

        BackupZipWriter.write(
            outputStream = outputStream,
            openDatabase = { context.getDatabasePath(appDatabase.name).inputStream() },
            preferencesJson = if (backupSettings) appPreferences.exportPreferences() else null,
            books = books,
            onStep = onStep,
        )
    }

    companion object {
        const val DATABASE_FILE_NAME = BackupArchive.DATABASE_FILE_NAME
    }
}
