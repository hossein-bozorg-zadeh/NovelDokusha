package my.noveldokusha.tooling.backup_create

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable

/**
 * Folder picker for the automatic backup destination. Requests persistent
 * read/write access to the selected tree so the periodic worker can create
 * backup files there later.
 */
@Composable
fun rememberAutomaticBackupFolderPicker(
    onResult: (Uri) -> Unit,
): () -> Unit {
    val folderPicker = rememberLauncherForActivityResult(
        contract = OpenDocumentTreeReadWritePersistent(),
        onResult = { uri ->
            if (uri != null) onResult(uri)
        }
    )
    return { folderPicker.launch(null) }
}

private class OpenDocumentTreeReadWritePersistent : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent {
        return super.createIntent(context, input)
            .addFlags(
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
    }
}
