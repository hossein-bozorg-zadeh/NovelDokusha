package my.noveldoksuha.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.noveldokusha.core.AppCoroutineScope
import my.noveldokusha.core.Response
import my.noveldokusha.core.appPreferences.AppPreferences
import my.noveldokusha.feature.local_database.DAOs.ChapterBodyDao
import my.noveldokusha.feature.local_database.DAOs.ChapterDao
import my.noveldokusha.feature.local_database.DownloadedChapter
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class DownloadStatus { QUEUED, DOWNLOADING, FAILED }

data class DownloadRequest(
    val chapterUrl: String,
    val bookUrl: String,
    val bookTitle: String,
    val chapterTitle: String,
    val position: Int,
)

data class DownloadTask(
    val chapterUrl: String,
    val bookUrl: String,
    val bookTitle: String,
    val chapterTitle: String,
    val position: Int,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val error: String? = null,
)

/**
 * Persistent, concurrency-limited download queue for chapter text.
 *
 * Chapters are fetched through [ChapterBodyRepository.fetchBody] and stored in
 * the database as before; the queue itself is persisted to a small JSON file
 * so it survives process death. Active downloads report byte-level progress
 * (when the server sends a content length) and can be paused, cancelled,
 * retried individually or in bulk.
 */
@Singleton
class DownloadManager @Inject constructor(
    @ApplicationContext context: Context,
    private val appScope: AppCoroutineScope,
    private val appPreferences: AppPreferences,
    private val chapterBodyRepository: ChapterBodyRepository,
    private val chapterBodyDao: ChapterBodyDao,
    private val chapterDao: ChapterDao,
) {
    companion object {
        const val MAX_CONCURRENCY_LIMIT = 4
        const val DEFAULT_CONCURRENCY = 3
    }

    private val store = DownloadQueueStore(File(context.filesDir, "download_queue.json"))
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val activeJobs = mutableMapOf<String, Job>()
    private val persistSignal = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    val downloadedChapters: Flow<List<DownloadedChapter>> = chapterDao.getDownloadedChaptersFlow()

    private var maxConcurrency = appPreferences.GLOBAL_DOWNLOAD_CONCURRENCY.value
        .coerceIn(1, MAX_CONCURRENCY_LIMIT)
    private var started = false

    init {
        ioScope.launch {
            persistSignal.collect { persistSnapshot() }
        }
    }

    /** Loads the persisted queue and starts observing the concurrency setting. */
    fun start() {
        synchronized(lock) {
            if (started) return
            started = true
        }

        appScope.launch {
            appPreferences.GLOBAL_DOWNLOAD_CONCURRENCY.flow().collectLatest { value ->
                synchronized(lock) {
                    maxConcurrency = value.coerceIn(1, MAX_CONCURRENCY_LIMIT)
                    pumpLocked()
                }
            }
        }

        ioScope.launch {
            val restored = store.load().mapNotNull { item ->
                if (chapterBodyDao.get(item.chapterUrl) != null) return@mapNotNull null
                if (chapterDao.get(item.chapterUrl) == null) return@mapNotNull null
                DownloadTask(
                    chapterUrl = item.chapterUrl,
                    bookUrl = item.bookUrl,
                    bookTitle = item.bookTitle,
                    chapterTitle = item.chapterTitle,
                    position = item.position,
                    status = if (item.status == DownloadStatus.FAILED.name) {
                        DownloadStatus.FAILED
                    } else {
                        DownloadStatus.QUEUED
                    },
                    error = item.error,
                )
            }
            synchronized(lock) {
                val existing = _tasks.value.map { it.chapterUrl }.toSet()
                val merged = _tasks.value + restored.filter { it.chapterUrl !in existing }
                if (merged != _tasks.value) {
                    _tasks.value = merged
                    persistSignal.tryEmit(Unit)
                }
                pumpLocked()
            }
        }
    }

    /**
     * Adds the given chapters to the queue, skipping chapters already
     * downloaded or already queued. Returns how many new tasks were added.
     */
    suspend fun enqueue(requests: List<DownloadRequest>): Int {
        if (requests.isEmpty()) return 0
        val candidates = withContext(Dispatchers.IO) {
            requests.filter { request ->
                chapterBodyDao.get(request.chapterUrl) == null
            }
        }
        if (candidates.isEmpty()) return 0

        var added = 0
        synchronized(lock) {
            val byUrl = _tasks.value.associateBy { it.chapterUrl }
            val handled = mutableSetOf<String>()
            val newTasks = candidates.mapNotNull { request ->
                if (!handled.add(request.chapterUrl)) return@mapNotNull null
                val existing = byUrl[request.chapterUrl]
                if (existing == null) {
                    DownloadTask(
                        chapterUrl = request.chapterUrl,
                        bookUrl = request.bookUrl,
                        bookTitle = request.bookTitle,
                        chapterTitle = request.chapterTitle,
                        position = request.position,
                    )
                } else if (existing.status == DownloadStatus.FAILED) {
                    existing.copy(status = DownloadStatus.QUEUED, progress = 0f, error = null)
                } else {
                    null
                }
            }
            if (newTasks.isNotEmpty()) {
                val newByUrl = newTasks.associateBy { it.chapterUrl }
                _tasks.value = _tasks.value.map { newByUrl[it.chapterUrl] ?: it } +
                    newTasks.filter { it.chapterUrl !in byUrl }
                added = newTasks.size
                persistSignal.tryEmit(Unit)
                pumpLocked()
            }
        }
        return added
    }

    fun retry(chapterUrl: String) {
        synchronized(lock) {
            var changed = false
            _tasks.value = _tasks.value.map { task ->
                if (task.chapterUrl == chapterUrl && task.status == DownloadStatus.FAILED) {
                    changed = true
                    task.copy(status = DownloadStatus.QUEUED, progress = 0f, error = null)
                } else {
                    task
                }
            }
            if (changed) {
                persistSignal.tryEmit(Unit)
                pumpLocked()
            }
        }
    }

    fun retryAllFailed() {
        synchronized(lock) {
            var changed = false
            _tasks.value = _tasks.value.map { task ->
                if (task.status == DownloadStatus.FAILED) {
                    changed = true
                    task.copy(status = DownloadStatus.QUEUED, progress = 0f, error = null)
                } else {
                    task
                }
            }
            if (changed) {
                persistSignal.tryEmit(Unit)
                pumpLocked()
            }
        }
    }

    /** Cancels an active or queued task and removes it from the queue. */
    fun cancel(chapterUrl: String) {
        val job: Job?
        synchronized(lock) {
            job = activeJobs.remove(chapterUrl)
            val changed = _tasks.value.any { it.chapterUrl == chapterUrl }
            if (changed) {
                _tasks.value = _tasks.value.filterNot { it.chapterUrl == chapterUrl }
                persistSignal.tryEmit(Unit)
            }
            pumpLocked()
        }
        job?.cancel()
    }

    fun pauseAll() {
        val jobs: List<Job>
        synchronized(lock) {
            if (_isPaused.value) return
            _isPaused.value = true
            jobs = activeJobs.values.toList()
            activeJobs.clear()
            var changed = false
            _tasks.value = _tasks.value.map { task ->
                if (task.status == DownloadStatus.DOWNLOADING) {
                    changed = true
                    task.copy(status = DownloadStatus.QUEUED, progress = 0f)
                } else {
                    task
                }
            }
            if (changed) persistSignal.tryEmit(Unit)
        }
        jobs.forEach { it.cancel() }
    }

    fun resumeAll() {
        synchronized(lock) {
            if (!_isPaused.value) return
            _isPaused.value = false
            pumpLocked()
        }
    }

    /**
     * Removes downloaded chapter text from the database and cancels/removes
     * any matching queued or active task.
     */
    suspend fun removeDownloads(urls: List<String>) {
        if (urls.isEmpty()) return
        val urlSet = urls.toSet()
        val jobs: List<Job>
        synchronized(lock) {
            val changed = _tasks.value.any { it.chapterUrl in urlSet }
            if (changed) {
                _tasks.value = _tasks.value.filterNot { it.chapterUrl in urlSet }
                persistSignal.tryEmit(Unit)
            }
            val cancelled = mutableListOf<Job>()
            val iterator = activeJobs.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.key in urlSet) {
                    cancelled += entry.value
                    iterator.remove()
                }
            }
            jobs = cancelled
        }
        jobs.forEach { it.cancel() }
        jobs.forEach { it.join() }
        chapterBodyRepository.removeRows(urls)
        synchronized(lock) { pumpLocked() }
    }

    /** Cancels every queued/active task and removes all downloaded chapter text. */
    suspend fun removeAllDownloads() {
        val jobs: List<Job>
        synchronized(lock) {
            jobs = activeJobs.values.toList()
            activeJobs.clear()
            val changed = _tasks.value.isNotEmpty()
            _tasks.value = emptyList()
            if (changed) persistSignal.tryEmit(Unit)
        }
        jobs.forEach { it.cancel() }
        jobs.forEach { it.join() }
        chapterBodyRepository.removeAllRows()
    }

    private fun pumpLocked() {
        if (_isPaused.value) return
        val available = maxConcurrency - activeJobs.size
        if (available <= 0) return
        val toStart = _tasks.value.asSequence()
            .filter { it.status == DownloadStatus.QUEUED && it.chapterUrl !in activeJobs }
            .take(available)
            .map { it.chapterUrl }
            .toList()
        if (toStart.isEmpty()) return
        val starting = toStart.toSet()
        _tasks.value = _tasks.value.map { task ->
            if (task.chapterUrl in starting) {
                task.copy(status = DownloadStatus.DOWNLOADING, progress = 0f, error = null)
            } else {
                task
            }
        }
        toStart.forEach { startTaskLocked(it) }
    }

    private fun startTaskLocked(chapterUrl: String) {
        val job = ioScope.launch(start = CoroutineStart.LAZY) {
            val self = coroutineContext[Job]
            try {
                var lastReported = -1f
                val result = chapterBodyRepository.fetchBody(chapterUrl) { progress ->
                    val fraction = progress.coerceIn(0f, 1f)
                    if (fraction - lastReported >= 0.01f || fraction >= 1f) {
                        lastReported = fraction
                        updateTaskProgress(chapterUrl, fraction)
                    }
                }
                synchronized(lock) {
                    if (activeJobs[chapterUrl] !== self) return@launch
                    when (result) {
                        is Response.Success -> {
                            _tasks.value = _tasks.value.filterNot { it.chapterUrl == chapterUrl }
                            persistSignal.tryEmit(Unit)
                        }

                        is Response.Error -> {
                            _tasks.value = _tasks.value.map { task ->
                                if (task.chapterUrl == chapterUrl) {
                                    task.copy(
                                        status = DownloadStatus.FAILED,
                                        progress = 0f,
                                        error = result.message,
                                    )
                                } else {
                                    task
                                }
                            }
                            persistSignal.tryEmit(Unit)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                synchronized(lock) {
                    if (activeJobs[chapterUrl] === self) {
                        _tasks.value = _tasks.value.map { task ->
                            if (task.chapterUrl == chapterUrl) {
                                task.copy(
                                    status = DownloadStatus.FAILED,
                                    progress = 0f,
                                    error = e.message ?: "",
                                )
                            } else {
                                task
                            }
                        }
                        persistSignal.tryEmit(Unit)
                    }
                }
            } finally {
                synchronized(lock) {
                    if (activeJobs[chapterUrl] === self) activeJobs.remove(chapterUrl)
                    pumpLocked()
                }
            }
        }
        activeJobs[chapterUrl] = job
        job.start()
    }

    private fun updateTaskProgress(chapterUrl: String, progress: Float) {
        synchronized(lock) {
            _tasks.value = _tasks.value.map { task ->
                if (task.chapterUrl == chapterUrl &&
                    task.status == DownloadStatus.DOWNLOADING &&
                    task.progress != progress
                ) {
                    task.copy(progress = progress)
                } else {
                    task
                }
            }
        }
    }

    private fun persistSnapshot() {
        val snapshot = synchronized(lock) {
            _tasks.value.map { task ->
                PersistedDownloadTask(
                    chapterUrl = task.chapterUrl,
                    bookUrl = task.bookUrl,
                    bookTitle = task.bookTitle,
                    chapterTitle = task.chapterTitle,
                    position = task.position,
                    status = task.status.name,
                    error = task.error,
                )
            }
        }
        store.save(snapshot)
    }
}
