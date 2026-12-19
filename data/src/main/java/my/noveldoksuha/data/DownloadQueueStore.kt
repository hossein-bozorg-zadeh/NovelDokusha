package my.noveldoksuha.data

import androidx.annotation.Keep
import com.google.gson.Gson
import java.io.File

@Keep
internal data class PersistedDownloadTask(
    val chapterUrl: String,
    val bookUrl: String,
    val bookTitle: String,
    val chapterTitle: String,
    val position: Int,
    val status: String,
    val error: String? = null,
)

@Keep
private data class PersistedDownloadQueue(
    val tasks: List<PersistedDownloadTask> = emptyList(),
)

/**
 * Persists the download queue as a small JSON file so queued chapters survive
 * the app process being killed. Corrupt files are treated as an empty queue
 * instead of crashing the app.
 */
internal class DownloadQueueStore(
    private val file: File,
    private val gson: Gson = Gson(),
) {
    fun load(): List<PersistedDownloadTask> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val text = file.readText()
            if (text.isBlank()) return@runCatching emptyList()
            gson.fromJson(text, PersistedDownloadQueue::class.java)?.tasks ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun save(tasks: List<PersistedDownloadTask>) {
        runCatching {
            file.parentFile?.mkdirs()
            val json = gson.toJson(PersistedDownloadQueue(tasks))
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(json)
            if (!temp.renameTo(file)) {
                file.writeText(json)
                temp.delete()
            }
        }
    }
}
