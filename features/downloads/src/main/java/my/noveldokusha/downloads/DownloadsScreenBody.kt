package my.noveldokusha.downloads

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldoksuha.coreui.theme.colorApp
import my.noveldoksuha.data.DownloadStatus
import my.noveldoksuha.data.DownloadTask
import my.noveldokusha.feature.local_database.DownloadedChapter

@Composable
internal fun DownloadsScreenBody(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    tasks: List<DownloadTask>,
    isPaused: Boolean,
    downloaded: List<DownloadedChapter>,
    onResume: () -> Unit,
    onRetry: (String) -> Unit,
    onRetryAllFailed: () -> Unit,
    onCancel: (String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onChapterClick: (DownloadedChapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { onTabSelected(0) },
                text = {
                    val label = if (tasks.isEmpty()) {
                        stringResource(R.string.downloads_tab_active)
                    } else {
                        stringResource(R.string.downloads_tab_active) + " (${tasks.size})"
                    }
                    Text(label)
                },
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { onTabSelected(1) },
                text = {
                    val label = if (downloaded.isEmpty()) {
                        stringResource(R.string.downloads_tab_downloaded)
                    } else {
                        stringResource(R.string.downloads_tab_downloaded) + " (${downloaded.size})"
                    }
                    Text(label)
                },
            )
        }
        when (selectedTab) {
            0 -> ActiveDownloadsTab(
                tasks = tasks,
                isPaused = isPaused,
                onResume = onResume,
                onRetry = onRetry,
                onRetryAllFailed = onRetryAllFailed,
                onCancel = onCancel,
            )

            else -> DownloadedTab(
                downloaded = downloaded,
                onChapterClick = onChapterClick,
                onDeleteDownload = onDeleteDownload,
            )
        }
    }
}

@Composable
private fun ActiveDownloadsTab(
    tasks: List<DownloadTask>,
    isPaused: Boolean,
    onResume: () -> Unit,
    onRetry: (String) -> Unit,
    onRetryAllFailed: () -> Unit,
    onCancel: (String) -> Unit,
) {
    if (tasks.isEmpty()) {
        EmptyDownloadsView(
            icon = { Icon(Icons.Outlined.CloudDownload, null, modifier = Modifier.size(56.dp)) },
            title = stringResource(R.string.no_active_downloads),
            hint = stringResource(R.string.no_active_downloads_hint),
        )
        return
    }

    val active = tasks.count { it.status == DownloadStatus.DOWNLOADING }
    val queued = tasks.count { it.status == DownloadStatus.QUEUED }
    val failed = tasks.count { it.status == DownloadStatus.FAILED }
    val overallProgress = remember(tasks) {
        tasks.filter { it.status != DownloadStatus.FAILED }
            .map { if (it.status == DownloadStatus.DOWNLOADING) it.progress else 0f }
            .average()
            .toFloat()
            .coerceIn(0f, 1f)
            .takeUnless { it.isNaN() } ?: 0f
    }
    val groups = remember(tasks) {
        tasks.groupBy { it.bookUrl }.map { (bookUrl, list) ->
            ActiveBookGroup(
                bookUrl = bookUrl,
                bookTitle = list.first().bookTitle,
                tasks = list,
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item(key = "summary") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isPaused) {
                            stringResource(R.string.downloads_summary_paused, tasks.size)
                        } else {
                            stringResource(R.string.downloads_summary_active, active, queued, failed)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (isPaused) {
                        androidx.compose.material3.TextButton(onClick = onResume) {
                            Text(stringResource(R.string.resume_downloads))
                        }
                    }
                    if (failed > 0) {
                        androidx.compose.material3.TextButton(onClick = onRetryAllFailed) {
                            Text(stringResource(R.string.retry_failed_downloads))
                        }
                    }
                }
                if (!isPaused) {
                    LinearProgressIndicator(
                        progress = { overallProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 4.dp)
                            .height(4.dp),
                        color = ColorAccent,
                    )
                }
            }
        }
        groups.forEach { group ->
            item(key = "header_${group.bookUrl}") {
                BookGroupHeader(
                    title = group.bookTitle,
                    subtitle = stringResource(R.string.downloads_book_group_count, group.tasks.size),
                    progress = group.tasks
                        .filter { it.status != DownloadStatus.FAILED }
                        .map { if (it.status == DownloadStatus.DOWNLOADING) it.progress else 0f }
                        .average()
                        .toFloat()
                        .takeUnless { it.isNaN() } ?: 0f,
                    showProgress = group.tasks.any { it.status == DownloadStatus.DOWNLOADING },
                )
            }
            items(
                items = group.tasks,
                key = { "task_${it.chapterUrl}" },
            ) { task ->
                ActiveDownloadRow(
                    task = task,
                    onRetry = { onRetry(task.chapterUrl) },
                    onCancel = { onCancel(task.chapterUrl) },
                )
            }
        }
    }
}

private data class ActiveBookGroup(
    val bookUrl: String,
    val bookTitle: String,
    val tasks: List<DownloadTask>,
)

@Composable
private fun BookGroupHeader(
    title: String,
    subtitle: String,
    progress: Float,
    showProgress: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorApp.tintedSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f),
                )
            }
            if (showProgress) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(3.dp),
                    color = ColorAccent,
                    trackColor = Color.Transparent,
                )
            }
        }
    }
}

@Composable
private fun ActiveDownloadRow(
    task: DownloadTask,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(
                text = task.chapterTitle,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Column(modifier = Modifier.fillMaxWidth()) {
                when (task.status) {
                    DownloadStatus.DOWNLOADING -> {
                        Text(
                            text = stringResource(
                                id = R.string.downloading_percent,
                                (task.progress.coerceIn(0f, 1f) * 100f).roundToInt(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiary,
                        )
                        LinearProgressIndicator(
                            progress = { task.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .height(3.dp),
                            color = ColorAccent,
                        )
                    }
                    DownloadStatus.QUEUED -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onTertiary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.download_queued),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiary,
                        )
                    }
                    DownloadStatus.FAILED -> Text(
                        text = stringResource(R.string.download_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (task.status == DownloadStatus.FAILED) {
                    IconButton(onClick = onRetry) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.retry_download),
                        )
                    }
                }
                IconButton(onClick = onCancel) {
                    Icon(
                        if (task.status == DownloadStatus.FAILED) Icons.Outlined.Delete else Icons.Outlined.CloudOff,
                        contentDescription = stringResource(R.string.cancel_download),
                    )
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

@Composable
private fun DownloadedTab(
    downloaded: List<DownloadedChapter>,
    onChapterClick: (DownloadedChapter) -> Unit,
    onDeleteDownload: (String) -> Unit,
) {
    if (downloaded.isEmpty()) {
        EmptyDownloadsView(
            icon = { Icon(Icons.Outlined.CloudOff, null, modifier = Modifier.size(56.dp)) },
            title = stringResource(R.string.no_downloaded_chapters),
            hint = stringResource(R.string.no_downloaded_chapters_hint),
        )
        return
    }

    val context = LocalContext.current
    val totalBytes = remember(downloaded) { downloaded.sumOf { it.bodyBytes } }
    val totalSize = remember(totalBytes) {
        Formatter.formatShortFileSize(context, totalBytes.coerceAtLeast(0L))
    }
    val groups = remember(downloaded) { downloaded.groupBy { it.bookUrl } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item(key = "summary") {
            Text(
                text = stringResource(
                    R.string.downloaded_summary,
                    downloaded.size,
                    totalSize,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        groups.forEach { (bookUrl, chapters) ->
            item(key = "header_$bookUrl") {
                val bookBytes = chapters.sumOf { it.bodyBytes }
                BookGroupHeader(
                    title = chapters.first().bookTitle,
                    subtitle = stringResource(
                        R.string.downloaded_summary,
                        chapters.size,
                        Formatter.formatShortFileSize(context, bookBytes.coerceAtLeast(0L)),
                    ),
                    progress = 0f,
                    showProgress = false,
                )
            }
            items(
                items = chapters,
                key = { "downloaded_${it.chapterUrl}" },
            ) { chapter ->
                val size = remember(chapter.bodyBytes) {
                    Formatter.formatShortFileSize(context, chapter.bodyBytes.coerceAtLeast(0L))
                }
                ListItem(
                    headlineContent = {
                        Text(
                            text = chapter.chapterTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = {
                        Text(
                            text = stringResource(R.string.downloaded_chapter_meta, size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiary,
                        )
                    },
                    trailingContent = {
                        IconButton(onClick = { onDeleteDownload(chapter.chapterUrl) }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.delete_download),
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier.clickable { onChapterClick(chapter) },
                )
            }
        }
    }
}

@Composable
private fun EmptyDownloadsView(
    icon: @Composable () -> Unit,
    title: String,
    hint: String,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides
                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f),
                ) {
                    icon()
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.65f),
                textAlign = TextAlign.Center,
            )
        }
    }
}
