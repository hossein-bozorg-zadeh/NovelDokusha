package my.noveldokusha.tooling.backup_create

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldoksuha.data.AppRepository
import my.noveldokusha.core.appPreferences.AppPreferences
import my.noveldokusha.core.backup.BackupArchive
import my.noveldokusha.core.backup.BackupProgressTracker
import my.noveldokusha.core.backup.BackupStage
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
 *
 * Before the database is copied its WAL is checkpointed so the single
 * database file is a complete snapshot.
 */
class BackupWriter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appDatabase: AppDatabase,
    private val appRepository: AppRepository,
    private val appPreferences: AppPreferences,
    private val progressTracker: BackupProgressTracker,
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
        onProgress: (Float) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        appDatabase.checkpoint()

        val bookFiles = if (backupImages) {
            val booksFolder = appRepository.settings.folderBooks
            if (booksFolder.isDirectory) {
                booksFolder.walkBottomUp().filter { it.isFile }.toList()
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }
        val booksBytes = bookFiles.sumOf { it.length() }

        val books: Sequence<BackupZipEntry>? = if (backupImages) {
            val booksFolder = appRepository.settings.folderBooks
            val basePath = booksFolder.toPath().parent
            bookFiles.asSequence().map { file ->
                BackupZipEntry(basePath.relativize(file.toPath()).toString()) {
                    file.inputStream()
                }
            }
        } else {
            null
        }

        var lastReported = -1f
        BackupZipWriter.write(
            outputStream = outputStream,
            openDatabase = { context.getDatabasePath(appDatabase.name).inputStream() },
            preferencesJson = if (backupSettings) appPreferences.exportPreferences() else null,
            books = books,
            databaseBytes = context.getDatabasePath(appDatabase.name).length(),
            booksBytes = booksBytes,
            onStep = { step ->
                progressTracker.stage(
                    stage = when (step) {
                        Step.DATABASE -> BackupStage.DATABASE
                        Step.PREFERENCES -> BackupStage.PREFERENCES
                        Step.IMAGES -> BackupStage.IMAGES
                    },
                )
                onStep(step)
            },
            onProgress = { fraction ->
                val clamped = fraction.coerceIn(0f, 1f)
                if (clamped - lastReported >= 0.01f || clamped >= 1f) {
                    lastReported = clamped
                    progressTracker.progress(clamped)
                    onProgress(clamped)
                }
            },
        )
        progressTracker.stage(BackupStage.FINISHED, progress = 1f)
    }

    companion object {
        const val DATABASE_FILE_NAME = BackupArchive.DATABASE_FILE_NAME
    }
}
