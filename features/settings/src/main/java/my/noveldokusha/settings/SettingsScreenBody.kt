package my.noveldokusha.settings

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DoubleArrow
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldoksuha.coreui.theme.textPadding
import my.noveldokusha.settings.sections.backupIntervals
import my.noveldokusha.settings.sections.libraryUpdateTimes

private data class SettingsCategory(
    val key: String,
    val title: String,
    val description: String,
    val summary: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
internal fun SettingsScreenBody(
    state: SettingsScreenState,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onOpenPage: (SettingsPage) -> Unit,
    onCheckSources: () -> Unit,
    onOpenExtensions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val themeSummary = if (state.followsSystemTheme.value) {
        stringResource(R.string.settings_summary_theme_follow_system)
    } else {
        stringResource(state.currentTheme.value.nameId)
    }
    val downloadsSummary = if (state.activeDownloadCount.value > 0) {
        stringResource(
            R.string.settings_summary_downloads_active,
            state.activeDownloadCount.value,
            state.downloadConcurrency.value,
        )
    } else {
        stringResource(
            R.string.settings_summary_downloads,
            state.downloadConcurrency.value,
            state.downloadedCount.value,
        )
    }
    val libraryIntervalRes = libraryUpdateTimes
        .firstOrNull { it.intervalHours == state.libraryAutoUpdate.autoUpdateIntervalHours.value }
        ?.nameRes ?: R.string.library_update_interval_1_day
    val librarySummary = if (state.libraryAutoUpdate.autoUpdateEnabled.value) {
        stringResource(
            R.string.settings_summary_library_interval,
            stringResource(libraryIntervalRes),
        )
    } else {
        stringResource(R.string.settings_summary_library_off)
    }
    val backupIntervalRes = backupIntervals
        .firstOrNull { it.days == state.automaticBackup.intervalDays.value }
        ?.nameRes ?: R.string.backup_interval_weekly
    val backupSummary = if (state.automaticBackup.enabled.value) {
        stringResource(
            R.string.settings_summary_backup_auto,
            stringResource(backupIntervalRes),
        )
    } else {
        stringResource(R.string.settings_summary_backup_off)
    }
    val downloadedSize = Formatter.formatShortFileSize(
        context,
        state.downloadedBytes.value.coerceAtLeast(0L),
    )

    val mainCategories = listOf(
        SettingsCategory(
            key = "appearance",
            title = stringResource(R.string.settings_appearance),
            description = stringResource(R.string.settings_appearance_desc),
            summary = themeSummary,
            icon = Icons.Outlined.Palette,
            onClick = { onOpenPage(SettingsPage.APPEARANCE) },
        ),
        SettingsCategory(
            key = "downloads",
            title = stringResource(R.string.settings_downloads),
            description = stringResource(R.string.settings_downloads_desc),
            summary = downloadsSummary,
            icon = Icons.Outlined.CloudDownload,
            onClick = { onOpenPage(SettingsPage.DOWNLOADS) },
        ),
        SettingsCategory(
            key = "library",
            title = stringResource(R.string.settings_library),
            description = stringResource(R.string.settings_library_desc),
            summary = librarySummary,
            icon = Icons.Outlined.AutoMode,
            onClick = { onOpenPage(SettingsPage.LIBRARY) },
        ),
        SettingsCategory(
            key = "backup",
            title = stringResource(R.string.settings_backup),
            description = stringResource(R.string.settings_backup_desc),
            summary = backupSummary,
            icon = Icons.Outlined.SettingsBackupRestore,
            onClick = { onOpenPage(SettingsPage.BACKUP) },
        ),
    )

    val contentCategories = buildList {
        add(
            SettingsCategory(
                key = "data",
                title = stringResource(R.string.data),
                description = stringResource(R.string.settings_data_desc),
                summary = stringResource(
                    R.string.settings_summary_data,
                    state.databaseSize.value.ifBlank { "—" },
                    state.imageFolderSize.value.ifBlank { "—" },
                ),
                icon = Icons.Outlined.Storage,
                onClick = { onOpenPage(SettingsPage.DATA) },
            )
        )
        if (state.isTranslationSettingsVisible.value) {
            add(
                SettingsCategory(
                    key = "translation",
                    title = stringResource(R.string.settings_title_translation_models),
                    description = stringResource(R.string.settings_translation_desc),
                    summary = stringResource(R.string.settings_summary_translation),
                    icon = Icons.Outlined.Translate,
                    onClick = { onOpenPage(SettingsPage.TRANSLATION) },
                )
            )
        }
        add(
            SettingsCategory(
                key = "sources",
                title = stringResource(R.string.settings_sources),
                description = stringResource(R.string.settings_sources_desc),
                summary = stringResource(R.string.settings_summary_sources),
                icon = Icons.AutoMirrored.Outlined.FactCheck,
                onClick = onCheckSources,
            )
        )
        add(
            SettingsCategory(
                key = "extensions",
                title = stringResource(R.string.extension_catalogs_settings_title),
                description = stringResource(R.string.extension_catalogs_settings_desc),
                summary = stringResource(R.string.extension_catalogs_miyomi_note),
                icon = Icons.Outlined.Extension,
                onClick = onOpenExtensions,
            )
        )
    }

    val aboutCategories = listOf(
        SettingsCategory(
            key = "updates",
            title = stringResource(R.string.settings_updates),
            description = stringResource(R.string.settings_updates_desc),
            summary = stringResource(
                R.string.settings_summary_updates,
                state.updateAppSetting.currentAppVersion,
            ),
            icon = Icons.Outlined.DoubleArrow,
            onClick = { onOpenPage(SettingsPage.UPDATES) },
        ),
    )

    val query = searchQuery.trim()
    fun List<SettingsCategory>.filtered(): List<SettingsCategory> {
        if (query.isEmpty()) return this
        return filter { category ->
            category.title.contains(query, ignoreCase = true) ||
                category.description.contains(query, ignoreCase = true) ||
                category.summary.contains(query, ignoreCase = true) ||
                category.key.contains(query, ignoreCase = true)
        }
    }

    val filteredMain = mainCategories.filtered()
    val filteredContent = contentCategories.filtered()
    val filteredAbout = aboutCategories.filtered()
    val hasResults = filteredMain.isNotEmpty() ||
        filteredContent.isNotEmpty() ||
        filteredAbout.isNotEmpty()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item(key = "search") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = MaterialTheme.shapes.large,
                placeholder = {
                    Text(
                        text = stringResource(R.string.settings_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiary,
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiary,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.settings_clear_search),
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ColorAccent,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    cursorColor = ColorAccent,
                ),
            )
        }

        if (!hasResults) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.settings_no_results),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .textPadding()
                        .padding(vertical = 24.dp),
                )
            }
        }

        if (filteredMain.isNotEmpty()) {
            item(key = "group_main") {
                SettingsCategoryCard(categories = filteredMain)
            }
        }
        if (filteredContent.isNotEmpty()) {
            item(key = "group_content") {
                SettingsCategoryCard(categories = filteredContent)
            }
        }
        if (filteredAbout.isNotEmpty()) {
            item(key = "group_about") {
                SettingsCategoryCard(categories = filteredAbout)
            }
        }
    }
}

@Composable
private fun SettingsCategoryCard(
    categories: List<SettingsCategory>,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column {
            categories.forEachIndexed { index, category ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                ListItem(
                    headlineContent = {
                        Text(
                            text = category.title,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    },
                    supportingContent = {
                        Column {
                            Text(
                                text = category.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiary,
                            )
                            Text(
                                text = category.summary,
                                style = MaterialTheme.typography.labelMedium,
                                color = ColorAccent,
                            )
                        }
                    },
                    leadingContent = {
                        Icon(
                            imageVector = category.icon,
                            contentDescription = null,
                            tint = ColorAccent,
                        )
                    },
                    trailingContent = {
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiary,
                        )
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = Color.Transparent,
                        supportingColor = MaterialTheme.colorScheme.onTertiary,
                    ),
                    modifier = Modifier.clickable { category.onClick() },
                )
            }
        }
    }
}
