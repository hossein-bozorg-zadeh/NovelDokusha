package my.noveldokusha.libraryexplorer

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
import androidx.lifecycle.viewmodel.compose.viewModel
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldokusha.core.appPreferences.LibrarySortOrder
import my.noveldokusha.core.appPreferences.TernaryState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun LibraryBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    model: LibraryViewModel = viewModel()
) {
    if (!visible) return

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
                if (model.hasActiveFilters) {
                    TextButton(onClick = { model.resetFilters() }) {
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
                FilterChip(
                    selected = model.readFilter == TernaryState.Inactive,
                    onClick = { model.selectReadFilter(TernaryState.Inactive) },
                    label = { Text(stringResource(R.string.library_show_all)) },
                )
                FilterChip(
                    selected = model.readFilter == TernaryState.Inverse,
                    onClick = { model.selectReadFilter(TernaryState.Inverse) },
                    label = { Text(stringResource(R.string.library_show_unread)) },
                )
                FilterChip(
                    selected = model.readFilter == TernaryState.Active,
                    onClick = { model.selectReadFilter(TernaryState.Active) },
                    label = { Text(stringResource(R.string.library_show_finished)) },
                )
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
                LibrarySortOrder.entries.forEach { order ->
                    val label = when (order) {
                        LibrarySortOrder.LAST_READ_DESC -> R.string.library_sort_last_read_newest
                        LibrarySortOrder.LAST_READ_ASC -> R.string.library_sort_last_read_oldest
                        LibrarySortOrder.TITLE_ASC -> R.string.library_sort_title_az
                        LibrarySortOrder.TITLE_DESC -> R.string.library_sort_title_za
                    }
                    FilterChip(
                        selected = model.sortOrder == order,
                        onClick = { model.selectSortOrder(order) },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
        }
    }
}
