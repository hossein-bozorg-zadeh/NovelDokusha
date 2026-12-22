package my.noveldoksuha.coreui.components

import android.os.Parcelable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.parcelize.Parcelize
import my.noveldoksuha.coreui.R
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldoksuha.coreui.theme.ImageBorderShape
import my.noveldoksuha.coreui.theme.colorApp
import my.noveldokusha.core.rememberResolvedBookImagePath
import my.noveldokusha.feature.local_database.tables.Book


sealed interface BookSettingsDialogState : Parcelable {
    @Parcelize
    data object Hide : BookSettingsDialogState

    @Parcelize
    data class Show(
        val book: Book,
        val chaptersReadCount: Int = 0,
        val chaptersCount: Int = 0,
    ) : BookSettingsDialogState
}

@Composable
fun BookSettingsDialog(
    book: Book,
    chaptersReadCount: Int,
    chaptersCount: Int,
    onDismiss: () -> Unit,
    onToggleCompleted: () -> Unit,
    onOpenBook: () -> Unit,
    onFindOtherSources: () -> Unit,
    onRemoveFromLibrary: () -> Unit,
) {
    var confirmRemove by remember { mutableStateOf(false) }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.remove_book_confirm_title)) },
            text = { Text(stringResource(R.string.remove_book_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    onRemoveFromLibrary()
                }) {
                    Text(
                        text = stringResource(R.string.remove),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            ImageView(
                imageModel = rememberResolvedBookImagePath(
                    bookUrl = book.url,
                    imagePath = book.coverImageUrl
                ),
                error = R.drawable.default_book_cover,
                modifier = Modifier
                    .width(96.dp)
                    .aspectRatio(1 / 1.45f)
                    .clip(ImageBorderShape)
            )
        },
        title = {
            Text(text = book.title)
        },
        confirmButton = {},
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (chaptersCount > 0) {
                    Text(
                        text = stringResource(
                            R.string.reading_progress_chapters,
                            chaptersReadCount,
                            chaptersCount
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = {
                            (chaptersReadCount.toFloat() / chaptersCount.toFloat())
                                .coerceIn(0f, 1f)
                        },
                        color = ColorAccent,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onToggleCompleted)
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Checkbox(
                        checked = book.completed,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorApp.checkboxPositive,
                            checkmarkColor = MaterialTheme.colorScheme.inverseOnSurface
                        )
                    )
                    Text(
                        text = stringResource(R.string.completed),
                    )
                }
                HorizontalDivider()
                BookActionRow(
                    icon = Icons.AutoMirrored.Filled.LibraryBooks,
                    text = stringResource(R.string.open_book),
                    onClick = onOpenBook,
                )
                HorizontalDivider()
                BookActionRow(
                    icon = Icons.Outlined.Extension,
                    text = stringResource(R.string.library_find_other_source),
                    onClick = onFindOtherSources,
                )
                HorizontalDivider()
                BookActionRow(
                    icon = Icons.Outlined.Delete,
                    text = stringResource(R.string.remove_from_library),
                    onClick = { confirmRemove = true },
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    )
}

@Composable
private fun BookActionRow(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.width(24.dp),
        )
        Text(text = text)
    }
}
