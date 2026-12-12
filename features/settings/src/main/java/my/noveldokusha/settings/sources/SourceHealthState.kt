package my.noveldokusha.settings.sources

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.snapshots.SnapshotStateList
import my.noveldokusha.scraper.health.SourceHealthChecker

internal data class SourceHealthItem(
    val sourceId: String,
    val nameStrId: Int,
    val phase: Phase = Phase.Pending,
    val detail: String = "",
    val error: String? = null,
    val durationMs: Long = 0,
) {
    enum class Phase {
        Pending,
        Running,
        Ok,
        Empty,
        Failed,
    }
}

internal data class SourceHealthState(
    val results: SnapshotStateList<SourceHealthItem>,
    val isRunning: MutableState<Boolean>,
    val deepCheck: MutableState<Boolean>,
    val onlyProblems: MutableState<Boolean>,
    val completed: MutableState<Int>,
    val total: MutableState<Int>,
) {
    val visibleResults: List<SourceHealthItem>
        get() = if (onlyProblems.value) {
            results.filter { it.phase == SourceHealthItem.Phase.Failed || it.phase == SourceHealthItem.Phase.Empty }
        } else {
            results
        }

    val hasProblems: Boolean
        get() = results.any {
            it.phase == SourceHealthItem.Phase.Failed || it.phase == SourceHealthItem.Phase.Empty
        }
}

internal fun SourceHealthChecker.Status.toPhase(): SourceHealthItem.Phase = when (this) {
    SourceHealthChecker.Status.OK -> SourceHealthItem.Phase.Ok
    SourceHealthChecker.Status.EMPTY -> SourceHealthItem.Phase.Empty
    SourceHealthChecker.Status.FAILED -> SourceHealthItem.Phase.Failed
}
