package my.noveldokusha

import android.content.Context
import android.content.Intent
import my.noveldoksuha.databaseexplorer.databaseSearch.DatabaseSearchActivity
import my.noveldoksuha.databaseexplorer.databaseSearch.DatabaseSearchExtras
import my.noveldokusha.features.chapterslist.ChaptersActivity
import my.noveldokusha.features.main.MainActivity
import my.noveldokusha.features.reader.ReaderActivity
import my.noveldokusha.globalsourcesearch.GlobalSourceSearchActivity
import my.noveldokusha.navigation.NavigationRoutes
import my.noveldokusha.settings.sources.SourceHealthActivity
import my.noveldokusha.sourceexplorer.SourceCatalogActivity
import my.noveldokusha.sourcefinder.SourceFinderActivity
import my.noveldokusha.settings.sources.ExtensionCatalogsActivity
import my.noveldokusha.feature.local_database.BookMetadata
import my.noveldokusha.webview.WebViewActivity
import javax.inject.Inject
import javax.inject.Singleton


@Singleton
class AppNavigationRoutes @Inject constructor() : NavigationRoutes {

    override fun main(context: Context): Intent {
        return Intent(context, MainActivity::class.java)
    }

    override fun reader(
        context: Context,
        bookUrl: String,
        chapterUrl: String,
        scrollToSpeakingItem: Boolean
    ): Intent {
        return ReaderActivity.IntentData(
            context,
            bookUrl = bookUrl,
            chapterUrl = chapterUrl,
            scrollToSpeakingItem = scrollToSpeakingItem
        )
    }

    override fun chapters(context: Context, bookMetadata: BookMetadata): Intent {
        return ChaptersActivity.IntentData(context, bookMetadata)
    }

    override fun databaseSearch(
        context: Context,
        input: String,
        databaseUrlBase: String
    ): Intent {
        return DatabaseSearchActivity.IntentData(
            context,
            DatabaseSearchExtras.Title(databaseBaseUrl = databaseUrlBase, title = input)
        )
    }

    override fun databaseSearch(
        context: Context,
        databaseBaseUrl: String
    ): Intent {
        return DatabaseSearchActivity.IntentData(
            context,
            DatabaseSearchExtras.Catalog(databaseBaseUrl = databaseBaseUrl)
        )
    }

    override fun sourceCatalog(
        context: Context,
        sourceBaseUrl: String,
    ): Intent {
        return SourceCatalogActivity
            .IntentData(context, sourceBaseUrl = sourceBaseUrl)
    }

    override fun sourceHealth(context: Context): Intent {
        return Intent(context, SourceHealthActivity::class.java)
    }

    override fun extensionCatalogs(context: Context): Intent {
        return Intent(context, ExtensionCatalogsActivity::class.java)
    }

    override fun sourceFinder(
        context: Context,
        bookUrl: String,
        bookTitle: String,
    ): Intent {
        return SourceFinderActivity.IntentData(context, bookUrl = bookUrl, bookTitle = bookTitle)
    }

    override fun globalSearch(
        context: Context,
        text: String,
    ): Intent {
        return GlobalSourceSearchActivity.IntentData(context, text)
    }

    override fun webView(context: Context, url: String): Intent {
        return WebViewActivity.IntentData(context, url = url)
    }

}

//@Singleton
//class AppNavigationRoutesViewModel @Inject constructor(
//    private val appNavigationRoutes: AppNavigationRoutes
//) : NavigationRouteViewModel(), NavigationRoutes by appNavigationRoutes