package my.noveldokusha.settings.sections

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldoksuha.coreui.theme.textPadding
import my.noveldokusha.settings.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsDownloads(
    concurrency: Int,
    downloadedCount: Int,
    downloadedSize: String,
    activeCount: Int,
    onConcurrencyChange: (Int) -> Unit,
    onOpenDownloads: () -> Unit,
) {
    Column {
        Text(
            text = stringResource(id = R.string.settings_downloads),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.textPadding(),
            color = ColorAccent,
        )
        ListItem(
            headlineContent = {
                Text(text = stringResource(R.string.download_concurrency))
            },
            supportingContent = {
                Column {
                    Text(text = stringResource(R.string.download_concurrency_description))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        downloadConcurrencyOptions.forEach { count ->
                            FilterChip(
                                selected = count == concurrency,
                                onClick = { onConcurrencyChange(count) },
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.download_concurrency_value,
                                            count,
                                        )
                                    )
                                },
                            )
                        }
                    }
                }
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            },
        )
        ListItem(
            headlineContent = {
                Text(text = stringResource(R.string.open_downloads))
            },
            supportingContent = {
                Text(
                    text = if (activeCount > 0) {
                        stringResource(R.string.settings_summary_downloads_active, activeCount, concurrency)
                    } else {
                        stringResource(R.string.open_downloads_description)
                    }
                )
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.CloudDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            },
            trailingContent = {
                Icon(Icons.Outlined.ChevronRight, contentDescription = null)
            },
            modifier = Modifier.clickable { onOpenDownloads() },
        )
        ListItem(
            headlineContent = {
                Text(text = stringResource(R.string.downloaded_chapters_title))
            },
            supportingContent = {
                Text(
                    text = if (downloadedCount == 0) {
                        stringResource(R.string.downloaded_chapters_empty)
                    } else {
                        stringResource(
                            R.string.downloaded_chapters_summary,
                            downloadedCount,
                            downloadedSize,
                        )
                    }
                )
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.DownloadDone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            },
            trailingContent = {
                Icon(Icons.Outlined.ChevronRight, contentDescription = null)
            },
            modifier = Modifier.clickable { onOpenDownloads() },
        )
    }
}

private val downloadConcurrencyOptions = listOf(1, 2, 3, 4)
