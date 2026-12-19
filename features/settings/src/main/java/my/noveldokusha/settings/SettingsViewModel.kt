package my.noveldokusha.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bumptech.glide.Glide
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.noveldoksuha.coreui.BaseViewModel
import my.noveldoksuha.coreui.mappers.toPreferenceTheme
import my.noveldoksuha.coreui.mappers.toTheme
import my.noveldoksuha.coreui.theme.Themes
import my.noveldoksuha.data.AppRemoteRepository
import my.noveldoksuha.data.AppRepository
import my.noveldoksuha.data.DownloadManager
import my.noveldoksuha.data.DownloadStatus
import my.noveldoksuha.interactor.WorkersInteractions
import my.noveldokusha.core.AppCoroutineScope
import my.noveldokusha.core.AppFileResolver
import my.noveldokusha.core.Toasty
import my.noveldokusha.core.appPreferences.AppPreferences
import my.noveldokusha.core.backup.AutomaticBackupPolicy
import my.noveldokusha.core.backup.BackupProgress
import my.noveldokusha.core.backup.BackupProgressTracker
import my.noveldokusha.core.utils.asMutableStateOf
import my.noveldokusha.text_translator.domain.TranslationManager
import my.noveldokusha.tooling.backup_create.BackupFileInfo
import my.noveldokusha.tooling.backup_create.BackupHistoryRepository
import my.noveldokusha.tooling.backup_restore.RestoreDataService
import timber.log.Timber
import java.io.File
import javax.inject.Inject

@HiltViewModel
internal class SettingsViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val appScope: AppCoroutineScope,
    private val appPreferences: AppPreferences,
    @ApplicationContext private val context: Context,
    private val translationManager: TranslationManager,
    stateHandle: SavedStateHandle,
    private val appFileResolver: AppFileResolver,
    private val appRemoteRepository: AppRemoteRepository,
    private val toasty: Toasty,
    private val workersInteractions: WorkersInteractions,
    private val downloadManager: DownloadManager,
    private val backupHistoryRepository: BackupHistoryRepository,
    private val progressTracker: BackupProgressTracker,
) : BaseViewModel() {

    private val themeId by appPreferences.THEME_ID.state(viewModelScope)

    private val automaticBackupFolderName = mutableStateOf(
        resolveBackupFolderName(appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI.value)
    )

    val state = SettingsScreenState(
        databaseSize = stateHandle.asMutableStateOf("databaseSize") { "" },
        imageFolderSize = stateHandle.asMutableStateOf("imageFolderSize") { "" },
        followsSystemTheme = appPreferences.THEME_FOLLOW_SYSTEM.state(viewModelScope),
        currentTheme = derivedStateOf { themeId.toTheme },
        isTranslationSettingsVisible = mutableStateOf(translationManager.available),
        translationModelsStates = translationManager.models,
        updateAppSetting = SettingsScreenState.UpdateApp(
            currentAppVersion = appRemoteRepository.getCurrentAppVersion().toString(),
            showNewVersionDialog = mutableStateOf(null),
            appUpdateCheckerEnabled = appPreferences.GLOBAL_APP_UPDATER_CHECKER_ENABLED.state(
                viewModelScope
            ),
            checkingForNewVersion = mutableStateOf(false)
        ),
        libraryAutoUpdate = SettingsScreenState.LibraryAutoUpdate(
            autoUpdateEnabled = appPreferences.GLOBAL_APP_AUTOMATIC_LIBRARY_UPDATES_ENABLED.state(
                viewModelScope
            ),
            autoUpdateIntervalHours = appPreferences.GLOBAL_APP_AUTOMATIC_LIBRARY_UPDATES_INTERVAL_HOURS.state(
                viewModelScope
            )
        ),
        automaticBackup = SettingsScreenState.AutomaticBackup(
            enabled = appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_ENABLED.state(viewModelScope),
            intervalDays = appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_INTERVAL_DAYS.state(
                viewModelScope
            ),
            folderName = automaticBackupFolderName,
            includeImages = appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_INCLUDE_IMAGES.state(
                viewModelScope
            ),
            retention = appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_RETENTION.state(
                viewModelScope
            ),
        ),
        downloadConcurrency = appPreferences.GLOBAL_DOWNLOAD_CONCURRENCY.state(viewModelScope),
        downloadedCount = mutableStateOf(0),
        downloadedBytes = mutableStateOf(0L),
        activeDownloadCount = mutableStateOf(0),
        backupHistory = mutableStateOf(emptyList()),
        backupHistoryLoading = mutableStateOf(false),
        backupProgress = mutableStateOf(BackupProgress()),
    )

    init {
        updateDatabaseSize()
        updateImagesFolderSize()
        viewModelScope.launch {
            appRepository.eventDataRestored.collect {
                updateDatabaseSize()
                updateImagesFolderSize()
            }
        }
        viewModelScope.launch {
            downloadManager.downloadedChapters.collect { downloaded ->
                state.downloadedCount.value = downloaded.size
                state.downloadedBytes.value = downloaded.sumOf { it.bodyBytes.coerceAtLeast(0L) }
            }
        }
        viewModelScope.launch {
            downloadManager.tasks.collect { tasks ->
                state.activeDownloadCount.value = tasks.count {
                    it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
                }
            }
        }
        viewModelScope.launch {
            progressTracker.state.collect { progress ->
                val wasActive = state.backupProgress.value.active
                state.backupProgress.value = progress
                if (wasActive && !progress.active) {
                    refreshBackupHistory()
                    updateDatabaseSize()
                    updateImagesFolderSize()
                }
            }
        }
        refreshBackupHistory()
    }

    fun onDownloadConcurrencyChange(concurrency: Int) {
        appPreferences.GLOBAL_DOWNLOAD_CONCURRENCY.value =
            concurrency.coerceIn(1, DownloadManager.MAX_CONCURRENCY_LIMIT)
    }

    fun refreshBackupHistory() {
        val folderUri = appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI.value
        viewModelScope.launch {
            state.backupHistoryLoading.value = true
            state.backupHistory.value = backupHistoryRepository.listBackups(folderUri)
            state.backupHistoryLoading.value = false
        }
    }

    fun onDeleteBackup(file: BackupFileInfo) {
        val folderUri = appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI.value
        viewModelScope.launch {
            val deleted = backupHistoryRepository.deleteBackup(folderUri, file.name)
            if (deleted) {
                toasty.show(R.string.backup_deleted)
                refreshBackupHistory()
            } else {
                toasty.show(R.string.failed_to_delete_backup)
            }
        }
    }

    fun onRestoreBackup(file: BackupFileInfo) {
        if (state.backupProgress.value.active) {
            toasty.show(R.string.backup_in_progress)
            return
        }
        RestoreDataService.start(context, file.uri)
    }

    fun downloadTranslationModel(lang: String) {
        translationManager.downloadModel(lang)
    }

    fun removeTranslationModel(lang: String) {
        translationManager.removeModel(lang)
    }

    fun cleanDatabase() = appScope.launch(Dispatchers.IO) {
        appRepository.settings.clearNonLibraryData()
        appRepository.vacuum()
        updateDatabaseSize()
    }

    fun cleanImagesFolder() = appScope.launch(Dispatchers.IO) {
        val libraryFolders = appRepository.libraryBooks.getAllInLibrary()
            .asSequence()
            .map { appFileResolver.getLocalBookFolderName(it.url) }
            .toSet()

        appRepository.settings.folderBooks.listFiles()
            ?.asSequence()
            ?.filter { it.isDirectory && it.exists() }
            ?.filter { it.name !in libraryFolders }
            ?.forEach { it.deleteRecursively() }
        updateImagesFolderSize()
        Glide.get(context).clearDiskCache()
    }

    fun onFollowSystemChange(follow: Boolean) {
        appPreferences.THEME_FOLLOW_SYSTEM.value = follow
    }

    fun onThemeChange(themes: Themes) {
        appPreferences.THEME_ID.value = themes.toPreferenceTheme
    }

    private fun updateDatabaseSize() = viewModelScope.launch {
        val size = appRepository.getDatabaseSizeBytes()
        state.databaseSize.value = Formatter.formatFileSize(appPreferences.context, size)
    }

    private fun updateImagesFolderSize() = viewModelScope.launch {
        val size = getFolderSizeBytes(appRepository.settings.folderBooks)
        state.imageFolderSize.value = Formatter.formatFileSize(appPreferences.context, size)
    }

    fun onCheckForUpdatesManual() {
        viewModelScope.launch {
            state.updateAppSetting.checkingForNewVersion.value = true
            val current = appRemoteRepository.getCurrentAppVersion()
            appRemoteRepository.getLastAppVersion()
                .onSuccess { new ->
                    if (new.version > current) {
                        state.updateAppSetting.showNewVersionDialog.value = new
                    } else {
                        toasty.show(R.string.you_already_have_the_last_version)
                    }
                }.onError {
                    toasty.show(R.string.failed_to_check_last_app_version)
                }
            state.updateAppSetting.checkingForNewVersion.value = false
        }
    }

    fun onAutomaticBackupEnabledChange(enabled: Boolean) {
        if (enabled && appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI.value.isBlank()) {
            toasty.show(R.string.choose_backup_folder_first)
            return
        }
        appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_ENABLED.value = enabled
    }

    fun onAutomaticBackupIntervalChange(days: Int) {
        appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_INTERVAL_DAYS.value = days
    }

    fun onAutomaticBackupIncludeImagesChange(includeImages: Boolean) {
        appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_INCLUDE_IMAGES.value = includeImages
    }

    fun onAutomaticBackupRetentionChange(retention: Int) {
        appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_RETENTION.value =
            retention.coerceAtLeast(AutomaticBackupPolicy.MIN_RETENTION)
    }

    fun onBackupNow() {
        if (appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI.value.isBlank()) {
            toasty.show(R.string.choose_backup_folder_first)
            return
        }
        if (state.backupProgress.value.active) {
            toasty.show(R.string.backup_in_progress)
            return
        }
        workersInteractions.runBackupNow()
        toasty.show(R.string.creating_backup)
    }

    fun onAutomaticBackupFolderSelected(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (e: SecurityException) {
            Timber.e(e, "Could not persist backup folder permission")
            toasty.show(R.string.failed_to_select_backup_folder)
            return
        }

        val previous = appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI.value
        if (previous.isNotBlank() && previous != uri.toString()) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(Uri.parse(previous), flags)
            }
        }

        appPreferences.GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI.value = uri.toString()
        state.automaticBackup.folderName.value = resolveBackupFolderName(uri.toString())
        refreshBackupHistory()
    }
}

private fun resolveBackupFolderName(uriString: String): String {
    if (uriString.isBlank()) return ""
    val decoded = Uri.decode(uriString)
    val tree = decoded.substringAfter("/tree/", decoded)
    return tree
        .substringAfterLast(':')
        .substringAfterLast('/')
        .ifBlank { tree }
}

private suspend fun getFolderSizeBytes(file: File): Long = withContext(Dispatchers.IO) {
    when {
        !file.exists() -> 0
        file.isFile -> file.length()
        else -> file.walkBottomUp().sumOf { if (it.isDirectory) 0 else it.length() }
    }
}


