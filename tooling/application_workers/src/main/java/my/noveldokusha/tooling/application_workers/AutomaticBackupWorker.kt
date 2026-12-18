package my.noveldokusha.tooling.application_workers

import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldoksuha.coreui.states.NotificationsCenter
import my.noveldoksuha.coreui.states.title
import my.noveldokusha.core.Response
import my.noveldokusha.core.appPreferences.AppPreferences
import my.noveldokusha.core.tryAsResponse
import my.noveldokusha.tooling.backup_create.BackupWriter
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Periodic local backup into a user-picked folder (SAF tree). The folder
 * permission is persisted by the settings picker, so this worker can write
 * without any UI. Keeps the newest [MAX_BACKUPS] automatic backup archives and
 * never touches manual backups.
 */
@HiltWorker
internal class AutomaticBackupWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParameters: WorkerParameters,
    private val appPreferences: AppPreferences,
    private val backupWriter: BackupWriter,
    private val notificationsCenter: NotificationsCenter,
) : CoroutineWorker(context, workerParameters) {

    companion object {
        const val TAG = "AutomaticBackup"
        const val AUTO_BACKUP_PREFIX = "noveldokusha_auto_backup_"
        const val MAX_BACKUPS = 3
        private const val CHANNEL_ID = "Automatic backup"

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
    }

    override suspend fun doWork(): Result {
        if (!appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_ENABLED.value) return Result.success()
        val folderUri = appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI.value
        if (folderUri.isBlank()) return Result.success()

        val result = tryAsResponse {
            withContext(Dispatchers.IO) {
                val folder = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                    ?: error("Backup folder unavailable")
                if (!folder.exists() || !folder.canWrite()) {
                    error("Backup folder is not writable")
                }

                val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
                val fileName = "$AUTO_BACKUP_PREFIX$timestamp.zip"
                val document = folder.createFile("application/zip", fileName)
                    ?: error("Could not create backup file")

                try {
                    context.contentResolver.openOutputStream(document.uri)?.use { output ->
                        backupWriter.writeBackup(
                            outputStream = output,
                            backupImages = false,
                            backupSettings = true,
                        )
                    } ?: error("Could not open backup file")
                } catch (e: Exception) {
                    document.delete()
                    throw e
                }

                pruneOldBackups(folder)
            }
        }

        val channelName = context.getString(R.string.notification_channel_name_automatic_backup)
        return when (result) {
            is Response.Success -> {
                notificationsCenter.showNotification(
                    channelId = CHANNEL_ID,
                    channelName = channelName,
                    notificationId = "Automatic backup saved".hashCode(),
                    importance = NotificationManager.IMPORTANCE_LOW,
                ) {
                    title = context.getString(R.string.automatic_backup_saved)
                }
                Result.success()
            }

            is Response.Error -> {
                Timber.e(result.exception, "Automatic backup failed")
                notificationsCenter.showNotification(
                    channelId = CHANNEL_ID,
                    channelName = channelName,
                    notificationId = "Automatic backup failed".hashCode(),
                    importance = NotificationManager.IMPORTANCE_LOW,
                ) {
                    title = context.getString(R.string.automatic_backup_failed)
                }
                Result.retry()
            }
        }
    }

    private fun pruneOldBackups(folder: DocumentFile) {
        val backups = folder.listFiles()
            .filter { it.isFile && it.name?.startsWith(AUTO_BACKUP_PREFIX) == true }
            .sortedBy { it.name }
        backups.dropLast(MAX_BACKUPS).forEach { it.delete() }
    }
}
