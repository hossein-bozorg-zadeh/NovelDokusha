package my.noveldokusha.settings.sections

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldoksuha.coreui.theme.Success500
import my.noveldoksuha.coreui.theme.textPadding
import my.noveldokusha.core.backup.BackupOperation
import my.noveldokusha.core.backup.BackupProgress
import my.noveldokusha.core.backup.BackupStage
import my.noveldokusha.settings.R
import my.noveldokusha.settings.SettingsScreenState
import my.noveldokusha.tooling.backup_create.BackupFileInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsBackup(
    automaticBackup: SettingsScreenState.AutomaticBackup,
    backupHistory: List<BackupFileInfo> = emptyList(),
    backupHistoryLoading: Boolean = false,
    backupProgress: BackupProgress = BackupProgress(),
    onBackupData: () -> Unit = {},
    onRestoreData: () -> Unit = {},
    onBackupNow: () -> Unit = {},
    onAutomaticBackupEnabledChange: (Boolean) -> Unit = {},
    onAutomaticBackupIntervalChange: (Int) -> Unit = {},
    onAutomaticBackupIncludeImagesChange: (Boolean) -> Unit = {},
    onAutomaticBackupRetentionChange: (Int) -> Unit = {},
    onSelectBackupFolder: () -> Unit = {},
    onRefreshHistory: () -> Unit = {},
    onDeleteBackup: (BackupFileInfo) -> Unit = {},
    onRestoreBackup: (BackupFileInfo) -> Unit = {},
) {
    var pendingRestore by remember { mutableStateOf<BackupFileInfo?>(null) }
    var pendingDelete by remember { mutableStateOf<BackupFileInfo?>(null) }

    pendingRestore?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(text = stringResource(R.string.backup_restore_confirm_title)) },
            text = {
                Column {
                    Text(text = stringResource(R.string.backup_restore_confirm_text))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    onRestoreBackup(file)
                }) {
                    Text(text = stringResource(R.string.backup_restore_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }

    pendingDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(text = stringResource(R.string.backup_delete_confirm_title)) },
            text = {
                Column {
                    Text(text = stringResource(R.string.backup_delete_confirm_text))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    onDeleteBackup(file)
                }) {
                    Text(
                        text = stringResource(R.string.backup_delete_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }

    Column {
        Text(
            text = stringResource(id = R.string.backup),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.textPadding(),
            color = ColorAccent,
        )

        if (backupProgress.active || backupProgress.operation != null) {
            BackupStatusCard(progress = backupProgress)
        }

        ListItem(
            modifier = Modifier.clickable(enabled = !backupProgress.active) { onBackupNow() },
            headlineContent = { Text(text = stringResource(R.string.backup_now)) },
            supportingContent = { Text(text = stringResource(R.string.backup_now_description)) },
            leadingContent = {
                Icon(Icons.Outlined.Save, null, tint = MaterialTheme.colorScheme.onPrimary)
            },
        )
        ListItem(
            modifier = Modifier.clickable(enabled = !backupProgress.active) { onBackupData() },
            headlineContent = { Text(text = stringResource(R.string.save_backup_file)) },
            supportingContent = { Text(text = stringResource(R.string.save_backup_file_description)) },
            leadingContent = {
                Icon(Icons.Outlined.Save, null, tint = MaterialTheme.colorScheme.onPrimary)
            },
        )
        ListItem(
            modifier = Modifier.clickable(enabled = !backupProgress.active) { onRestoreData() },
            headlineContent = { Text(text = stringResource(R.string.restore_backup_file)) },
            supportingContent = { Text(text = stringResource(R.string.restore_backup_file_description)) },
            leadingContent = {
                Icon(
                    Icons.Outlined.SettingsBackupRestore,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            },
        )

        HorizontalDivider()
        Text(
            text = stringResource(id = R.string.automatic_backup),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.textPadding(),
            color = ColorAccent,
        )

        ListItem(
            modifier = Modifier.clickable {
                onAutomaticBackupEnabledChange(!automaticBackup.enabled.value)
            },
            headlineContent = {
                Text(text = stringResource(R.string.automatic_backup))
            },
            supportingContent = {
                Text(text = stringResource(R.string.automatic_backup_description))
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.AutoMode,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            },
            trailingContent = {
                Switch(
                    checked = automaticBackup.enabled.value,
                    onCheckedChange = onAutomaticBackupEnabledChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ColorAccent,
                        checkedBorderColor = MaterialTheme.colorScheme.onPrimary,
                        uncheckedBorderColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            },
        )
        ListItem(
            modifier = Modifier.clickable {
                onAutomaticBackupIncludeImagesChange(!automaticBackup.includeImages.value)
            },
            headlineContent = {
                Text(text = stringResource(R.string.backup_include_images))
            },
            supportingContent = {
                Text(text = stringResource(R.string.backup_include_images_description))
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.Image,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            },
            trailingContent = {
                Switch(
                    checked = automaticBackup.includeImages.value,
                    onCheckedChange = onAutomaticBackupIncludeImagesChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ColorAccent,
                        checkedBorderColor = MaterialTheme.colorScheme.onPrimary,
                        uncheckedBorderColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            },
        )
        ListItem(
            modifier = Modifier.clickable { onSelectBackupFolder() },
            headlineContent = {
                Text(text = stringResource(R.string.backup_folder))
            },
            supportingContent = {
                Column {
                    Text(
                        text = automaticBackup.folderName.value
                            .ifBlank { stringResource(R.string.no_backup_folder_selected) }
                    )
                    Text(
                        text = stringResource(R.string.backup_folder_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiary,
                    )
                }
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.Folder,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            },
        )
        ListItem(
            headlineContent = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    backupIntervals.forEach {
                        FilterChip(
                            selected = it.days == automaticBackup.intervalDays.value,
                            onClick = { onAutomaticBackupIntervalChange(it.days) },
                            label = { Text(text = stringResource(id = it.nameRes)) },
                        )
                    }
                }
            },
            leadingContent = {
                Icon(Icons.Outlined.Timer, null, tint = MaterialTheme.colorScheme.onPrimary)
            },
        )
        ListItem(
            headlineContent = {
                Text(text = stringResource(R.string.backup_retention))
            },
            supportingContent = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    backupRetentionOptions.forEach { count ->
                        FilterChip(
                            selected = count == automaticBackup.retention.value,
                            onClick = { onAutomaticBackupRetentionChange(count) },
                            label = {
                                Text(text = stringResource(R.string.backup_retention_count, count))
                            },
                        )
                    }
                }
            },
            leadingContent = {
                Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.onPrimary)
            },
        )

        HorizontalDivider()
        BackupHistorySection(
            folderSelected = automaticBackup.folderName.value.isNotBlank(),
            history = backupHistory,
            loading = backupHistoryLoading,
            onRefresh = onRefreshHistory,
            onRestore = { pendingRestore = it },
            onDelete = { pendingDelete = it },
        )
    }
}

@Composable
private fun BackupStatusCard(progress: BackupProgress) {
    val operationTitle = when (progress.operation) {
        BackupOperation.RESTORE -> stringResource(R.string.backup_restoring)
        else -> stringResource(R.string.backup_creating)
    }
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        when {
            progress.active -> Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = operationTitle,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = backupStageText(progress.stage),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiary,
                        )
                    }
                    val fraction = progress.progress
                    if (fraction != null) {
                        Text(
                            text = stringResource(
                                R.string.backup_progress_percent,
                                (fraction.coerceIn(0f, 1f) * 100f).roundToInt(),
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                val fraction = progress.progress
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = ColorAccent,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = ColorAccent,
                    )
                }
            }

            progress.success == true -> Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(16.dp),
            ) {
                Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = Success500,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (progress.operation == BackupOperation.RESTORE) {
                        stringResource(R.string.backup_restore_completed)
                    } else {
                        stringResource(R.string.backup_saved)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            progress.success == false -> Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(16.dp),
            ) {
                Icon(
                    Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.backup_operation_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    val message = progress.message
                    if (!message.isNullOrBlank()) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun backupStageText(stage: BackupStage?): String = when (stage) {
    BackupStage.PREPARING -> stringResource(R.string.backup_progress_stage_preparing)
    BackupStage.DATABASE -> stringResource(R.string.backup_progress_stage_database)
    BackupStage.PREFERENCES -> stringResource(R.string.backup_progress_stage_preferences)
    BackupStage.IMAGES -> stringResource(R.string.backup_progress_stage_images)
    BackupStage.MERGING_BOOKS -> stringResource(R.string.backup_progress_stage_merging_books)
    BackupStage.MERGING_CHAPTERS -> stringResource(R.string.backup_progress_stage_merging_chapters)
    BackupStage.MERGING_CHAPTER_TEXT -> stringResource(R.string.backup_progress_stage_merging_chapter_text)
    BackupStage.FINISHED -> stringResource(R.string.backup_progress_stage_finished)
    null -> stringResource(R.string.backup_progress_stage_preparing)
}

@Composable
private fun BackupHistorySection(
    folderSelected: Boolean,
    history: List<BackupFileInfo>,
    loading: Boolean,
    onRefresh: () -> Unit,
    onRestore: (BackupFileInfo) -> Unit,
    onDelete: (BackupFileInfo) -> Unit,
) {
    val context = LocalContext.current
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .textPadding(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.backup_history),
                    style = MaterialTheme.typography.titleMedium,
                    color = ColorAccent,
                )
                Text(
                    text = stringResource(R.string.backup_history_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiary,
                )
            }
            if (history.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.backups_in_folder_count, history.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiary,
                )
            }
            IconButton(onClick = onRefresh, enabled = !loading) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = ColorAccent,
                    )
                } else {
                    Icon(
                        Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.backup_refresh),
                        tint = ColorAccent,
                    )
                }
            }
        }

        when {
            loading && history.isEmpty() -> BoxProgress()
            !folderSelected -> ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(R.string.no_backup_folder_history_hint),
                        color = MaterialTheme.colorScheme.onTertiary,
                    )
                },
            )

            history.isEmpty() -> ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(R.string.no_backups_found),
                        color = MaterialTheme.colorScheme.onTertiary,
                    )
                },
            )

            else -> history.forEach { file ->
                val dateText = remember(file.lastModified, file.name) {
                    if (file.lastModified > 0L) {
                        SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
                            .format(Date(file.lastModified))
                    } else {
                        file.name
                    }
                }
                val sizeText = remember(file.sizeBytes) {
                    Formatter.formatShortFileSize(context, file.sizeBytes.coerceAtLeast(0L))
                }
                val typeText = stringResource(
                    if (file.isAutomatic) R.string.backup_type_automatic
                    else R.string.backup_type_manual
                )
                ListItem(
                    headlineContent = {
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = {
                        Column {
                            Text(
                                text = "$typeText · $sizeText",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    leadingContent = {
                        Icon(
                            if (file.isAutomatic) Icons.Outlined.AutoMode else Icons.Outlined.Save,
                            contentDescription = null,
                            tint = ColorAccent,
                        )
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onRestore(file) }) {
                                Icon(
                                    Icons.Outlined.SettingsBackupRestore,
                                    contentDescription = stringResource(R.string.backup_restore_action),
                                    tint = ColorAccent,
                                )
                            }
                            IconButton(onClick = { onDelete(file) }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.backup_delete_action),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun BoxProgress() {
    Row(
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            strokeWidth = 2.dp,
            color = ColorAccent,
        )
    }
}

internal val backupIntervals = listOf(
    BackupInterval(days = 1, nameRes = R.string.backup_interval_daily),
    BackupInterval(days = 7, nameRes = R.string.backup_interval_weekly),
)

internal val backupRetentionOptions = listOf(3, 5, 10)

internal data class BackupInterval(
    val days: Int,
    @StringRes val nameRes: Int,
)
