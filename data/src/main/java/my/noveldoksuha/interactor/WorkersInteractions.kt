package my.noveldoksuha.interactor

import kotlinx.coroutines.flow.Flow
import my.noveldokusha.core.domain.LibraryCategory

interface WorkersInteractions {
    fun checkForLibraryUpdates(libraryCategory: LibraryCategory)
    fun libraryUpdatesRunning(): Flow<Boolean>
    fun runBackupNow()
}