package my.noveldokusha.features.reader.ui.settingDialogs

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldokusha.reader.R

@Composable
internal fun MoreSettingDialog(
    allowTextSelection: Boolean,
    onAllowTextSelectionChange: (Boolean) -> Unit,
    keepScreenOn: Boolean,
    onKeepScreenOn: (Boolean) -> Unit,
    fullScreen: Boolean,
    onFullScreen: (Boolean) -> Unit,
) {
    ElevatedCard(
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 12.dp)
    ) {
        // Allow text selection
        MoreSettingRow(
            title = stringResource(id = R.string.allow_text_selection),
            description = stringResource(R.string.reader_text_selection_description),
            checked = allowTextSelection,
            onCheckedChange = onAllowTextSelectionChange,
            icon = Icons.Outlined.TouchApp,
        )
        // Keep screen on
        MoreSettingRow(
            title = stringResource(R.string.keep_screen_on),
            description = stringResource(R.string.reader_keep_screen_on_description),
            checked = keepScreenOn,
            onCheckedChange = onKeepScreenOn,
            icon = Icons.Outlined.LightMode,
        )
        // Full screen
        MoreSettingRow(
            title = stringResource(R.string.features_reader_full_screen),
            description = stringResource(R.string.reader_full_screen_description),
            checked = fullScreen,
            onCheckedChange = onFullScreen,
            icon = Icons.Outlined.Fullscreen,
        )
    }
}

@Composable
private fun MoreSettingRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    ListItem(
        modifier = Modifier
            .clickable { onCheckedChange(!checked) },
        headlineContent = {
            Text(text = title)
        },
        supportingContent = {
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        leadingContent = {
            Icon(
                icon,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ColorAccent,
                    checkedBorderColor = MaterialTheme.colorScheme.onPrimary,
                    uncheckedBorderColor = MaterialTheme.colorScheme.onPrimary,
                )
            )
        },
        colors = ListItemDefaults.colors(
            leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
    )
}
