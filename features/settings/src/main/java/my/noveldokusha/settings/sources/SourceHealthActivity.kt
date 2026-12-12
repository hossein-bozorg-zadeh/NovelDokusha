package my.noveldokusha.settings.sources

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import dagger.hilt.android.AndroidEntryPoint
import my.noveldoksuha.coreui.BaseActivity
import my.noveldoksuha.coreui.theme.Theme

/**
 * Runs the same catalog/TOC/chapter calls the app uses and shows one row per
 * source, so a broken parser is visible before a user hits it in a book.
 */
@AndroidEntryPoint
class SourceHealthActivity : BaseActivity() {

    private val viewModel by viewModels<SourceHealthViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            Theme(themeProvider = themeProvider) {
                SourceHealthScreen(
                    state = viewModel.state,
                    onRunAll = viewModel::runAll,
                    onStop = viewModel::stop,
                    onRetry = viewModel::retry,
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                )
            }
        }
    }
}
