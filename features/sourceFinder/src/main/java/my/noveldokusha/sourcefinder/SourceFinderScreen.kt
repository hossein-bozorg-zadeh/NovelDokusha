package my.noveldokusha.sourcefinder

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import my.noveldoksuha.data.MergePreview
import my.noveldoksuha.data.SourceSearchHit
import my.noveldoksuha.coreui.theme.ColorAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourceFinderScreen(
    bookTitle: String,
    query: String,
    isSearching: Boolean,
    hasSearched: Boolean,
    hits: List<SourceSearchHit>,
    mergedSources: List<MergedSourceRow>,
    preview: MergePreview?,
    previewingKey: String?,
    isApplying: Boolean,
    message: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onRequestMerge: (SourceSearchHit) -> Unit,
    onCancelPreview: () -> Unit,
    onApproveMerge: () -> Unit,
    onMessageConsumed: () -> Unit,
    onOpenExtensions: () -> Unit,
    onPressBack: () -> Unit,
) {
    val context = LocalContext.current

    LaunchedEffect(message) {
        if (message.isNotBlank()) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            onMessageConsumed()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.source_finder_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onPressBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = bookTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.source_finder_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.source_finder_search_hint)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                        trailingIcon = {
                            IconButton(onClick = onSearch, enabled = !isSearching && query.isNotBlank()) {
                                Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.source_finder_search_action))
                            }
                        },
                    )
                    OutlinedButton(
                        onClick = onOpenExtensions,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.source_finder_extension_lists),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (mergedSources.isNotEmpty()) {
                item(key = "merged_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.source_finder_existing_sources),
                            style = MaterialTheme.typography.titleSmall,
                            color = ColorAccent,
                        )
                        for (row in mergedSources) {
                            val name = if (row.nameStrId != null && row.nameStrId != 0) {
                                stringResource(row.nameStrId)
                            } else {
                                row.sourceId
                            }
                            Text(
                                text = "• $name — ${row.sourceBookUrl}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                    }
                }
            } else {
                item(key = "merged_none") {
                    Text(
                        text = stringResource(R.string.source_finder_no_existing_sources),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isSearching) {
                item(key = "searching") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = stringResource(R.string.source_finder_searching),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            if (hasSearched && !isSearching) {
                if (hits.isEmpty()) {
                    item(key = "no_results") {
                        Text(
                            text = stringResource(R.string.source_finder_no_results),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                } else {
                    item(key = "result_count") {
                        Text(
                            text = stringResource(R.string.source_finder_result_count, hits.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = ColorAccent,
                        )
                    }
                    items(hits, key = { it.sourceId + "|" + it.book.url }) { hit ->
                        SourceHitCard(
                            hit = hit,
                            isPreviewing = previewingKey == hit.book.url,
                            enabled = previewingKey == null && !isApplying,
                            onRequestMerge = { onRequestMerge(hit) },
                        )
                    }
                }
            }
        }
    }

    if (preview != null) {
        MergePreviewDialog(
            preview = preview,
            isApplying = isApplying,
            onCancel = onCancelPreview,
            onApprove = onApproveMerge,
        )
    }
}

@Composable
private fun SourceHitCard(
    hit: SourceSearchHit,
    isPreviewing: Boolean,
    enabled: Boolean,
    onRequestMerge: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (hit.book.coverImageUrl.isNotBlank()) {
                AsyncImage(
                    model = hit.book.coverImageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(54.dp)
                        .height(76.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = hit.book.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(hit.sourceNameStrId),
                    style = MaterialTheme.typography.labelMedium,
                    color = ColorAccent,
                )
                if (hit.book.description.isNotBlank()) {
                    Text(
                        text = hit.book.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (isPreviewing) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        Button(onClick = onRequestMerge, enabled = enabled) {
                            Text(stringResource(R.string.source_finder_merge_button))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MergePreviewDialog(
    preview: MergePreview,
    isApplying: Boolean,
    onCancel: () -> Unit,
    onApprove: () -> Unit,
) {
    val canApply = preview.matchedCount > 0 || preview.newCount > 0
    AlertDialog(
        onDismissRequest = { if (!isApplying) onCancel() },
        title = {
            Text(
                stringResource(
                    R.string.source_finder_preview_title,
                    stringResource(preview.sourceNameStrId),
                )
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.source_finder_preview_summary),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.source_finder_preview_total, preview.totalExisting),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.source_finder_preview_matched, preview.matchedCount),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = stringResource(R.string.source_finder_preview_new, preview.newCount),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = stringResource(R.string.source_finder_preview_read, preview.readPreserved),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.source_finder_preview_downloads, preview.downloadedPreserved),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (preview.alreadyBound) {
                    Text(
                        text = stringResource(R.string.source_finder_preview_already_bound),
                        style = MaterialTheme.typography.bodySmall,
                        color = ColorAccent,
                    )
                }
                if (!canApply) {
                    Text(
                        text = stringResource(R.string.source_finder_preview_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (preview.matchedSamples.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.source_finder_preview_matched_samples),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    for ((existing, alternative) in preview.matchedSamples) {
                        Text(
                            text = "• $existing ↔ $alternative",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (preview.newSamples.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.source_finder_preview_new_samples),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    for (title in preview.newSamples) {
                        Text(
                            text = "• $title",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onApprove, enabled = !isApplying && canApply) {
                if (isApplying) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.source_finder_preview_approve))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !isApplying) {
                Text(stringResource(R.string.source_finder_preview_cancel))
            }
        },
    )
}
