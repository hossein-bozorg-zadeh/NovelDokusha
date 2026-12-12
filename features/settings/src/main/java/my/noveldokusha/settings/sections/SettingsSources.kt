package my.noveldokusha.settings.sections

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldoksuha.coreui.theme.textPadding
import my.noveldokusha.settings.R

@Composable
internal fun SettingsSources(
    onCheckSources: () -> Unit,
) {
    Column {
        Text(
            text = stringResource(id = R.string.settings_sources),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.textPadding(),
            color = ColorAccent
        )
        ListItem(
            headlineContent = {
                Text(text = stringResource(R.string.source_health_check))
            },
            supportingContent = {
                Text(text = stringResource(R.string.source_health_check_desc))
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.FactCheck,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            },
            modifier = Modifier.clickable { onCheckSources() }
        )
    }
}
