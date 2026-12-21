package my.noveldokusha.features.chapterslist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldokusha.chapterslist.R
import my.noveldokusha.core.appPreferences.TernaryState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ChaptersBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    state: ChaptersScreenState,
) {
    if (!visible) return

    val isFiltered = state.chapterFilter.value != ChapterFilter.ALL ||
        state.searchQuery.value.isNotBlank()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .padding(top = 8.dp, bottom = 48.dp)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(id = R.string.filter),
                    modifier = Modifier
                        .padding(8.dp)
                        .weight(1f),
                    color = ColorAccent,
                    style = MaterialTheme.typography.titleMedium
                )
                if (isFiltered) {
                    TextButton(onClick = {
                        state.chapterFilter.value = ChapterFilter.ALL
                        state.searchQuery.value = ""
                    }) {
                        Text(stringResource(R.string.reset_filters))
                    }
                }
            }

            Text(
                text = stringResource(R.string.library_show),
                modifier = Modifier
                    .padding(8.dp)
                    .padding(horizontal = 8.dp),
                color = ColorAccent,
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ChapterFilter.entries.forEach { filter ->
                    val label = when (filter) {
                        ChapterFilter.ALL -> R.string.chapters_filter_all
                        ChapterFilter.UNREAD -> R.string.chapters_filter_unread
                        ChapterFilter.READ -> R.string.chapters_filter_read
                        ChapterFilter.DOWNLOADED -> R.string.chapters_filter_downloaded
                    }
                    FilterChip(
                        selected = state.chapterFilter.value == filter,
                        onClick = { state.chapterFilter.value = filter },
                        label = { Text(stringResource(label)) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = stringResource(id = R.string.sort),
                modifier = Modifier
                    .padding(8.dp)
                    .padding(horizontal = 8.dp),
                color = ColorAccent,
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilterChip(
                    selected = state.settingChapterSort.value == TernaryState.Active,
                    onClick = { state.settingChapterSort.value = TernaryState.Active },
                    label = { Text(stringResource(R.string.chapters_sort_ascending)) },
                )
                FilterChip(
                    selected = state.settingChapterSort.value == TernaryState.Inverse,
                    onClick = { state.settingChapterSort.value = TernaryState.Inverse },
                    label = { Text(stringResource(R.string.chapters_sort_descending)) },
                )
            }
        }
    }
}
