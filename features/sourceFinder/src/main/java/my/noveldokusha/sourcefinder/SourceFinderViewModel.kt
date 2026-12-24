package my.noveldokusha.sourcefinder

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import my.noveldoksuha.coreui.BaseViewModel
import my.noveldoksuha.data.MergePreview
import my.noveldoksuha.data.SourceMergeRepository
import my.noveldoksuha.data.SourceSearchHit
import my.noveldokusha.core.utils.StateExtra_String
import my.noveldokusha.scraper.Scraper
import javax.inject.Inject

internal interface SourceFinderStateBundle {
    val bookUrl: String
    val bookTitle: String
}

internal data class MergedSourceRow(
    val sourceId: String,
    val nameStrId: Int?,
    val sourceBookUrl: String,
)

@HiltViewModel
internal class SourceFinderViewModel @Inject constructor(
    state: SavedStateHandle,
    private val mergeRepository: SourceMergeRepository,
    private val scraper: Scraper,
    @ApplicationContext private val context: Context,
) : BaseViewModel(), SourceFinderStateBundle {
    override val bookUrl by StateExtra_String(state)
    override val bookTitle by StateExtra_String(state)

    val query = MutableStateFlow(bookTitle)
    val isSearching = MutableStateFlow(false)
    val hasSearched = MutableStateFlow(false)
    private val _hits = MutableStateFlow<List<SourceSearchHit>>(emptyList())
    val hits: StateFlow<List<SourceSearchHit>> = _hits.asStateFlow()
    private val _mergedSources = MutableStateFlow<List<MergedSourceRow>>(emptyList())
    val mergedSources: StateFlow<List<MergedSourceRow>> = _mergedSources.asStateFlow()
    val preview = MutableStateFlow<MergePreview?>(null)
    val previewingKey = MutableStateFlow<String?>(null)
    val isApplying = MutableStateFlow(false)
    val mergeApplied = MutableStateFlow(false)
    val message = MutableStateFlow("")

    private var searchJob: Job? = null

    init {
        refreshBindings()
        search()
    }

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun search() {
        val title = query.value.trim()
        if (title.isBlank()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            isSearching.value = true
            hasSearched.value = false
            _hits.value = emptyList()
            runCatching {
                mergeRepository.search(title = title, excludeBookUrl = bookUrl)
            }.onSuccess { results ->
                _hits.value = results
            }.onFailure {
                if (it is CancellationException) throw it
                message.value = context.getString(R.string.error_loading)
            }
            isSearching.value = false
            hasSearched.value = true
        }
    }

    fun refreshBindings() {
        viewModelScope.launch {
            val bindings = runCatching { mergeRepository.sourcesForBook(bookUrl) }.getOrDefault(emptyList())
            _mergedSources.value = bindings.map { binding ->
                MergedSourceRow(
                    sourceId = binding.sourceId,
                    nameStrId = scraper.sourcesList
                        .firstOrNull { it.id == binding.sourceId }
                        ?.nameStrId,
                    sourceBookUrl = binding.sourceBookUrl,
                )
            }
        }
    }

    fun requestMerge(hit: SourceSearchHit) {
        val key = hit.book.url
        if (previewingKey.value != null || isApplying.value) return
        previewingKey.value = key
        viewModelScope.launch {
            runCatching { mergeRepository.previewMerge(bookUrl, hit) }
                .onSuccess { response ->
                    response.onSuccess { preview.value = it }
                        .onError {
                            message.value = context.getString(
                                R.string.source_finder_preview_failed,
                                it.message,
                            )
                        }
                }
                .onFailure {
                    message.value = context.getString(
                        R.string.source_finder_preview_failed,
                        it.message.orEmpty(),
                    )
                }
            previewingKey.value = null
        }
    }

    fun cancelPreview() {
        if (isApplying.value) return
        preview.value = null
    }

    fun approveMerge() {
        val current = preview.value ?: return
        if (isApplying.value) return
        isApplying.value = true
        viewModelScope.launch {
            runCatching { mergeRepository.applyMerge(bookUrl, current) }
                .onSuccess { response ->
                    response.onSuccess { application ->
                        message.value = context.getString(
                            R.string.source_finder_merge_applied,
                            application.newCount,
                            application.matchedCount,
                            context.getString(application.sourceNameStrId),
                        )
                        preview.value = null
                        mergeApplied.value = true
                        refreshBindings()
                    }.onError {
                        message.value = context.getString(
                            R.string.source_finder_merge_failed,
                            it.message,
                        )
                    }
                }
                .onFailure {
                    message.value = context.getString(
                        R.string.source_finder_merge_failed,
                        it.message.orEmpty(),
                    )
                }
            isApplying.value = false
        }
    }

    fun clearMessage() {
        message.value = ""
    }
}
