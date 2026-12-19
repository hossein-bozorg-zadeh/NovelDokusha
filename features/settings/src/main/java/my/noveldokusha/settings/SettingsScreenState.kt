package my.noveldokusha.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshots.SnapshotStateList
import my.noveldoksuha.coreui.theme.Themes
import my.noveldokusha.core.backup.BackupProgress
import my.noveldokusha.core.domain.RemoteAppVersion
import my.noveldokusha.text_translator.domain.TranslationModelState
import my.noveldokusha.tooling.backup_create.BackupFileInfo

internal enum class SettingsPage(@StringRes val titleRes: Int) {
    MAIN(R.string.title_settings),
    APPEARANCE(R.string.settings_appearance),
    DOWNLOADS(R.string.settings_downloads),
    LIBRARY(R.string.library_updates),
    BACKUP(R.string.backup),
    DATA(R.string.data),
    TRANSLATION(R.string.settings_title_translation_models),
    UPDATES(R.string.settings_updates),
}

data class SettingsScreenState(
    val databaseSize: MutableState<String>,
    val imageFolderSize: MutableState<String>,
    val followsSystemTheme: State<Boolean>,
    val currentTheme: State<Themes>,
    val isTranslationSettingsVisible: State<Boolean>,
    val translationModelsStates: SnapshotStateList<TranslationModelState>,
    val updateAppSetting: UpdateApp,
    val libraryAutoUpdate: LibraryAutoUpdate,
    val automaticBackup: AutomaticBackup,
    val downloadConcurrency: State<Int>,
    val downloadedCount: MutableState<Int>,
    val downloadedBytes: MutableState<Long>,
    val activeDownloadCount: MutableState<Int>,
    val backupHistory: MutableState<List<BackupFileInfo>>,
    val backupHistoryLoading: MutableState<Boolean>,
    val backupProgress: MutableState<BackupProgress>,
) {
    data class UpdateApp(
        val currentAppVersion: String,
        val appUpdateCheckerEnabled: MutableState<Boolean>,
        val showNewVersionDialog: MutableState<RemoteAppVersion?>,
        val checkingForNewVersion: MutableState<Boolean>,
    )

    data class LibraryAutoUpdate(
        val autoUpdateEnabled: MutableState<Boolean>,
        val autoUpdateIntervalHours: MutableState<Int>,
    )

    data class AutomaticBackup(
        val enabled: MutableState<Boolean>,
        val intervalDays: MutableState<Int>,
        val folderName: MutableState<String>,
        val includeImages: MutableState<Boolean>,
        val retention: MutableState<Int>,
    )
}
