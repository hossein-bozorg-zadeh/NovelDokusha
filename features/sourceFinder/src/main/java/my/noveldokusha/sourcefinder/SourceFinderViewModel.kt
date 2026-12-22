package my.noveldokusha.sourcefinder

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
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

    val query = mutableStateOf(bookTitle)
    val isSearching = mutableStateOf(false)
    val hasSearched = mutableStateOf(false)
    val hits = mutableStateListOf<SourceSearchHit>()
    val mergedSources = mutableStateListOf<MergedSourceRow>()
    val preview = mutableStateOf<MergePreview?>(null)
    val previewingKey = mutableStateOf<String?>(null)
    val isApplying = mutableStateOf(false)
    val mergeApplied = mutableStateOf(false)
    val message = mutableStateOf("")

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
            hits.clear()
            runCatching {
                mergeRepository.search(title = title, excludeBookUrl = bookUrl)
            }.onSuccess { results ->
                hits.addAll(results)
            }.onFailure {
                message.value = context.getString(R.string.error_loading)
            }
            isSearching.value = false
            hasSearched.value = true
        }
    }

    fun refreshBindings() {
        viewModelScope.launch {
            val bindings = runCatching { mergeRepository.sourcesForBook(bookUrl) }.getOrDefault(emptyList())
            mergedSources.clear()
            mergedSources.addAll(
                bindings.map { binding ->
                    MergedSourceRow(
                        sourceId = binding.sourceId,
                        nameStrId = scraper.sourcesList
                            .firstOrNull { it.id == binding.sourceId }
                            ?.nameStrId,
                        sourceBookUrl = binding.sourceBookUrl,
                    )
                }
            )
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
