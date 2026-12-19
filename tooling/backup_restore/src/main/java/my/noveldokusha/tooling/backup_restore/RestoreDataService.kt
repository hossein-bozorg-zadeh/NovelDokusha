package my.noveldokusha.tooling.backup_restore

import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.noveldoksuha.coreui.states.NotificationsCenter
import my.noveldoksuha.coreui.states.removeProgressBar
import my.noveldoksuha.coreui.states.text
import my.noveldoksuha.coreui.states.title
import my.noveldoksuha.data.AppRepository
import my.noveldokusha.core.Response
import my.noveldokusha.core.appPreferences.AppPreferences
import my.noveldokusha.core.backup.BackupArchive
import my.noveldokusha.core.backup.InvalidBackupArchiveException
import my.noveldokusha.core.backup.BackupOperation
import my.noveldokusha.core.backup.BackupProgressTracker
import my.noveldokusha.core.backup.BackupStage
import my.noveldokusha.core.backup.RestorePlan
import my.noveldokusha.core.tryAsResponse
import my.noveldokusha.core.utils.Extra_Uri
import my.noveldokusha.core.utils.isServiceRunning
import my.noveldokusha.feature.local_database.AppDatabase
import timber.log.Timber
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile
import javax.inject.Inject

@AndroidEntryPoint
class RestoreDataService : Service() {
    @Inject
    @ApplicationContext
    lateinit var context: Context

    @Inject
    lateinit var appRepository: AppRepository

    @Inject
    lateinit var appPreferences: AppPreferences

    @Inject
    lateinit var notificationsCenter: NotificationsCenter

    @Inject
    lateinit var progressTracker: BackupProgressTracker

    private class IntentData : Intent {
        var uri by Extra_Uri()

        constructor(intent: Intent) : super(intent)
        constructor(ctx: Context, uri: Uri) : super(ctx, RestoreDataService::class.java) {
            this.uri = uri
        }
    }

    companion object {
        private const val ARCHIVE_CACHE_NAME = "restore_archive.zip"
        private const val TEMP_DATABASE_NAME = "temp_database"
        private const val BOOKS_PAGE_SIZE = 100
        private const val CHAPTERS_PAGE_SIZE = 1000
        private const val CHAPTER_BODY_PAGE_SIZE = 50

        fun start(ctx: Context, uri: Uri) {
            if (!isRunning(ctx))
                ContextCompat.startForegroundService(ctx, IntentData(ctx, uri))
        }

        private fun isRunning(context: Context): Boolean =
            context.isServiceRunning(RestoreDataService::class.java)
    }

    private val channelName by lazy { getString(R.string.notification_channel_name_restore_backup) }
    private val channelId = "Restore backup"
    private val notificationId: Int = channelId.hashCode()
    private val resultNotificationId: Int = "Backup restore result".hashCode()


    private lateinit var notificationBuilder: NotificationCompat.Builder
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notificationBuilder = notificationsCenter.showNotification(
            notificationId = notificationId,
            channelId = channelId,
            channelName = channelName
        )
        startForeground(notificationId, notificationBuilder.build())
    }

    override fun onDestroy() {
        job?.cancel()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) return START_NOT_STICKY
        val intentData = IntentData(intent)

        if (job?.isActive == true) return START_NOT_STICKY
        job = CoroutineScope(Dispatchers.IO).launch {
            progressTracker.start(BackupOperation.RESTORE)
            val result = tryAsResponse {
                restoreData(intentData.uri)
            }
            result.onError {
                Timber.e(it.exception)
            }
            val success = result is Response.Success && result.data
            if (success) {
                appRepository.eventDataRestored.emit(Unit)
            }
            progressTracker.finish(
                operation = BackupOperation.RESTORE,
                success = success,
                message = if (success) null else (result as? Response.Error)?.message,
            )

            stopSelf(startId)
        }
        return START_STICKY
    }

    /**
     * Restore data function. Restores the library, settings and images data
     * given an uri. The uri must point to a zip file where there must be a
     * root file "database.sqlite3", an optional "preferences.json" and an
     * optional "books" folder where all the images are stored (each subfolder
     * is a book with its own structure).
     *
     * The archive and its settings are validated up front, before any
     * database or file is changed. The archive is copied to the cache once and
     * read from there so database and image entries can be streamed to disk
     * instead of being loaded into memory. One combined result notification is
     * shown only after every requested part has finished.
     *
     * This function will also show a status notificaton of the restoration progress.
     */
    private suspend fun restoreData(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        progressTracker.stage(BackupStage.PREPARING)
        notificationsCenter.modifyNotification(
            notificationBuilder,
            notificationId = notificationId
        ) {
            title = getString(R.string.restore_data)
            text = getString(R.string.loading_data)
            setProgress(100, 0, true)
        }

        val archiveFile = File(context.cacheDir, ARCHIVE_CACHE_NAME)
        try {
            val copied = try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    archiveFile.outputStream().use { output -> input.copyTo(output) }
                    true
                } ?: false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Could not copy backup archive")
                false
            }
            if (!copied) {
                return@withContext reportFailure(
                    null,
                    R.string.failed_to_restore_cant_access_file
                )
            }

            val plan = try {
                ZipFile(archiveFile).use { zip ->
                    RestorePlan.from(BackupArchive.readMetadata(zip))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidBackupArchiveException.InvalidPreferences) {
                return@withContext reportFailure(
                    e,
                    R.string.failed_to_restore_invalid_backup_preferences
                )
            } catch (e: InvalidBackupArchiveException.UnsafeBookEntry) {
                return@withContext reportFailure(
                    e,
                    R.string.failed_to_restore_invalid_backup_files
                )
            } catch (e: Exception) {
                return@withContext reportFailure(
                    e,
                    R.string.failed_to_restore_invalid_backup_database
                )
            }

            progressTracker.stage(BackupStage.DATABASE)
            notificationsCenter.modifyNotification(
                notificationBuilder,
                notificationId = notificationId
            ) {
                text = getString(R.string.loading_database)
            }
            val databaseResult = tryAsResponse {
                try {
                    val backupDatabase = openRestoredDatabase(archiveFile)
                    try {
                        mergeToDatabase(backupDatabase)
                    } finally {
                        backupDatabase.closeDatabase()
                    }
                } finally {
                    context.deleteDatabase(TEMP_DATABASE_NAME)
                }
            }
            if (databaseResult is Response.Error) {
                return@withContext reportFailure(
                    databaseResult.exception,
                    R.string.failed_to_restore_invalid_backup_database
                )
            }

            progressTracker.stage(BackupStage.PREFERENCES)
            val preferencesResult = plan.preferencesJson?.let { json ->
                tryAsResponse { appPreferences.restorePreferences(json) }
            }
            if (preferencesResult is Response.Error) {
                return@withContext reportFailure(
                    preferencesResult.exception,
                    R.string.failed_to_restore_invalid_backup_preferences
                )
            }

            progressTracker.stage(BackupStage.IMAGES)
            notificationsCenter.modifyNotification(
                notificationBuilder,
                notificationId = notificationId
            ) {
                text = getString(R.string.adding_images)
            }
            val booksResult = tryAsResponse {
                val entries = plan.bookEntries.toSet()
                ZipFile(archiveFile).use { zip ->
                    BackupArchive.readBooks(zip) { name, input ->
                        if (name in entries) mergeToBookFolder(name, input)
                    }
                }
            }
            if (booksResult is Response.Error) {
                return@withContext reportFailure(
                    booksResult.exception,
                    R.string.failed_to_restore_invalid_backup_files
                )
            }

            progressTracker.stage(BackupStage.FINISHED, progress = 1f)
            notificationsCenter.modifyNotification(
                notificationBuilder,
                notificationId = notificationId
            ) {
                removeProgressBar()
            }
            notificationsCenter.showNotification(
                channelId = channelId,
                channelName = channelName,
                notificationId = resultNotificationId,
            ) {
                title = getString(R.string.backup_restored)
                text = getString(R.string.data_restored)
            }
            true
        } finally {
            archiveFile.delete()
        }
    }

    /**
     * Streams the database entry to a temporary database file and opens it as
     * a Room database. The caller deletes the temporary database afterwards.
     */
    private fun openRestoredDatabase(archiveFile: File): AppDatabase {
        context.deleteDatabase(TEMP_DATABASE_NAME)
        val databaseFile = context.getDatabasePath(TEMP_DATABASE_NAME)
        databaseFile.parentFile?.mkdirs()
        val found = ZipFile(archiveFile).use { zip ->
            databaseFile.outputStream().buffered().use { output ->
                BackupArchive.copyDatabase(zip, output)
            }
        }
        if (!found) throw InvalidBackupArchiveException.MissingDatabase()
        return AppDatabase.createRoom(context, TEMP_DATABASE_NAME)
    }

    /**
     * Copies the backup database into the current database in bounded pages so
     * large libraries do not need to fit in memory.
     */
    private suspend fun mergeToDatabase(backupDatabase: AppDatabase) {
        progressTracker.stage(BackupStage.MERGING_BOOKS)
        notificationsCenter.modifyNotification(
            notificationBuilder,
            notificationId = notificationId
        ) {
            text = getString(R.string.adding_books)
        }
        mergeInPages(
            pageSize = BOOKS_PAGE_SIZE,
            loadPage = { afterUrl -> backupDatabase.libraryDao().getPage(afterUrl, BOOKS_PAGE_SIZE) },
            key = { it.url },
            insert = { appRepository.libraryBooks.insertReplace(it) },
        )

        progressTracker.stage(BackupStage.MERGING_CHAPTERS)
        notificationsCenter.modifyNotification(
            notificationBuilder,
            notificationId = notificationId
        ) {
            text = getString(R.string.adding_chapters)
        }
        mergeInPages(
            pageSize = CHAPTERS_PAGE_SIZE,
            loadPage = { afterUrl -> backupDatabase.chapterDao().getPage(afterUrl, CHAPTERS_PAGE_SIZE) },
            key = { it.url },
            insert = { appRepository.bookChapters.insert(it) },
        )

        progressTracker.stage(BackupStage.MERGING_CHAPTER_TEXT)
        notificationsCenter.modifyNotification(
            notificationBuilder,
            notificationId = notificationId
        ) {
            text = getString(R.string.adding_chapters_text)
        }
        mergeInPages(
            pageSize = CHAPTER_BODY_PAGE_SIZE,
            loadPage = { afterUrl -> backupDatabase.chapterBodyDao().getPage(afterUrl, CHAPTER_BODY_PAGE_SIZE) },
            key = { it.url },
            insert = { appRepository.chapterBody.insertReplace(it) },
        )
    }

    private suspend fun <T> mergeInPages(
        pageSize: Int,
        loadPage: suspend (afterUrl: String?) -> List<T>,
        key: (T) -> String,
        insert: suspend (List<T>) -> Unit,
    ) {
        var afterUrl: String? = null
        while (true) {
            val page = loadPage(afterUrl)
            if (page.isEmpty()) return
            insert(page)
            afterUrl = key(page.last())
            if (page.size < pageSize) return
        }
    }

    private fun mergeToBookFolder(name: String, input: InputStream) {
        val file = File(appRepository.settings.folderBooks.parentFile, name)
        if (file.isDirectory) return
        file.parentFile?.mkdirs()
        if (file.parentFile?.exists() != true) {
            error("Could not create folder for $name")
        }
        file.outputStream().use { output -> input.copyTo(output) }
    }

    private fun reportFailure(error: Throwable?, @StringRes messageRes: Int): Boolean {
        if (error != null) Timber.e(error, "Backup restore failed")
        notificationsCenter.modifyNotification(
            notificationBuilder,
            notificationId = notificationId
        ) {
            removeProgressBar()
        }
        notificationsCenter.showNotification(
            channelId = channelId,
            channelName = channelName,
            notificationId = resultNotificationId,
        ) {
            title = getString(R.string.restore_data)
            text = getString(messageRes)
        }
        return false
    }
}
