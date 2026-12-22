package my.noveldokusha.settings.sources

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import my.noveldoksuha.coreui.theme.ColorAccent
import my.noveldoksuha.data.ExtensionCatalog
import my.noveldokusha.core.utils.actionCopyToClipboard
import my.noveldokusha.settings.R
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExtensionCatalogsScreen(
    catalogs: List<ExtensionCatalog>,
    isRefreshing: Boolean,
    error: String,
    updatedAt: Long,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.extension_catalogs_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                        Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.extension_catalogs_refresh))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (error.isNotBlank()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.extension_catalogs_error, error),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        TextButton(onClick = onDismissError) {
                            Text(stringResource(R.string.settings_back))
                        }
                    }
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "header") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.extension_catalogs_miyomi_note),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.extension_catalogs_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.extension_catalogs_count, catalogs.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = ColorAccent,
                        )
                        val updatedText = if (updatedAt > 0L) {
                            stringResource(
                                R.string.extension_catalogs_updated,
                                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                                    .format(Date(updatedAt)),
                            )
                        } else {
                            stringResource(R.string.extension_catalogs_bundled)
                        }
                        Text(
                            text = updatedText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (catalogs.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(
                                if (isRefreshing) R.string.extension_catalogs_loading
                                else R.string.extension_catalogs_empty
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                items(catalogs, key = { it.id }) { catalog ->
                    ExtensionCatalogCard(catalog = catalog, context = context)
                }
            }
        }
    }
}

@Composable
private fun ExtensionCatalogCard(
    catalog: ExtensionCatalog,
    context: Context,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!catalog.iconUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = catalog.iconUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = catalog.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (catalog.types.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.extension_catalogs_types,
                                catalog.types.joinToString(", "),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val description = catalog.shortDescription.ifBlank { catalog.description }
            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (catalog.compatibleWith.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.extension_catalogs_compatible,
                        catalog.compatibleWith.joinToString(", "),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!catalog.manualUrl.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.extension_catalogs_list_url) + ": " + catalog.manualUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                catalog.homepageUrl?.let { url ->
                    OutlinedButton(onClick = { openUrl(context, url) }) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = " " + stringResource(R.string.extension_catalogs_open),
                            maxLines = 1,
                        )
                    }
                }
                catalog.manualUrl?.let { url ->
                    OutlinedButton(onClick = {
                        context.actionCopyToClipboard(url)
                        Toast.makeText(
                            context,
                            context.getString(R.string.extension_catalogs_url_copied),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = " " + stringResource(R.string.extension_catalogs_copy_url),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, url, Toast.LENGTH_LONG).show()
    } catch (_: IllegalArgumentException) {
        Toast.makeText(context, url, Toast.LENGTH_LONG).show()
    }
}
