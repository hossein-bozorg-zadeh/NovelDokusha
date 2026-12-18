package my.noveldokusha.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldoksuha.coreui.theme.textPadding
import my.noveldokusha.settings.R
import my.noveldokusha.settings.SettingsScreenState

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsBackup(
    automaticBackup: SettingsScreenState.AutomaticBackup,
    onBackupData: () -> Unit = {},
    onRestoreData: () -> Unit = {},
    onBackupNow: () -> Unit = {},
    onAutomaticBackupEnabledChange: (Boolean) -> Unit = {},
    onAutomaticBackupIntervalChange: (Int) -> Unit = {},
    onAutomaticBackupIncludeImagesChange: (Boolean) -> Unit = {},
    onAutomaticBackupRetentionChange: (Int) -> Unit = {},
    onSelectBackupFolder: () -> Unit = {},
) {
    Column {
        Text(
            text = stringResource(id = R.string.backup),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.textPadding(),
            color = ColorAccent
        )
        ListItem(
            headlineContent = {
                Text(text = stringResource(R.string.backup_data))
            },
            supportingContent = {
                Text(text = stringResource(id = R.string.opens_the_file_explorer_to_select_the_backup_saving_location))
            },
            leadingContent = {
                Icon(Icons.Outlined.Save, null, tint = MaterialTheme.colorScheme.onPrimary)
            },
            modifier = Modifier.clickable { onBackupData() }
        )
        ListItem(
            headlineContent = {
                Text(text = stringResource(R.string.restore_data))
            },
            supportingContent = {
                Text(text = stringResource(id = R.string.opens_the_file_explorer_to_select_the_backup_file))
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.SettingsBackupRestore,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            },
            modifier = Modifier.clickable { onRestoreData() }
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
                    tint = MaterialTheme.colorScheme.onPrimary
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
                    )
                )
            }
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
                    tint = MaterialTheme.colorScheme.onPrimary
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
                    )
                )
            }
        )
        ListItem(
            modifier = Modifier.clickable { onSelectBackupFolder() },
            headlineContent = {
                Text(text = stringResource(R.string.backup_folder))
            },
            supportingContent = {
                Text(
                    text = automaticBackup.folderName.value
                        .ifBlank { stringResource(R.string.no_backup_folder_selected) }
                )
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.Folder,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        )
        ListItem(
            modifier = Modifier.clickable { onBackupNow() },
            headlineContent = {
                Text(text = stringResource(R.string.backup_now))
            },
            supportingContent = {
                Text(text = stringResource(R.string.backup_now_description))
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.Save,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        )
        ListItem(
            headlineContent = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    backupIntervals.forEach {
                        FilterChip(
                            selected = it.days == automaticBackup.intervalDays.value,
                            onClick = { onAutomaticBackupIntervalChange(it.days) },
                            label = { Text(text = stringResource(id = it.nameRes)) }
                        )
                    }
                }
            },
            leadingContent = {
                Icon(Icons.Outlined.Timer, null, tint = MaterialTheme.colorScheme.onPrimary)
            }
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
                            }
                        )
                    }
                }
            },
            leadingContent = {
                Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.onPrimary)
            }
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
