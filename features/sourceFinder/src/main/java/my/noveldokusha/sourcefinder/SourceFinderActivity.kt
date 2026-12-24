package my.noveldokusha.sourcefinder

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import dagger.hilt.android.AndroidEntryPoint
import my.noveldoksuha.coreui.BaseActivity
import my.noveldoksuha.coreui.theme.Theme
import my.noveldokusha.core.utils.Extra_String
import my.noveldokusha.navigation.NavigationRoutes
import javax.inject.Inject

@AndroidEntryPoint
class SourceFinderActivity : BaseActivity() {
    class IntentData : Intent, SourceFinderStateBundle {
        override var bookUrl by Extra_String()
        override var bookTitle by Extra_String()

        constructor(intent: Intent) : super(intent)
        constructor(ctx: Context, bookUrl: String, bookTitle: String) : super(
            ctx,
            SourceFinderActivity::class.java
        ) {
            this.bookUrl = bookUrl
            this.bookTitle = bookTitle
        }
    }

    @Inject
    internal lateinit var navigationRoutes: NavigationRoutes

    private val viewModel by viewModels<SourceFinderViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            viewModel.mergeApplied
                .filter { it }
                .collect { setResult(RESULT_OK) }
        }

        setContent {
            Theme(themeProvider = themeProvider) {
                val query by viewModel.query.collectAsState()
                val isSearching by viewModel.isSearching.collectAsState()
                val hasSearched by viewModel.hasSearched.collectAsState()
                val hits by viewModel.hits.collectAsState()
                val mergedSources by viewModel.mergedSources.collectAsState()
                val preview by viewModel.preview.collectAsState()
                val previewingKey by viewModel.previewingKey.collectAsState()
                val isApplying by viewModel.isApplying.collectAsState()
                val message by viewModel.message.collectAsState()
                SourceFinderScreen(
                    bookTitle = viewModel.bookTitle,
                    query = query,
                    isSearching = isSearching,
                    hasSearched = hasSearched,
                    hits = hits,
                    mergedSources = mergedSources,
                    preview = preview,
                    previewingKey = previewingKey,
                    isApplying = isApplying,
                    message = message,
                    onQueryChange = viewModel::onQueryChange,
                    onSearch = viewModel::search,
                    onRequestMerge = viewModel::requestMerge,
                    onCancelPreview = viewModel::cancelPreview,
                    onApproveMerge = viewModel::approveMerge,
                    onMessageConsumed = viewModel::clearMessage,
                    onOpenExtensions = {
                        startActivity(navigationRoutes.extensionCatalogs(this))
                    },
                    onPressBack = { onBackPressedDispatcher.onBackPressed() },
                )
            }
        }
    }
}
