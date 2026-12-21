package my.noveldokusha.features.chapterslist

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import my.noveldoksuha.coreui.components.AnimatedTransition
import my.noveldoksuha.coreui.theme.ColorNotice
import my.noveldoksuha.coreui.theme.InternalTheme
import my.noveldoksuha.coreui.theme.PreviewThemes
import my.noveldoksuha.coreui.theme.colorApp
import my.noveldoksuha.data.DownloadStatus
import my.noveldokusha.chapterslist.R
import my.noveldokusha.feature.local_database.ChapterWithContext
import my.noveldokusha.feature.local_database.tables.Chapter

@OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationApi::class)
@Composable
internal fun ChaptersScreenChapterItem(
    chapterWithContext: ChapterWithContext,
    selected: Boolean,
    isLocalSource: Boolean,
    modifier: Modifier = Modifier,
    downloadState: ChapterDownloadUi? = null,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    onDownload: () -> Unit
) {
    val chapter = chapterWithContext.chapter
    ListItem(
        headlineContent = {
            Text(
                text = chapter.title,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        supportingContent = {
            Column {
                if (downloadState != null) {
                    val statusText = when (downloadState.status) {
                        DownloadStatus.DOWNLOADING -> stringResource(
                            id = R.string.downloading_percent,
                            (downloadState.progress.coerceIn(0f, 1f) * 100f).roundToInt()
                        )
                        DownloadStatus.QUEUED -> stringResource(id = R.string.download_queued)
                        DownloadStatus.FAILED -> stringResource(id = R.string.download_failed)
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (downloadState.status == DownloadStatus.FAILED)
                            MaterialTheme.colorScheme.error else ColorNotice
                    )
                }
                AnimatedTransition(
                    targetState = chapterWithContext.lastReadChapter to chapter.read,
                    transitionSpec = { fadeIn() togetherWith fadeOut(tween(delayMillis = 150)) }
                ) { (lastReadPosition, read) ->
                    when {
                        lastReadPosition -> Text(
                            stringResource(id = R.string.last_read),
                            color = ColorNotice,
                            fontWeight = FontWeight.Bold
                        )
                        read -> Text(stringResource(id = R.string.read))
                        else -> Text("")
                    }
                }
            }
        },
        trailingContent = if (isLocalSource) null else {
            {
                AnimatedTransition(
                    targetState = chapterWithContext.downloaded,
                    transitionSpec = { fadeIn() togetherWith fadeOut() }
                ) { downloaded ->
                    val state = downloadState
                    when {
                        state?.status == DownloadStatus.DOWNLOADING -> Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(40.dp)
                        ) {
                            if (state.progress > 0f) {
                                CircularProgressIndicator(
                                    progress = { state.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                        state?.status == DownloadStatus.QUEUED -> Icon(
                            Icons.Outlined.Schedule,
                            contentDescription = stringResource(id = R.string.download_queued),
                            tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f)
                        )
                        state?.status == DownloadStatus.FAILED -> IconButton(onClick = onDownload) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = stringResource(id = R.string.retry_download),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> IconButton(
                            onClick = onDownload,
                            enabled = !downloaded
                        ) {
                            Icon(
                                if (downloaded) Icons.Filled.CloudDownload
                                else Icons.Outlined.CloudDownload,
                                contentDescription = stringResource(
                                    if (downloaded) R.string.downloaded_chapters_title
                                    else R.string.download_chapter
                                )
                            )
                        }
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(
            supportingColor = MaterialTheme.colorScheme.onTertiary,
            containerColor = when {
                selected -> MaterialTheme.colorApp.tintedSelectedSurface
                chapterWithContext.lastReadChapter -> MaterialTheme.colorApp.tintedSurface
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        modifier = modifier
            .animateContentSize()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
    )
}


@PreviewThemes
@Composable
private fun PreviewView(
    @PreviewParameter(PreviewProvider::class) previewProviderState: PreviewProviderState
) {
    InternalTheme {
        ChaptersScreenChapterItem(
            chapterWithContext = previewProviderState.chapterWithContext,
            selected = previewProviderState.selected,
            isLocalSource = false,
            onLongClick = {},
            onClick = {},
            onDownload = {}
        )
    }
}


private data class PreviewProviderState(
    val chapterWithContext: ChapterWithContext,
    val selected: Boolean
)

private class PreviewProvider : PreviewParameterProvider<PreviewProviderState> {
    override val values = sequenceOf(
        PreviewProviderState(
            chapterWithContext = ChapterWithContext(
                chapter = Chapter(
                    title = "Title of the chapter",
                    url = "url",
                    bookUrl = "bookUrl",
                    lastReadOffset = 0,
                    lastReadPosition = 0,
                    position = 0,
                    read = false
                ),
                downloaded = false,
                lastReadChapter = false
            ),
            selected = false
        ),
        PreviewProviderState(
            chapterWithContext = ChapterWithContext(
                chapter = Chapter(
                    title = "Title of the chapter, Title of the chapter, Title of the chapter, Title of the chapter, Title of the chapter,Title of the chapter ,Title of the chapter",
                    url = "url",
                    bookUrl = "bookUrl",
                    lastReadOffset = 0,
                    lastReadPosition = 0,
                    position = 0,
                    read = true
                ),
                downloaded = true,
                lastReadChapter = false
            ),
            selected = false
        ),
        PreviewProviderState(
            chapterWithContext = ChapterWithContext(
                chapter = Chapter(
                    title = "Title of the chapter",
                    url = "url",
                    bookUrl = "bookUrl",
                    lastReadOffset = 0,
                    lastReadPosition = 0,
                    position = 0,
                    read = false
                ),
                downloaded = true,
                lastReadChapter = true
            ),
            selected = true
        )
    )
}









