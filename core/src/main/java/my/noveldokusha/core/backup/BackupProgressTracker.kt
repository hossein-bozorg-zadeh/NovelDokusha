package my.noveldokusha.core.backup

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class BackupOperation { BACKUP, RESTORE }

enum class BackupStage {
    PREPARING,
    DATABASE,
    PREFERENCES,
    IMAGES,
    MERGING_BOOKS,
    MERGING_CHAPTERS,
    MERGING_CHAPTER_TEXT,
    FINISHED,
}

/**
 * In-process progress for backup and restore operations. The foreground
 * services and the automatic backup worker report into this tracker so the
 * settings screen can show progress while the operation is running, in
 * addition to the system notification.
 */
data class BackupProgress(
    val operation: BackupOperation? = null,
    val active: Boolean = false,
    val stage: BackupStage? = null,
    /** 0..1 when known, null when the current stage is indeterminate. */
    val progress: Float? = null,
    val success: Boolean? = null,
    val message: String? = null,
    val updatedAtMillis: Long = 0L,
)

@Singleton
class BackupProgressTracker @Inject constructor() {

    private val _state = MutableStateFlow(BackupProgress())
    val state: StateFlow<BackupProgress> = _state.asStateFlow()

    fun start(operation: BackupOperation) {
        _state.value = BackupProgress(
            operation = operation,
            active = true,
            stage = BackupStage.PREPARING,
            progress = null,
            success = null,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    fun stage(stage: BackupStage, progress: Float? = null) {
        val current = _state.value
        if (!current.active) return
        _state.value = current.copy(
            stage = stage,
            progress = progress,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    fun progress(fraction: Float) {
        val current = _state.value
        if (!current.active) return
        _state.value = current.copy(
            progress = fraction.coerceIn(0f, 1f),
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    fun finish(operation: BackupOperation, success: Boolean, message: String? = null) {
        val current = _state.value
        val base = if (current.operation == operation) current else BackupProgress(operation = operation)
        _state.value = base.copy(
            active = false,
            stage = BackupStage.FINISHED,
            progress = if (success) 1f else base.progress,
            success = success,
            message = message,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }
}
