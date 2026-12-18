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
import my.noveldoksuha.data.BookChaptersRepository
import my.noveldoksuha.data.ChapterBodyRepository
import my.noveldoksuha.data.DownloaderRepository
import my.noveldoksuha.data.LibraryBooksRepository
import my.noveldokusha.core.AppCoroutineScope
import my.noveldokusha.core.AppFileResolver
import my.noveldokusha.core.Response
import my.noveldokusha.core.appPreferences.AppPreferences
import my.noveldokusha.core.backup.BackupArchive
import my.noveldokusha.core.backup.InvalidBackupArchiveException
import my.noveldokusha.core.backup.RestorePlan
import my.noveldokusha.core.tryAsResponse
import my.noveldokusha.core.utils.Extra_Uri
import my.noveldokusha.core.utils.isServiceRunning
import my.noveldokusha.feature.local_database.AppDatabase
import timber.log.Timber
import java.io.File
import javax.inject.Inject

@AndroidEntryPoint
class RestoreDataService : Service() {
    @Inject
    @ApplicationContext
    lateinit var context: Context

    @Inject
    lateinit var appRepository: AppRepository

    @Inject
    lateinit var appFileResolver: AppFileResolver

    @Inject
    lateinit var appPreferences: AppPreferences

    @Inject
    lateinit var notificationsCenter: NotificationsCenter

    @Inject
    lateinit var appCoroutineScope: AppCoroutineScope

    @Inject
    lateinit var downloaderRepository: DownloaderRepository

    private class IntentData : Intent {
        var uri by Extra_Uri()

        constructor(intent: Intent) : super(intent)
        constructor(ctx: Context, uri: Uri) : super(ctx, RestoreDataService::class.java) {
            this.uri = uri
        }
    }

    companion object {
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
            val result = tryAsResponse {
                restoreData(intentData.uri)
            }
            result.onError {
                Timber.e(it.exception)
            }
            if (result is Response.Success && result.data) {
                appRepository.eventDataRestored.emit(Unit)
            }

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
     * database or file is changed. One combined result notification is shown
     * only after every requested part has finished.
     *
     * This function assumes the READ_EXTERNAL_STORAGE permission is granted.
     * This function will also show a status notificaton of the restoration progress.
     */
    private suspend fun restoreData(uri: Uri): Boolean = withContext(Dispatchers.IO) {

        notificationsCenter.modifyNotification(
            notificationBuilder,
            notificationId = notificationId
        ) {
            title = getString(R.string.restore_data)
            text = getString(R.string.loading_data)
            setProgress(100, 0, true)
        }

        val inputStream = context.contentResolver.openInputStream(uri)
            ?: return@withContext reportFailure(
                null,
                R.string.failed_to_restore_cant_access_file
            )

        val plan = try {
            RestorePlan.from(BackupArchive.read(inputStream))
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

        notificationsCenter.modifyNotification(
            notificationBuilder,
            notificationId = notificationId
        ) {
            text = getString(R.string.loading_database)
        }
        val databaseResult = tryAsResponse { mergeToDatabase(plan.database) }
        if (databaseResult is Response.Error) {
            return@withContext reportFailure(
                databaseResult.exception,
                R.string.failed_to_restore_invalid_backup_database
            )
        }

        val preferencesResult = plan.preferencesJson?.let { json ->
            tryAsResponse { appPreferences.restorePreferences(json) }
        }
        if (preferencesResult is Response.Error) {
            return@withContext reportFailure(
                preferencesResult.exception,
                R.string.failed_to_restore_invalid_backup_preferences
            )
        }

        notificationsCenter.modifyNotification(
            notificationBuilder,
            notificationId = notificationId
        ) {
            text = getString(R.string.adding_images)
        }
        val booksResult = tryAsResponse {
            plan.books.forEach { book -> mergeToBookFolder(book) }
        }
        if (booksResult is Response.Error) {
            return@withContext reportFailure(
                booksResult.exception,
                R.string.failed_to_restore_invalid_backup_files
            )
        }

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
    }

    private suspend fun mergeToDatabase(databaseBytes: ByteArray) {
        val backupDatabase = AppDatabase.createRoomFromStream(
            context,
            "temp_database",
            databaseBytes.inputStream(),
        )
        try {
            val bookChapters = BookChaptersRepository(
                chapterDao = backupDatabase.chapterDao(),
            )
            val chapterBody = ChapterBodyRepository(
                chapterBodyDao = backupDatabase.chapterBodyDao(),
                appDatabase = backupDatabase,
                bookChaptersRepository = bookChapters,
                downloaderRepository = downloaderRepository
            )
            val libraryBooks = LibraryBooksRepository(
                libraryDao = backupDatabase.libraryDao(),
                appDatabase = backupDatabase,
                context = context,
                appFileResolver = appFileResolver,
                appCoroutineScope = appCoroutineScope
            )
            notificationsCenter.modifyNotification(
                notificationBuilder,
                notificationId = notificationId
            ) {
                text = getString(R.string.adding_books)
            }
            appRepository.libraryBooks.insertReplace(libraryBooks.getAll())
            notificationsCenter.modifyNotification(
                notificationBuilder,
                notificationId = notificationId
            ) {
                text = getString(R.string.adding_chapters)
            }
            appRepository.bookChapters.insert(bookChapters.getAll())
            notificationsCenter.modifyNotification(
                notificationBuilder,
                notificationId = notificationId
            ) {
                text = getString(R.string.adding_chapters_text)
            }
            appRepository.chapterBody.insertReplace(chapterBody.getAll())
        } finally {
            backupDatabase.closeDatabase()
            backupDatabase.clearDatabase()
        }
    }

    private fun mergeToBookFolder(book: RestorePlan.BookFile) {
        val file = File(appRepository.settings.folderBooks.parentFile, book.name)
        if (file.isDirectory) return
        file.parentFile?.mkdirs()
        if (file.parentFile?.exists() != true) {
            error("Could not create folder for ${book.name}")
        }
        file.outputStream().use { output ->
            book.bytes.inputStream().use { it.copyTo(output) }
        }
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
