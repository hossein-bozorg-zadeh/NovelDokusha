package my.noveldokusha.settings

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import my.noveldoksuha.coreui.components.CollapsibleDivider
import my.noveldokusha.navigation.NavigationRouteViewModel
import my.noveldokusha.settings.sections.AppUpdates
import my.noveldokusha.settings.sections.LibraryAutoUpdate
import my.noveldokusha.settings.sections.SettingsBackup
import my.noveldokusha.settings.sections.SettingsData
import my.noveldokusha.settings.sections.SettingsDownloads
import my.noveldokusha.settings.sections.SettingsTheme
import my.noveldokusha.settings.sections.SettingsTranslationModels
import my.noveldokusha.tooling.backup_create.onBackupCreate
import my.noveldokusha.tooling.backup_create.rememberAutomaticBackupFolderPicker
import my.noveldokusha.tooling.backup_restore.onBackupRestore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navigationRouteViewModel: NavigationRouteViewModel = viewModel(),
    onOpenDownloads: () -> Unit = {},
) {
    val viewModel: SettingsViewModel = viewModel()
    val state = viewModel.state
    val context = LocalContext.current
    val onSelectBackupFolder = rememberAutomaticBackupFolderPicker { uri ->
        viewModel.onAutomaticBackupFolderSelected(uri)
    }
    val onBackupData = onBackupCreate()
    val onRestoreData = onBackupRestore()

    var currentPage by rememberSaveable { mutableStateOf(SettingsPage.MAIN) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    BackHandler(enabled = currentPage != SettingsPage.MAIN) {
        currentPage = SettingsPage.MAIN
    }

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
        snapAnimationSpec = null,
        flingAnimationSpec = null
    )

    Scaffold(
        modifier = if (currentPage == SettingsPage.MAIN) {
            Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
        } else {
            Modifier
        },
        topBar = {
            Column {
                if (currentPage == SettingsPage.MAIN) {
                    TopAppBar(
                        scrollBehavior = scrollBehavior,
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Unspecified,
                            scrolledContainerColor = Color.Unspecified,
                        ),
                        title = {
                            Text(
                                text = stringResource(id = R.string.title_settings),
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                    )
                    CollapsibleDivider(scrollBehavior.state)
                } else {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Unspecified,
                            scrolledContainerColor = Color.Unspecified,
                        ),
                        navigationIcon = {
                            IconButton(onClick = { currentPage = SettingsPage.MAIN }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.settings_back),
                                )
                            }
                        },
                        title = {
                            Text(
                                text = stringResource(id = currentPage.titleRes),
                                style = MaterialTheme.typography.headlineSmall,
                            )
                        },
                    )
                }
            }
        },
        content = { innerPadding ->
            when (currentPage) {
                SettingsPage.MAIN -> SettingsScreenBody(
                    state = state,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onOpenPage = { currentPage = it },
                    onCheckSources = {
                        context.startActivity(navigationRouteViewModel.sourceHealth(context))
                    },
                    onOpenExtensions = {
                        context.startActivity(navigationRouteViewModel.extensionCatalogs(context))
                    },
                    modifier = Modifier.padding(innerPadding),
                )

                SettingsPage.APPEARANCE -> SettingsSubpage(innerPadding) {
                    SettingsTheme(
                        currentFollowSystem = state.followsSystemTheme.value,
                        currentTheme = state.currentTheme.value,
                        onFollowSystemChange = viewModel::onFollowSystemChange,
                        onCurrentThemeChange = viewModel::onThemeChange,
                    )
                }

                SettingsPage.DOWNLOADS -> SettingsSubpage(innerPadding) {
                    SettingsDownloads(
                        concurrency = state.downloadConcurrency.value,
                        downloadedCount = state.downloadedCount.value,
                        downloadedSize = Formatter.formatShortFileSize(
                            context,
                            state.downloadedBytes.value.coerceAtLeast(0L),
                        ),
                        activeCount = state.activeDownloadCount.value,
                        onConcurrencyChange = viewModel::onDownloadConcurrencyChange,
                        onOpenDownloads = {
                            currentPage = SettingsPage.MAIN
                            onOpenDownloads()
                        },
                    )
                }

                SettingsPage.LIBRARY -> SettingsSubpage(innerPadding) {
                    LibraryAutoUpdate(state = state.libraryAutoUpdate)
                }

                SettingsPage.BACKUP -> SettingsSubpage(innerPadding) {
                    SettingsBackup(
                        automaticBackup = state.automaticBackup,
                        backupHistory = state.backupHistory.value,
                        backupHistoryLoading = state.backupHistoryLoading.value,
                        backupProgress = state.backupProgress.value,
                        onBackupData = onBackupData,
                        onRestoreData = onRestoreData,
                        onBackupNow = viewModel::onBackupNow,
                        onAutomaticBackupEnabledChange = viewModel::onAutomaticBackupEnabledChange,
                        onAutomaticBackupIntervalChange = viewModel::onAutomaticBackupIntervalChange,
                        onAutomaticBackupIncludeImagesChange = viewModel::onAutomaticBackupIncludeImagesChange,
                        onAutomaticBackupRetentionChange = viewModel::onAutomaticBackupRetentionChange,
                        onSelectBackupFolder = onSelectBackupFolder,
                        onRefreshHistory = viewModel::refreshBackupHistory,
                        onDeleteBackup = viewModel::onDeleteBackup,
                        onRestoreBackup = viewModel::onRestoreBackup,
                    )
                }

                SettingsPage.DATA -> SettingsSubpage(innerPadding) {
                    SettingsData(
                        databaseSize = state.databaseSize.value,
                        imagesFolderSize = state.imageFolderSize.value,
                        onCleanDatabase = viewModel::cleanDatabase,
                        onCleanImageFolder = viewModel::cleanImagesFolder,
                    )
                }

                SettingsPage.TRANSLATION -> SettingsSubpage(innerPadding) {
                    SettingsTranslationModels(
                        translationModelsStates = state.translationModelsStates,
                        onDownloadTranslationModel = viewModel::downloadTranslationModel,
                        onRemoveTranslationModel = viewModel::removeTranslationModel,
                    )
                }

                SettingsPage.UPDATES -> SettingsSubpage(innerPadding) {
                    AppUpdates(
                        state = state.updateAppSetting,
                        onCheckForUpdatesManual = viewModel::onCheckForUpdatesManual,
                    )
                }
            }
        }
    )
}

@Composable
private fun SettingsSubpage(
    innerPadding: PaddingValues,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .verticalScroll(rememberScrollState()),
    ) {
        content()
        Spacer(modifier = Modifier.height(120.dp))
    }
}
