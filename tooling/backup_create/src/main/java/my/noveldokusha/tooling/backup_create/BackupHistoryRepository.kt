package my.noveldokusha.tooling.backup_create

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldokusha.core.backup.AutomaticBackupPolicy
import javax.inject.Inject
import javax.inject.Singleton

data class BackupFileInfo(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val isAutomatic: Boolean,
)

/**
 * Reads and deletes backup archives inside the user-selected SAF backup
 * folder. The persisted tree permission acquired by the folder picker is used
 * for all access, so no storage permissions are required.
 */
@Singleton
class BackupHistoryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun listBackups(folderUri: String): List<BackupFileInfo> = withContext(Dispatchers.IO) {
        if (folderUri.isBlank()) return@withContext emptyList()
        val folder = runCatching {
            DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
        }.getOrNull() ?: return@withContext emptyList()
        if (!folder.exists() || !folder.isDirectory) return@withContext emptyList()

        runCatching {
            folder.listFiles()
                .mapNotNull { document ->
                    if (!document.isFile) return@mapNotNull null
                    val name = document.name ?: return@mapNotNull null
                    if (!AutomaticBackupPolicy.isBackupFile(name)) return@mapNotNull null
                    val modified = document.lastModified().takeIf { it > 0L }
                        ?: AutomaticBackupPolicy.parseTimestampMillis(name)
                        ?: 0L
                    BackupFileInfo(
                        uri = document.uri,
                        name = name,
                        sizeBytes = document.length(),
                        lastModified = modified,
                        isAutomatic = AutomaticBackupPolicy.isAutomaticFile(name),
                    )
                }
                .sortedWith(compareByDescending<BackupFileInfo> { it.lastModified }.thenByDescending { it.name })
        }.getOrDefault(emptyList())
    }

    suspend fun deleteBackup(folderUri: String, fileName: String): Boolean =
        withContext(Dispatchers.IO) {
            if (folderUri.isBlank()) return@withContext false
            runCatching {
                val folder = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                    ?: return@runCatching false
                if (!folder.exists() || !folder.canWrite()) return@runCatching false
                val document = folder.findFile(fileName) ?: return@runCatching false
                document.delete()
            }.getOrDefault(false)
        }
}
