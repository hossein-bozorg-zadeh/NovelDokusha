package my.noveldokusha.settings.sources

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import dagger.hilt.android.AndroidEntryPoint
import my.noveldoksuha.coreui.BaseActivity
import my.noveldoksuha.coreui.theme.Theme

/**
 * Shows the novel/light-novel extension lists introduced by miyomi.app.
 * miyomi is a directory, not a source; the user can refresh the directory,
 * open each list's page or copy its URL.
 */
@AndroidEntryPoint
class ExtensionCatalogsActivity : BaseActivity() {

    private val viewModel by viewModels<ExtensionCatalogsViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            Theme(themeProvider = themeProvider) {
                ExtensionCatalogsScreen(
                    catalogs = viewModel.catalogs,
                    isRefreshing = viewModel.isRefreshing.value,
                    error = viewModel.error.value,
                    updatedAt = viewModel.updatedAt.longValue,
                    onRefresh = viewModel::refresh,
                    onDismissError = viewModel::clearError,
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                )
            }
        }
    }
}
