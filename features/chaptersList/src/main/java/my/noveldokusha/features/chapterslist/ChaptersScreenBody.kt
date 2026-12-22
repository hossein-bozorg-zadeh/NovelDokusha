package my.noveldokusha.features.chapterslist

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import my.noveldoksuha.coreui.components.ErrorView
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldokusha.chapterslist.R
import my.noveldokusha.feature.local_database.ChapterWithContext

@OptIn(ExperimentalMaterialApi::class)
@Composable
internal fun ChaptersScreenBody(
    state: ChaptersScreenState,
    lazyListState: LazyListState,
    innerPadding: PaddingValues,
    onChapterClick: (chapter: ChapterWithContext) -> Unit,
    onChapterLongClick: (chapter: ChapterWithContext) -> Unit,
    onChapterDownload: (chapter: ChapterWithContext) -> Unit,
    onPullRefresh: () -> Unit,
    onCoverLongClick: () -> Unit,
    onGlobalSearchClick: (input: String) -> Unit,
    onFindOtherSource: () -> Unit,
) {
    var isRefreshingDelayed by remember { mutableStateOf(state.isRefreshing.value) }
    LaunchedEffect(Unit) {
        snapshotFlow { state.isRefreshing.value }
            .distinctUntilChanged()
            .collectLatest {
                if (it) delay(200)
                isRefreshingDelayed = it
            }
    }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshingDelayed,
        onRefresh = onPullRefresh,
    )

    val filteredChapters by remember {
        derivedStateOf {
            filterChapters(
                chapters = state.chapters,
                query = state.searchQuery.value,
                filter = state.chapterFilter.value
            )
        }
    }
    val isFiltered = state.searchQuery.value.isNotBlank() ||
        state.chapterFilter.value != ChapterFilter.ALL
    val totalChapters = state.chapters.size
    val readChapters = state.chapters.count { it.chapter.read }

    LaunchedEffect(state.chapterFilter.value) {
        lazyListState.scrollToItem(0)
    }

    val refreshModifier = if (state.isRefreshable.value) {
        Modifier.pullRefresh(state = pullRefreshState)
    } else {
        Modifier
    }

    Box(refreshModifier) {
        LazyColumn(
            state = lazyListState,
            contentPadding = PaddingValues(bottom = 160.dp),
        ) {
            item(
                key = "header",
                contentType = { 0 },
            ) {
                ChaptersScreenHeader(
                    bookState = state.book.value,
                    sourceCatalogName = stringResource(
                        id = state.sourceCatalogNameStrRes.value ?: R.string.invalid_source
                    ),
                    numberOfChapters = totalChapters,
                    numberOfChaptersRead = readChapters,
                    paddingValues = innerPadding,
                    modifier = Modifier.padding(bottom = 12.dp),
                    onCoverLongClick = onCoverLongClick,
                    onGlobalSearchClick = onGlobalSearchClick,
                )
            }

            if (state.isRefreshing.value) item(
                key = "refreshing",
                contentType = { 2 },
            ) {
                LinearProgressIndicator(
                    color = ColorAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            if (isFiltered && totalChapters > 0) item(
                key = "filter_summary",
                contentType = { 2 },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                ) {
                    Text(
                        text = stringResource(
                            R.string.chapters_result_count,
                            filteredChapters.size,
                            totalChapters
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        state.searchQuery.value = ""
                        state.chapterFilter.value = ChapterFilter.ALL
                    }) {
                        Text(stringResource(R.string.clear_filters))
                    }
                }
            }

            if (totalChapters == 0 && !state.isRefreshing.value) item(
                key = "empty",
                contentType = { 2 },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 32.dp),
                ) {
                    Text(
                        text = stringResource(R.string.chapters_empty),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.chapters_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            if (totalChapters > 0 && filteredChapters.isEmpty()) item(
                key = "no_matches",
                contentType = { 2 },
            ) {
                Text(
                    text = stringResource(R.string.chapters_no_matches),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 32.dp),
                )
            }

            items(
                items = filteredChapters,
                key = { "_" + it.chapter.url },
                contentType = { 1 }
            ) {
                ChaptersScreenChapterItem(
                    chapterWithContext = it,
                    selected = state.selectedChaptersUrl.containsKey(it.chapter.url),
                    downloadState = state.activeDownloads[it.chapter.url],
                    isLocalSource = state.isLocalSource.value,
                    onClick = { onChapterClick(it) },
                    onLongClick = { onChapterLongClick(it) },
                    onDownload = { onChapterDownload(it) }
                )
            }

            if (state.error.value.isNotBlank()) item(
                key = "error",
                contentType = { 2 }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ErrorView(error = state.error.value)
                    if (!state.isLocalSource.value) {
                        TextButton(onClick = onFindOtherSource) {
                            Text(stringResource(R.string.chapters_find_other_source))
                        }
                    }
                }
            }
        }
        PullRefreshIndicator(
            refreshing = isRefreshingDelayed,
            state = pullRefreshState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(innerPadding)
        )
    }
}
