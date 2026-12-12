package my.noveldokusha.settings.sources

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import my.noveldoksuha.coreui.BaseViewModel
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.scraper.SourceInterface
import my.noveldokusha.scraper.health.SourceHealthChecker
import my.noveldokusha.scraper.Scraper
import javax.inject.Inject

/**
 * Runs [SourceHealthChecker] over every remote catalog source.
 *
 * Checks are sequential on purpose: this screen exists to find out whether a
 * source works, not to DDoS the ones that do. A single check can therefore take
 * up to the checker's timeout, and the progress counter shows what is happening.
 */
@HiltViewModel
internal class SourceHealthViewModel @Inject constructor(
    scraper: Scraper,
    networkClient: NetworkClient,
) : BaseViewModel() {

    private val sources: List<SourceInterface.Catalog> = scraper.sourcesCatalogsList
        .filterNot { it.isLocalSource }

    private val checker = SourceHealthChecker(networkClient)

    val state = SourceHealthState(
        results = mutableStateListOf<SourceHealthItem>().apply {
            addAll(
                sources.map {
                    SourceHealthItem(sourceId = it.id, nameStrId = it.nameStrId)
                }
            )
        },
        isRunning = mutableStateOf(false),
        deepCheck = mutableStateOf(false),
        onlyProblems = mutableStateOf(false),
        completed = mutableIntStateOf(0),
        total = mutableIntStateOf(sources.size),
    )

    private var runJob: Job? = null

    fun runAll() {
        if (state.isRunning.value) return
        state.onlyProblems.value = false
        runJob = viewModelScope.launch {
            state.isRunning.value = true
            state.completed.value = 0
            try {
                sources.indices.forEach { index ->
                    checkAt(index)
                    state.completed.value = index + 1
                }
            } finally {
                state.isRunning.value = false
                markAbandonedChecks()
            }
        }
    }

    fun retry(sourceId: String) {
        if (state.isRunning.value) return
        val index = sources.indexOfFirst { it.id == sourceId }
        if (index < 0) return

        runJob = viewModelScope.launch {
            state.isRunning.value = true
            try {
                checkAt(index)
                state.completed.value = state.results.count {
                    it.phase != SourceHealthItem.Phase.Pending
                }
            } finally {
                state.isRunning.value = false
                markAbandonedChecks()
            }
        }
    }

    fun stop() {
        runJob?.cancel()
        runJob = null
    }

    private suspend fun checkAt(index: Int) {
        val current = state.results[index]
        state.results[index] = current.copy(
            phase = SourceHealthItem.Phase.Running,
            detail = "",
            error = null,
            durationMs = 0,
        )
        try {
            val result = checker.check(sources[index], deep = state.deepCheck.value)
            state.results[index] = current.copy(
                phase = result.status.toPhase(),
                detail = result.detail,
                error = result.error,
                durationMs = result.durationMs,
            )
        } catch (e: CancellationException) {
            state.results[index] = current.copy(phase = SourceHealthItem.Phase.Pending)
            throw e
        }
    }

    private fun markAbandonedChecks() {
        state.results.indices.forEach { index ->
            if (state.results[index].phase == SourceHealthItem.Phase.Running) {
                state.results[index] = state.results[index].copy(
                    phase = SourceHealthItem.Phase.Pending
                )
            }
        }
    }
}
