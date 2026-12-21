package my.noveldokusha.libraryexplorer

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import my.noveldoksuha.coreui.components.BookImageButtonView
import my.noveldoksuha.coreui.modifiers.bounceOnPressed
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldoksuha.coreui.theme.ImageBorderShape
import my.noveldokusha.core.isLocalUri
import my.noveldokusha.core.rememberResolvedBookImagePath
import my.noveldokusha.feature.local_database.BookWithContext

@Composable
internal fun LibraryPageBody(
    list: List<BookWithContext>,
    totalCount: Int,
    searchQuery: String,
    hasActiveFilters: Boolean,
    onClearAll: () -> Unit,
    onClick: (BookWithContext) -> Unit,
    onLongClick: (BookWithContext) -> Unit,
) {
    val isFiltered = searchQuery.isNotBlank() || hasActiveFilters
    Column(Modifier.fillMaxWidth()) {
        if (isFiltered) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = if (searchQuery.isNotBlank()) {
                        stringResource(R.string.library_result_count, list.size, totalCount)
                    } else {
                        stringResource(R.string.filters_active)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onClearAll) {
                    Text(stringResource(R.string.clear_filters))
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp, start = 4.dp, end = 4.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (list.isEmpty()) {
                item(
                    key = "empty_state",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 48.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.AutoMirrored.Filled.LibraryBooks,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(
                                    if (isFiltered) R.string.library_no_matches_title
                                    else R.string.library_empty_title
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    if (isFiltered) R.string.library_no_matches_message
                                    else R.string.library_empty_message
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            if (isFiltered) {
                                Spacer(Modifier.height(8.dp))
                                TextButton(onClick = onClearAll) {
                                    Text(stringResource(R.string.clear_filters))
                                }
                            }
                        }
                    }
                }
            } else {
                items(
                    items = list,
                    key = { it.book.url }
                ) {
                    val interactionSource = remember { MutableInteractionSource() }
                    Column {
                        Box {
                            BookImageButtonView(
                                title = it.book.title,
                                coverImageModel = rememberResolvedBookImagePath(
                                    bookUrl = it.book.url,
                                    imagePath = it.book.coverImageUrl
                                ),
                                onClick = { onClick(it) },
                                onLongClick = { onLongClick(it) },
                                interactionSource = interactionSource,
                                modifier = Modifier.bounceOnPressed(interactionSource)
                            )
                            val notReadCount = (it.chaptersCount - it.chaptersReadCount).coerceAtLeast(0)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = notReadCount > 0,
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                Text(
                                    text = notReadCount.toString(),
                                    color = Color.White,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .background(ColorAccent, ImageBorderShape)
                                        .padding(4.dp)
                                )
                            }

                            if (it.book.url.isLocalUri) Text(
                                text = stringResource(R.string.local),
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .background(ColorAccent, ImageBorderShape)
                                    .padding(4.dp)
                            )
                        }
                        if (it.chaptersCount > 0) {
                            val progress = (it.chaptersReadCount.toFloat() / it.chaptersCount.toFloat())
                                .coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progress },
                                color = ColorAccent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp)
                                    .height(3.dp),
                            )
                            Text(
                                text = stringResource(
                                    R.string.library_chapters_progress,
                                    it.chaptersReadCount,
                                    it.chaptersCount
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
