package my.noveldokusha.tooling.backup_create

import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import androidx.core.app.NotificationCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.noveldoksuha.coreui.states.NotificationsCenter
import my.noveldoksuha.coreui.states.removeProgressBar
import my.noveldoksuha.coreui.states.text
import my.noveldoksuha.coreui.states.title
import my.noveldokusha.core.Response
import my.noveldokusha.core.backup.BackupOperation
import my.noveldokusha.core.backup.BackupProgressTracker
import my.noveldokusha.core.tryAsResponse
import my.noveldokusha.core.utils.Extra_Boolean
import my.noveldokusha.core.utils.Extra_Uri
import my.noveldokusha.core.utils.isServiceRunning
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
internal class BackupDataService : Service() {

    @Inject
    lateinit var backupWriter: BackupWriter

    @Inject
    lateinit var notificationsCenter: NotificationsCenter

    @Inject
    lateinit var progressTracker: BackupProgressTracker

    private val channelName by lazy { getString(R.string.notification_channel_name_backup) }
    private val channelId = "Backup"
    private val notificationId: Int = channelId.hashCode()

    private class IntentData : Intent {
        var uri by Extra_Uri()
        var backupImages by Extra_Boolean()
        var backupSettings by Extra_Boolean()

        constructor(intent: Intent) : super(intent)
        constructor(
            ctx: Context,
            uri: Uri,
            backupImages: Boolean,
            backupSettings: Boolean
        ) : super(
            ctx,
            BackupDataService::class.java
        ) {
            this.uri = uri
            this.backupImages = backupImages
            this.backupSettings = backupSettings
        }
    }

    companion object {
        fun start(
            ctx: Context,
            uri: Uri,
            backupImages: Boolean,
            backupSettings: Boolean = true
        ) {
            if (!isRunning(ctx))
                ctx.startService(IntentData(ctx, uri, backupImages, backupSettings))
        }

        private fun isRunning(context: Context): Boolean =
            context.isServiceRunning(BackupDataService::class.java)
    }

    private lateinit var notificationBuilder: NotificationCompat.Builder
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notificationBuilder = notificationsCenter.showNotification(
            channelId = channelId,
            channelName = channelName,
            notificationId = notificationId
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

        job = CoroutineScope(Dispatchers.IO).launch {
            progressTracker.start(BackupOperation.BACKUP)
            val result = tryAsResponse {
                backupData(intentData.uri, intentData.backupImages, intentData.backupSettings)
            }
            result.onError {
                Timber.e(it.exception)
            }
            val success = result.toSuccessOrNull()?.data == true
            progressTracker.finish(
                operation = BackupOperation.BACKUP,
                success = success,
                message = if (success) null else getString(R.string.failed_to_make_backup),
            )

            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    /**
     * Backup data function. Backups the library, settings and optional images
     * given an uri. A zip file is created with a root file named
     * "database.sqlite3", a "preferences.json" with app settings and an
     * optional "books" folder where all the images will be stored (each
     * subfolder is a book with its own structure).
     *
     * This function assumes the WRITE_EXTERNAL_STORAGE permission is granted.
     * This function will also show a status notificaton of the backup progress.
     */
    private suspend fun backupData(
        uri: Uri,
        backupImages: Boolean,
        backupSettings: Boolean
    ): Boolean = withContext(Dispatchers.IO) {

        notificationsCenter.showNotification(
            notificationId = notificationId,
            channelName = channelName,
            channelId = channelId
        ) {
            title = getString(R.string.backup)
            text = getString(R.string.creating_backup)
            setProgress(100, 0, true)
        }

        val outputStream = contentResolver.openOutputStream(uri)
        if (outputStream == null) {
            notificationsCenter.modifyNotification(
                notificationBuilder,
                notificationId = notificationId
            ) {
                removeProgressBar()
                text = getString(R.string.failed_to_make_backup)
            }
            return@withContext false
        }

        var lastPercent = -1
        val result = tryAsResponse {
            outputStream.use {
                backupWriter.writeBackup(
                    outputStream = it,
                    backupImages = backupImages,
                    backupSettings = backupSettings,
                    onStep = { step ->
                        val textRes = when (step) {
                            BackupWriter.Step.DATABASE -> R.string.copying_database
                            BackupWriter.Step.PREFERENCES -> R.string.copying_settings
                            BackupWriter.Step.IMAGES -> R.string.copying_images
                        }
                        notificationsCenter.modifyNotification(
                            notificationBuilder,
                            notificationId = notificationId
                        ) {
                            text = getString(textRes)
                        }
                    },
                    onProgress = { fraction ->
                        val percent = (fraction.coerceIn(0f, 1f) * 100f).toInt()
                        if (percent != lastPercent) {
                            lastPercent = percent
                            notificationsCenter.modifyNotification(
                                notificationBuilder,
                                notificationId = notificationId
                            ) {
                                setProgress(100, percent, false)
                            }
                        }
                    },
                )
            }
        }
        result.onError {
            Timber.e(it.exception)
            notificationsCenter.modifyNotification(
                notificationBuilder,
                notificationId = notificationId
            ) {
                removeProgressBar()
                text = getString(R.string.failed_to_make_backup)
            }
        }
        val success = result.toSuccessOrNull() != null
        if (success) {
            notificationsCenter.showNotification(
                notificationId = "Backup saved success".hashCode(),
                channelId = channelId,
                channelName = channelName
            ) {
                title = getString(R.string.backup_saved)
            }
        }
        success
    }
}