package my.noveldokusha.downloads

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import my.noveldoksuha.data.DownloadStatus
import my.noveldokusha.navigation.NavigationRouteViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    navigationRouteViewModel: NavigationRouteViewModel = viewModel(),
) {
    val viewModel: DownloadsViewModel = viewModel()
    val tasks by viewModel.tasks.collectAsState()
    val isPaused by viewModel.isPaused.collectAsState()
    val downloaded by viewModel.downloaded.collectAsState()
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showDeleteAllDialog by rememberSaveable { mutableStateOf(false) }
    val hasFailed = remember(tasks) { tasks.any { it.status == DownloadStatus.FAILED } }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text(stringResource(R.string.delete_all_downloads)) },
            text = { Text(stringResource(R.string.delete_all_downloads_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteAllDialog = false
                    viewModel.deleteAllDownloads()
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
                title = {
                    Text(
                        text = stringResource(R.string.title_downloads),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                actions = {
                    if (selectedTab == 0 && tasks.isNotEmpty()) {
                        if (hasFailed) {
                            IconButton(onClick = viewModel::retryAllFailed) {
                                Icon(
                                    Icons.Outlined.Refresh,
                                    contentDescription = stringResource(R.string.retry_failed_downloads),
                                )
                            }
                        }
                        if (isPaused) {
                            IconButton(onClick = viewModel::resumeAll) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.resume_downloads),
                                )
                            }
                        } else {
                            IconButton(onClick = viewModel::pauseAll) {
                                Icon(
                                    Icons.Filled.Pause,
                                    contentDescription = stringResource(R.string.pause_downloads),
                                )
                            }
                        }
                    }
                    if (selectedTab == 1 && downloaded.isNotEmpty()) {
                        IconButton(onClick = { showDeleteAllDialog = true }) {
                            Icon(
                                Icons.Filled.DeleteSweep,
                                contentDescription = stringResource(R.string.delete_all_downloads),
                            )
                        }
                    }
                },
            )
        },
        content = { innerPadding ->
            DownloadsScreenBody(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it },
                tasks = tasks,
                isPaused = isPaused,
                downloaded = downloaded,
                onResume = viewModel::resumeAll,
                onRetry = viewModel::retry,
                onRetryAllFailed = viewModel::retryAllFailed,
                onCancel = viewModel::cancel,
                onDeleteDownload = viewModel::deleteDownload,
                onChapterClick = { chapter ->
                    context.startActivity(
                        navigationRouteViewModel.reader(
                            context = context,
                            bookUrl = chapter.bookUrl,
                            chapterUrl = chapter.chapterUrl,
                        )
                    )
                },
                modifier = Modifier.padding(innerPadding),
            )
        },
    )
}
