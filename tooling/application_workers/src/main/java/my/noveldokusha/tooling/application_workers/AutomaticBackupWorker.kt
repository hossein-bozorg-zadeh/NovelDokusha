package my.noveldokusha.tooling.application_workers

import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import my.noveldoksuha.coreui.states.NotificationsCenter
import my.noveldoksuha.coreui.states.title
import my.noveldokusha.core.Response
import my.noveldokusha.core.appPreferences.AppPreferences
import my.noveldokusha.core.backup.AutomaticBackupPolicy
import my.noveldokusha.core.backup.BackupOperation
import my.noveldokusha.core.backup.BackupProgressTracker
import my.noveldokusha.core.tryAsResponse
import my.noveldokusha.tooling.backup_create.BackupWriter
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Local backup into a user-picked folder (SAF tree). Runs periodically or
 * immediately from "Back up now". The folder permission is persisted by the
 * settings picker, so this worker can write without any UI. Keeps the newest
 * configured [AppPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_RETENTION] automatic
 * backups and never touches manual backups.
 */
@HiltWorker
internal class AutomaticBackupWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParameters: WorkerParameters,
    private val appPreferences: AppPreferences,
    private val backupWriter: BackupWriter,
    private val notificationsCenter: NotificationsCenter,
    private val progressTracker: BackupProgressTracker,
) : CoroutineWorker(context, workerParameters) {

    companion object {
        const val TAG = "AutomaticBackup"
        const val TAG_NOW = "AutomaticBackupNow"
        const val AUTO_BACKUP_PREFIX = AutomaticBackupPolicy.PREFIX
        private const val DATA_MANUAL = "manual"
        private const val CHANNEL_ID = "Automatic backup"

        // Serialize periodic and "Back up now" runs inside the app process so
        // they do not race on the same archive name or retention prune.
        private val backupMutex = Mutex()

        fun createPeriodicRequest(intervalDays: Int): PeriodicWorkRequest {
            val interval = intervalDays.coerceAtLeast(1).toLong()
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            return PeriodicWorkRequestBuilder<AutomaticBackupWorker>(
                repeatInterval = interval,
                repeatIntervalTimeUnit = TimeUnit.DAYS,
            )
                .addTag(TAG)
                .setConstraints(constraints)
                .setInitialDelay(15, TimeUnit.MINUTES)
                .build()
        }

        fun createImmediateRequest(): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<AutomaticBackupWorker>()
                .addTag(TAG_NOW)
                .setInputData(Data.Builder().putBoolean(DATA_MANUAL, true).build())
                .build()
    }

    override suspend fun doWork(): Result {
        val manual = inputData.getBoolean(DATA_MANUAL, false)
        if (!manual && !appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_ENABLED.value) {
            return Result.success()
        }
        progressTracker.start(BackupOperation.BACKUP)
        val folderUri = appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI.value
        if (folderUri.isBlank()) {
            progressTracker.finish(BackupOperation.BACKUP, success = false)
            return if (manual) Result.failure() else Result.success()
        }

        val backupImages = appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_INCLUDE_IMAGES.value
        val retention = appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_RETENTION.value
        val result = tryAsResponse {
            withContext(Dispatchers.IO) {
                backupMutex.withLock {
                    val folder = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                        ?: error("Backup folder unavailable")
                    if (!folder.exists() || !folder.canWrite()) {
                        error("Backup folder is not writable")
                    }

                    val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
                    val fileName = if (manual) {
                        AutomaticBackupPolicy.manualFileName(timestamp)
                    } else {
                        AutomaticBackupPolicy.fileName(timestamp)
                    }
                    val document = folder.createFile("application/zip", fileName)
                        ?: error("Could not create backup file")

                    try {
                        context.contentResolver.openOutputStream(document.uri)?.use { output ->
                            backupWriter.writeBackup(
                                outputStream = output,
                                backupImages = backupImages,
                                backupSettings = true,
                            )
                        } ?: error("Could not open backup file")
                    } catch (e: Exception) {
                        document.delete()
                        throw e
                    }

                    pruneOldBackups(folder, retention)
                }
            }
        }

        val channelName = context.getString(R.string.notification_channel_name_automatic_backup)
        val savedTitle = if (manual) R.string.backup_saved else R.string.automatic_backup_saved
        val failedTitle = if (manual) R.string.failed_to_make_backup else R.string.automatic_backup_failed
        return when (result) {
            is Response.Success -> {
                progressTracker.finish(BackupOperation.BACKUP, success = true)
                notificationsCenter.showNotification(
                    channelId = CHANNEL_ID,
                    channelName = channelName,
                    notificationId = "Backup saved".hashCode(),
                    importance = NotificationManager.IMPORTANCE_LOW,
                ) {
                    title = context.getString(savedTitle)
                }
                Result.success()
            }

            is Response.Error -> {
                progressTracker.finish(
                    operation = BackupOperation.BACKUP,
                    success = false,
                    message = result.message,
                )
                Timber.e(result.exception, "Backup failed")
                notificationsCenter.showNotification(
                    channelId = CHANNEL_ID,
                    channelName = channelName,
                    notificationId = "Backup failed".hashCode(),
                    importance = NotificationManager.IMPORTANCE_LOW,
                ) {
                    title = context.getString(failedTitle)
                }
                if (manual) Result.failure() else Result.retry()
            }
        }
    }

    private fun pruneOldBackups(folder: DocumentFile, retention: Int) {
        val files = folder.listFiles().filter { it.isFile }
        val expired = AutomaticBackupPolicy
            .expiredFileNames(files.mapNotNull { it.name }, retention)
            .toSet()
        files.filter { it.name in expired }.forEach { it.delete() }
    }
}
