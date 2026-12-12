package my.noveldokusha.settings.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import my.noveldokusha.core.utils.actionCopyToClipboard
import my.noveldokusha.settings.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourceHealthScreen(
    state: SourceHealthState,
    onRunAll: () -> Unit,
    onStop: () -> Unit,
    onRetry: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val completed = state.completed.value
    val total = state.total.value
    val isRunning = state.isRunning.value

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.source_health_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            context.actionCopyToClipboard(buildReport(context, state.results))
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.source_health_report_copied),
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        },
                        enabled = state.results.any { it.phase != SourceHealthItem.Phase.Pending }
                    ) {
                        Icon(
                            Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.source_health_copy_report),
                        )
                    }
                }
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.source_health_deep_check)) },
                supportingContent = {
                    Text(stringResource(R.string.source_health_deep_check_desc))
                },
                trailingContent = {
                    Switch(
                        checked = state.deepCheck.value,
                        onCheckedChange = { state.deepCheck.value = it },
                        enabled = !isRunning,
                    )
                }
            )
            HorizontalDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isRunning) {
                    OutlinedButton(onClick = onStop) {
                        Text(stringResource(R.string.source_health_stop))
                    }
                } else {
                    Button(onClick = onRunAll) {
                        Text(stringResource(R.string.source_health_run))
                    }
                }
                Text(
                    text = stringResource(R.string.source_health_progress, completed, total),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.weight(1f))
                if (state.hasProblems && !isRunning) {
                    FilterChip(
                        selected = state.onlyProblems.value,
                        onClick = { state.onlyProblems.value = !state.onlyProblems.value },
                        label = { Text(stringResource(R.string.source_health_only_problems)) },
                    )
                }
            }

            if (isRunning || completed > 0) {
                LinearProgressIndicator(
                    progress = if (total == 0) 0f else completed.toFloat() / total,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(state.visibleResults, key = { it.sourceId }) { item ->
                    SourceHealthRow(
                        item = item,
                        canRetry = !isRunning,
                        onRetry = { onRetry(item.sourceId) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun SourceHealthRow(
    item: SourceHealthItem,
    canRetry: Boolean,
    onRetry: () -> Unit,
) {
    val statusColor = when (item.phase) {
        SourceHealthItem.Phase.Ok -> Color(0xFF2E7D32)
        SourceHealthItem.Phase.Empty -> Color(0xFFEF6C00)
        SourceHealthItem.Phase.Failed -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    ListItem(
        leadingContent = {
            when (item.phase) {
                SourceHealthItem.Phase.Running -> CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                )
                SourceHealthItem.Phase.Ok -> Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = statusColor,
                )
                SourceHealthItem.Phase.Empty -> Icon(
                    Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = statusColor,
                )
                SourceHealthItem.Phase.Failed -> Icon(
                    Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = statusColor,
                )
                SourceHealthItem.Phase.Pending -> Icon(
                    Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outlineVariant,
                )
            }
        },
        headlineContent = {
            Text(stringResource(item.nameStrId))
        },
        supportingContent = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(
                            when (item.phase) {
                                SourceHealthItem.Phase.Ok -> R.string.source_health_ok
                                SourceHealthItem.Phase.Empty -> R.string.source_health_empty
                                SourceHealthItem.Phase.Failed -> R.string.source_health_failed
                                SourceHealthItem.Phase.Running -> R.string.source_health_checking
                                SourceHealthItem.Phase.Pending -> R.string.source_health_pending
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = statusColor,
                    )
                    if (item.durationMs > 0) {
                        Text(
                            text = stringResource(R.string.source_health_ms, item.durationMs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (item.detail.isNotBlank()) {
                    Text(
                        text = item.detail,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                item.error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        },
        trailingContent = {
            if (item.phase == SourceHealthItem.Phase.Failed ||
                item.phase == SourceHealthItem.Phase.Empty
            ) {
                IconButton(onClick = onRetry, enabled = canRetry) {
                    Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.source_health_retry))
                }
            }
        }
    )
}

private fun buildReport(
    context: android.content.Context,
    items: List<SourceHealthItem>,
): String = buildString {
    appendLine("NovelDokusha source health")
    items.forEach { item ->
        val name = context.getString(item.nameStrId)
        append(name)
        append(": ")
        append(
            when (item.phase) {
                SourceHealthItem.Phase.Ok -> "OK"
                SourceHealthItem.Phase.Empty -> "EMPTY"
                SourceHealthItem.Phase.Failed -> "FAILED"
                SourceHealthItem.Phase.Running -> "RUNNING"
                SourceHealthItem.Phase.Pending -> "PENDING"
            }
        )
        if (item.durationMs > 0) append(" (${item.durationMs} ms)")
        if (item.detail.isNotBlank()) append(" - ${item.detail}")
        item.error?.let { append(" - ${it.replace('\n', ' ')}") }
        appendLine()
    }
}
