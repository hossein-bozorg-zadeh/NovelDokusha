package my.noveldokusha.features.reader.ui.settingDialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.roundToInt
import my.noveldoksuha.coreui.components.MySlider
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldoksuha.coreui.theme.Themes
import my.noveldokusha.features.reader.tools.FontsLoader
import my.noveldokusha.features.reader.ui.ReaderScreenState
import my.noveldokusha.reader.R

private fun snapTextSize(value: Float): Float =
    ((value * 2f).roundToInt() / 2f).coerceIn(8f, 32f)

private fun formatTextSize(value: Float): String =
    if (value % 1f == 0f) "%.0f".format(value) else "%.1f".format(value)

private fun snapLineSpacing(value: Float): Float =
    ((value * 10f).roundToInt() / 10f).coerceIn(1f, 2f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StyleSettingDialog(
    state: ReaderScreenState.Settings.StyleSettingsData,
    onTextSizeChange: (Float) -> Unit,
    onLineSpacingChange: (Float) -> Unit,
    onTextFontChange: (String) -> Unit,
    onFollowSystemChange: (Boolean) -> Unit,
    onThemeChange: (Themes) -> Unit,
) {
    ElevatedCard(
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 12.dp)
    ) {
        Column(Modifier.padding(vertical = 4.dp)) {
            // Text size
            var currentTextSize by rememberSaveable {
                mutableFloatStateOf(snapTextSize(state.textSize.value))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.text_size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        val newValue = snapTextSize(currentTextSize - 0.5f)
                        currentTextSize = newValue
                        onTextSizeChange(newValue)
                    },
                    enabled = currentTextSize > 8f,
                ) {
                    Icon(
                        Icons.Filled.Remove,
                        stringResource(R.string.reader_decrease_text_size)
                    )
                }
                Text(
                    text = formatTextSize(currentTextSize),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 40.dp),
                )
                IconButton(
                    onClick = {
                        val newValue = snapTextSize(currentTextSize + 0.5f)
                        currentTextSize = newValue
                        onTextSizeChange(newValue)
                    },
                    enabled = currentTextSize < 32f,
                ) {
                    Icon(
                        Icons.Filled.Add,
                        stringResource(R.string.reader_increase_text_size)
                    )
                }
            }
            MySlider(
                value = currentTextSize,
                valueRange = 8f..32f,
                onValueChange = { currentTextSize = snapTextSize(it) },
                onValueChangeFinished = { onTextSizeChange(currentTextSize) },
                text = formatTextSize(currentTextSize),
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
            )

            HorizontalDivider(Modifier.padding(horizontal = 16.dp))

            // Line spacing
            var currentLineSpacing by rememberSaveable {
                mutableFloatStateOf(snapLineSpacing(state.lineSpacing.value))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.reader_line_spacing),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "%.1f".format(currentLineSpacing),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            MySlider(
                value = currentLineSpacing,
                valueRange = 1f..2f,
                onValueChange = {
                    val snapped = snapLineSpacing(it)
                    currentLineSpacing = snapped
                    onLineSpacingChange(snapped)
                },
                text = "%.1f".format(currentLineSpacing),
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
            )

            HorizontalDivider(Modifier.padding(horizontal = 16.dp))

            // Text font
            Box {
                var showFontsDropdown by rememberSaveable { mutableStateOf(false) }
                val fontLoader = remember { FontsLoader() }
                var rowSize by remember { mutableStateOf(Size.Zero) }
                ListItem(
                    modifier = Modifier
                        .clickable { showFontsDropdown = !showFontsDropdown }
                        .onGloballyPositioned { rowSize = it.size.toSize() },
                    headlineContent = {
                        Text(text = stringResource(R.string.reader_font))
                    },
                    supportingContent = {
                        Text(
                            text = state.textFont.value,
                            fontFamily = fontLoader.getFontFamily(state.textFont.value),
                        )
                    },
                    leadingContent = {
                        Icon(
                            Icons.Filled.TextFields,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingContent = {
                        Icon(
                            Icons.Outlined.ChevronRight,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    colors = ListItemDefaults.colors(
                        leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        trailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                DropdownMenu(
                    expanded = showFontsDropdown,
                    onDismissRequest = { showFontsDropdown = false },
                    offset = DpOffset(0.dp, 10.dp),
                    modifier = Modifier
                        .heightIn(max = 300.dp)
                        .width(with(LocalDensity.current) { rowSize.width.toDp() })
                ) {
                    FontsLoader.availableFonts.forEach { item ->
                        val selected = item == state.textFont.value
                        DropdownMenuItem(
                            onClick = {
                                onTextFontChange(item)
                                showFontsDropdown = false
                            },
                            trailingIcon = {
                                if (selected) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = ColorAccent,
                                    )
                                }
                            },
                            text = {
                                Text(
                                    text = item,
                                    fontFamily = fontLoader.getFontFamily(item),
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        )
                    }
                }
            }

            HorizontalDivider(Modifier.padding(horizontal = 16.dp))

            // Follow system theme
            ListItem(
                modifier = Modifier
                    .clickable { onFollowSystemChange(!state.followSystem.value) },
                headlineContent = {
                    Text(text = stringResource(id = R.string.follow_system))
                },
                leadingContent = {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingContent = {
                    Switch(
                        checked = state.followSystem.value,
                        onCheckedChange = onFollowSystemChange,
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
            // Themes
            val followSystem = state.followSystem.value
            ListItem(
                headlineContent = {
                    Column(Modifier.fillMaxWidth()) {
                        FlowRow(
                            modifier = Modifier
                                .padding(vertical = 4.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Themes.entries.forEach {
                                val selected = !followSystem && it == state.currentTheme.value
                                FilterChip(
                                    selected = selected,
                                    onClick = { onThemeChange(it) },
                                    enabled = !followSystem,
                                    label = { Text(text = stringResource(id = it.nameId)) },
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(FilterChipDefaults.IconSize)
                                            )
                                        }
                                    } else null,
                                )
                            }
                        }
                        if (followSystem) {
                            Text(
                                text = stringResource(R.string.reader_follow_system_theme_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                leadingContent = {
                    Icon(
                        Icons.Outlined.ColorLens,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                colors = ListItemDefaults.colors(
                    leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
            )
        }
    }
}
