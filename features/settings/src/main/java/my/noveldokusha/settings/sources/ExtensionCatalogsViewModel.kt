package my.noveldokusha.settings.sources

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import my.noveldoksuha.coreui.BaseViewModel
import my.noveldoksuha.data.ExtensionCatalog
import my.noveldoksuha.data.MiyomiExtensionsRepository
import javax.inject.Inject

@HiltViewModel
internal class ExtensionCatalogsViewModel @Inject constructor(
    private val repository: MiyomiExtensionsRepository,
) : BaseViewModel() {
    val catalogs = mutableStateListOf<ExtensionCatalog>()
    val isRefreshing = mutableStateOf(false)
    val error = mutableStateOf("")
    val updatedAt = mutableLongStateOf(0L)

    init {
        val cached = repository.cached()
        catalogs.addAll(cached)
        updatedAt.longValue = repository.lastUpdated()
    }

    fun refresh() {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            error.value = ""
            repository.refresh()
                .onSuccess { list ->
                    catalogs.clear()
                    catalogs.addAll(list)
                    updatedAt.longValue = repository.lastUpdated()
                }
                .onError { error.value = it.message }
            isRefreshing.value = false
        }
    }

    fun clearError() {
        error.value = ""
    }
}
