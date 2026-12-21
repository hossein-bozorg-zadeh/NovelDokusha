package my.noveldokusha.tooling.application_workers

import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import my.noveldoksuha.interactor.WorkersInteractions
import my.noveldokusha.core.domain.LibraryCategory
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class AppWorkersInteractions @Inject constructor(
    private val workManager: WorkManager
): WorkersInteractions {

    override fun checkForLibraryUpdates(libraryCategory: LibraryCategory) {
        workManager.beginUniqueWork(
            LibraryUpdatesWorker.TAG_MANUAL,
            ExistingWorkPolicy.REPLACE,
            LibraryUpdatesWorker.createManualRequest(updateCategory = libraryCategory)
        ).enqueue()
    }

    override fun libraryUpdatesRunning(): Flow<Boolean> =
        workManager.getWorkInfosByTagFlow(LibraryUpdatesWorker.TAG_MANUAL)
            .map { workInfos -> workInfos.any { !it.state.isFinished } }
            .distinctUntilChanged()

    override fun runBackupNow() {
        workManager.beginUniqueWork(
            AutomaticBackupWorker.TAG_NOW,
            ExistingWorkPolicy.KEEP,
            AutomaticBackupWorker.createImmediateRequest()
        ).enqueue()
    }
}
