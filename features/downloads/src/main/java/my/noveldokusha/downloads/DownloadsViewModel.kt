package my.noveldokusha.downloads

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import my.noveldoksuha.coreui.BaseViewModel
import my.noveldoksuha.data.DownloadManager
import my.noveldoksuha.data.DownloadTask
import my.noveldokusha.feature.local_database.DownloadedChapter
import my.noveldokusha.core.AppCoroutineScope
import my.noveldokusha.core.Toasty
import my.noveldokusha.downloads.R
import javax.inject.Inject

@HiltViewModel
internal class DownloadsViewModel @Inject constructor(
    private val downloadManager: DownloadManager,
    private val appScope: AppCoroutineScope,
    private val toasty: Toasty,
) : BaseViewModel() {

    val tasks: StateFlow<List<DownloadTask>> = downloadManager.tasks
    val isPaused: StateFlow<Boolean> = downloadManager.isPaused
    val downloaded: StateFlow<List<DownloadedChapter>> = downloadManager.downloadedChapters
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun pauseAll() = downloadManager.pauseAll()
    fun resumeAll() = downloadManager.resumeAll()
    fun retryAllFailed() = downloadManager.retryAllFailed()
    fun retry(chapterUrl: String) = downloadManager.retry(chapterUrl)
    fun cancel(chapterUrl: String) = downloadManager.cancel(chapterUrl)

    fun deleteDownload(chapterUrl: String) {
        appScope.launch(Dispatchers.IO) {
            downloadManager.removeDownloads(listOf(chapterUrl))
            toasty.show(R.string.download_deleted)
        }
    }

    fun deleteAllDownloads() {
        appScope.launch(Dispatchers.IO) {
            downloadManager.removeAllDownloads()
            toasty.show(R.string.downloads_deleted)
        }
    }
}
