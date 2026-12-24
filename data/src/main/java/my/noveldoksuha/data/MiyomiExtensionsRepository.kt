package my.noveldoksuha.data

import android.content.Context
import androidx.annotation.Keep
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldokusha.core.Response
import my.noveldokusha.network.NetworkClient
import my.noveldokusha.network.toJson
import my.noveldokusha.network.tryConnect
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A directory entry from miyomi.app. miyomi does not host chapters itself: it
 * introduces external extension lists (LNReader, Shosetsu, Dantotsu,
 * Mangayomi, …). The finder shows these lists so users know where compatible
 * extensions live; the actual search/merge runs on the app's native sources.
 */
@Keep
data class ExtensionCatalog(
    val id: String,
    val name: String,
    val slug: String,
    val shortDescription: String,
    val description: String,
    val manualUrl: String?,
    val repoUrl: String?,
    val iconUrl: String?,
    val types: List<String>,
    val language: String?,
    val compatibleWith: List<String>,
) {
    val homepageUrl: String?
        get() = repoUrl?.takeIf { it.isNotBlank() }
            ?: manualUrl?.takeIf { it.isNotBlank() }
    val importUrl: String?
        get() = manualUrl?.takeIf { it.isNotBlank() }
}

@Singleton
class MiyomiExtensionsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val networkClient: NetworkClient,
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val gson = Gson()
    private val listType = TypeToken.getParameterized(
        List::class.java,
        ExtensionCatalog::class.java,
    ).type

    /** Cached catalog from the last refresh, or the bundled directory snapshot. */
    fun cached(): List<ExtensionCatalog> {
        val raw = prefs.getString(KEY_CATALOGS, null)
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching { gson.fromJson<List<ExtensionCatalog>>(raw, listType) }
                .getOrNull()
            if (!parsed.isNullOrEmpty()) return parsed
        }
        return bundledDefaults
    }

    fun lastUpdated(): Long = prefs.getLong(KEY_UPDATED_AT, 0L)

    /** Refreshes the directory from miyomi.app, keeping the cache if it fails. */
    suspend fun refresh(): Response<List<ExtensionCatalog>> = withContext(Dispatchers.Default) {
        tryConnect("miyomi.app extension directory") {
            val body = networkClient.get(API_URL).use { it.toJson() }
            val catalogs = parseCatalogs(body.toString())
            if (catalogs.isEmpty()) throw IllegalStateException("No novel extension lists found")
            persist(catalogs)
            catalogs
        }
    }

    suspend fun load(forceRefresh: Boolean): Response<List<ExtensionCatalog>> {
        if (forceRefresh) return refresh()
        val cached = cached()
        return if (cached.isNotEmpty()) Response.Success(cached) else refresh()
    }

    private fun persist(catalogs: List<ExtensionCatalog>) {
        prefs.edit()
            .putString(KEY_CATALOGS, gson.toJson(catalogs))
            .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
            .apply()
    }

    companion object {
        const val API_URL = "https://miyomi.app/api/extensions"
        private const val PREFS_NAME = "miyomi_extensions"
        private const val KEY_CATALOGS = "catalogs"
        private const val KEY_UPDATED_AT = "updated_at"

        private val novelTypes = setOf("novel", "light novel")

        internal fun parseCatalogs(json: String): List<ExtensionCatalog> {
            val root = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return emptyList()
            val data = if (root.isJsonArray) root.asJsonArray else
                root.takeIf { it.isJsonObject }?.asJsonObject?.get("data")
                    ?.takeIf { it.isJsonArray }?.asJsonArray
                    ?: return emptyList()

            return data.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                val obj = element.asJsonObject
                val types = obj.get("types")?.takeIf { it.isJsonArray }?.asJsonArray
                    ?.mapNotNull { t -> t.takeIf { it.isJsonPrimitive }?.asString }
                    .orEmpty()
                if (types.none { it.trim().lowercase() in novelTypes }) return@mapNotNull null
                val name = obj.str("name")?.trim().orEmpty()
                val id = obj.str("id") ?: return@mapNotNull null
                if (name.isBlank()) return@mapNotNull null
                ExtensionCatalog(
                    id = id,
                    name = name,
                    slug = obj.str("slug").orEmpty(),
                    shortDescription = obj.str("shortDescription")?.trim().orEmpty(),
                    description = obj.str("description")?.trim().orEmpty(),
                    manualUrl = obj.str("manualUrl")?.trim()?.takeIf { it.isNotBlank() },
                    repoUrl = obj.str("repoUrl")?.trim()?.takeIf { it.isNotBlank() },
                    iconUrl = obj.str("iconUrl")?.trim()?.takeIf { it.isNotBlank() },
                    types = types,
                    language = obj.str("language")?.takeIf { it.isNotBlank() },
                    compatibleWith = obj.get("compatibleWith")?.takeIf { it.isJsonArray }?.asJsonArray
                        ?.mapNotNull { t -> t.takeIf { it.isJsonPrimitive }?.asString }
                        .orEmpty(),
                )
            }.distinctBy { it.id }
        }

        private fun com.google.gson.JsonObject.str(key: String): String? =
            get(key)?.takeIf { it.isJsonPrimitive }?.asString

        /** Snapshot of the novel/light-novel lists in miyomi.app used before the first refresh. */
        internal val bundledDefaults = listOf(
        ExtensionCatalog(
            id = "ca67c09b-c422-41d1-a054-a6bc1bdfc4d1",
            name = "Bunori Extension",
            slug = "bunori-extension",
            shortDescription = "Bunori Extensions is the official extension repository for Bunori, providing WebAssembly-based source extensions for discovering and reading online novels across supported platforms.",
            description = "Bunori Extensions is the official extension repository for the Bunori ecosystem. It provides source crawlers that extend Bunori with additional online novel sources and are distributed as lightweight `.bext` packages.\n\nThe extensions are written in Rust and compiled to WebAssembly, allowing them to run across supported Bunori environments such as Android, desktop applications, and command-line clients. The repository also provides reusable templates, developer tooling, automated testing, and GitHub Actions workflows for building and publishing extension packages.\n\nExtensions are distributed through a repository index that can be added to compatible Bunori applications. The project is released under the GPL-3.0 license and is maintained as part of the wider Bunori open-source ecosystem.",
            manualUrl = "https://bunoriapp.github.io/extensions/index.min.json",
            repoUrl = "https://github.com/bunoriapp/extensions",
            iconUrl = "https://avatars.githubusercontent.com/u/325751771?v=4",
            types = listOf("Light Novel"),
            language = "all",
            compatibleWith = listOf("Bunori"),
        ),
        ExtensionCatalog(
            id = "cd9d521e-f032-45f7-909a-23b539f70d5a",
            name = "Dantotsu Novel Extensions",
            slug = "dantotsu-novel-extensions",
            shortDescription = "Extensions for light novel sources in Dantotsu.",
            description = "a",
            manualUrl = "https://raw.githubusercontent.com/dannovels/novel-extensions/repo/index.min.json",
            repoUrl = "https://github.com/dannovels/novel-extensions",
            iconUrl = "https://github.com/dannovels.png",
            types = listOf("Novel"),
            language = "all",
            compatibleWith = listOf(),
        ),
        ExtensionCatalog(
            id = "e547363d-0b23-4a8b-9d51-e7598ac892d7",
            name = "IReader-extensions",
            slug = "ireader-extensions",
            shortDescription = "Extension catalogues for the IReader app.",
            description = "You could also just, \nGo to Settings → Repository →\nTap + (Add) →\nSelect \"Quick Add Popular Repo\" →\nChoose IReader (Official) → Save.\nRepeat and also add LNReader for more sources",
            manualUrl = "https://raw.githubusercontent.com/IReaderorg/IReader-extensions/repov2/index.min.json",
            repoUrl = "https://github.com/IReaderorg/IReader-extensions",
            iconUrl = "https://avatars.githubusercontent.com/u/106381641?v=4",
            types = listOf("Light Novel"),
            language = "all",
            compatibleWith = listOf("IReader"),
        ),
        ExtensionCatalog(
            id = "957de545-31dd-4b73-b423-61daa48afd20",
            name = "Inkstone",
            slug = "inkstone",
            shortDescription = "Community extension registry for Boundless Reader, Boundless Player, and Sumizuri.",
            description = "Inkstone is a free, open-source catalog of community-made add-ons, not a reader or streaming app. Setup is documented for Boundless Reader, Boundless Player, and Sumizuri. Individual sources depend on the app and version: Boundless Reader is for manga, comics, and novels; Inkstone documents video extensions for Sumizuri, and video playback in Boundless Player can vary. Inkstone does not host the comics, novels, or videos itself.",
            manualUrl = null,
            repoUrl = "https://github.com/realinkstone/inkstone-extensions",
            iconUrl = "https://avatars.githubusercontent.com/u/320294583?v=4",
            types = listOf("Manga", "Light Novel", "Anime"),
            language = "all",
            compatibleWith = listOf("Sumizuri", "Boundless Reader", "Boundless Player"),
        ),
        ExtensionCatalog(
            id = "fe225410-db9b-49c0-b94d-e3f5201f56d8",
            name = "LNCrawlerSources",
            slug = "lncrawlersources",
            shortDescription = "Discontinued: the old LNCrawler source system. For current Bunori versions, use the official Bunori Extensions repository linked on this page.",
            description = "LNCrawlerSources is the legacy source repository for older LNCrawler builds. Bunori no longer supports this extension format. For current Bunori versions, use [Bunori Extensions](https://github.com/bunoriapp/extensions), the official WebAssembly extension repository. The legacy GitHub link is kept for reference only.",
            manualUrl = null,
            repoUrl = "https://github.com/bunoriapp/LNCrawlerSources",
            iconUrl = "https://avatars.githubusercontent.com/u/325751771?v=4",
            types = listOf("Light Novel"),
            language = "all",
            compatibleWith = listOf("LN"),
        ),
        ExtensionCatalog(
            id = "bb0fe13c-bad4-4eca-8a11-a72424bdcd4b",
            name = "LNReader Plugins",
            slug = "lnreader-plugins",
            shortDescription = "Community-driven plugin repository for LNReader.",
            description = "",
            manualUrl = "https://raw.githubusercontent.com/LNReader/lnreader-plugins/plugins/v3.0.0/.dist/plugins.min.json",
            repoUrl = "https://github.com/LNReader/lnreader-plugins",
            iconUrl = "https://github.com/LNReader.png",
            types = listOf("Light Novel"),
            language = "all",
            compatibleWith = listOf("IReader", "LN Reader", "tsundoku", "hayai", "AnymeX", "Kitsu-X", "OtakuWorld", "Nekoyomi", "LNReader", "Nekori", "Bunori", "Editotsu"),
        ),
        ExtensionCatalog(
            id = "9f14868e-642c-453f-92f7-6a0bbb65d0d0",
            name = "Mally",
            slug = "mally",
            shortDescription = "A repo for mangayomi that gets tested regularly.",
            description = "This repository contains the available javascript extension catalogues for the Mangayomi app.",
            manualUrl = "https://raw.githubusercontent.com/Mallyd11/mangayomi-anime-extensions/main/index.json",
            repoUrl = "https://github.com/Mallyd11/mangayomi-anime-extensions",
            iconUrl = "https://avatars.githubusercontent.com/u/267393023?v=4",
            types = listOf("Anime", "Manga", "Light Novel"),
            language = "all",
            compatibleWith = listOf("Mangayomi", "Zenbu", "Foxlations", "DeepSync", "Mangayomi Forked", "Zangetsu"),
        ),
        ExtensionCatalog(
            id = "89083495-a081-4c23-b6aa-1e1e58ac0d13",
            name = "Mangayomi Extensions (tympanicblock61)",
            slug = "mangayomi-extensions-tympanicblock61",
            shortDescription = "Independent Mangayomi repository with manga, anime, and light novel indexes.",
            description = "",
            manualUrl = "https://raw.githubusercontent.com/tympanicblock61/mangayomi-extensions/main/index.json",
            repoUrl = "https://github.com/tympanicblock61/mangayomi-extensions",
            iconUrl = null,
            types = listOf("Manga", "Light Novel"),
            language = "all",
            compatibleWith = listOf("DeepSync", "Mangayomi", "Zenbu", "Foxlations", "Mangayomi Forked", "Zangetsu"),
        ),
        ExtensionCatalog(
            id = "2f79e51c-0500-4fef-91c0-4e905d663722",
            name = "Mangayomi Forked Extensions",
            slug = "mangayomi-forked-extensions",
            shortDescription = "Companion manga, anime and light-novel catalogs maintained by the unofficial Mangayomi fork. Individual providers are not security-audited.",
            description = "The companion repository linked by Mangayomi Forked. Its manga, anime and light-novel indexes were checked and parse as JSON. Provider code was not individually reviewed or run. This listing links to the project for reference and does not include automatic installation. Compatibility is listed for Mangayomi Forked only.",
            manualUrl = null,
            repoUrl = "https://github.com/mangayomi-forked/mangayomi-extensions",
            iconUrl = "https://raw.githubusercontent.com/mangayomi-forked/mangayomi-forked/550b992633c77ec8c55ce8052ce6b36338b502df/assets/app_icons/icon_fork.png",
            types = listOf("Anime", "Manga", "Light Novel"),
            language = "all",
            compatibleWith = listOf("Mangayomi Forked"),
        ),
        ExtensionCatalog(
            id = "dec16d1d-c4b4-4a1e-a858-7706386b54f5",
            name = "Novel Sourcery",
            slug = "novel-sourcery",
            shortDescription = "Extension store for Tsundoku and variants.",
            description = "",
            manualUrl = "https://github.com/novelsourcery/extensions/raw/repo/index.pb",
            repoUrl = "https://github.com/NovelSourcery/extensions",
            iconUrl = "https://avatars.githubusercontent.com/u/263240799?v=4",
            types = listOf("Light Novel"),
            language = "all",
            compatibleWith = listOf("Tadami", "tsundoku", "Kototoro", "Kitsu-X", "OtakuWorld", "Nekoyomi", "Tsundoku", "DropSauce", "AnymeX"),
        ),
        ExtensionCatalog(
            id = "d43ccdcf-0d50-4212-8a94-4f8cf5088c79",
            name = "Novel-Compat Shosetsu",
            slug = "novel-compat-shosetsu",
            shortDescription = "Light novel sources for Tsundoku through its Shosetsu compatibility support.",
            description = "",
            manualUrl = "https://raw.githubusercontent.com/wasu-code/novel-compat-shosetsu/repo/index.min.json",
            repoUrl = "https://github.com/wasu-code/novel-compat-shosetsu",
            iconUrl = null,
            types = listOf("Light Novel"),
            language = "all",
            compatibleWith = listOf(),
        ),
        ExtensionCatalog(
            id = "0a2364e6-9e9a-42b4-a47c-97a47175019a",
            name = "Shosetsu Extensions",
            slug = "shosetsu-extensions",
            shortDescription = "Extension index for the Shosetsu light novel reader.",
            description = "",
            manualUrl = "https://jobobby04.github.io/ShosetsuExtensions/master/index.json",
            repoUrl = "https://github.com/jobobby04/ShosetsuExtensions",
            iconUrl = null,
            types = listOf("Light Novel"),
            language = "all",
            compatibleWith = listOf("Shosetsu"),
        ),
        ExtensionCatalog(
            id = "8f35c658-78fe-4170-8b4f-e91f2c2fe663",
            name = "Swakshan",
            slug = "swakshans-repo",
            shortDescription = "Extensions for Mangayomi",
            description = "This repository contains the available javascript extension catalogues for the Mangayomi app.",
            manualUrl = "https://raw.githubusercontent.com/Swakshan/mangayomi-swak-extensions/refs/heads/main/index.json",
            repoUrl = "https://github.com/Swakshan/mangayomi-swak-extensions",
            iconUrl = "https://avatars.githubusercontent.com/u/56347042?s=96&v=4",
            types = listOf("Anime", "Manga", "Light Novel"),
            language = "all",
            compatibleWith = listOf("mangayomi", "Dartotsu", "Mangayomi", "Zenbu", "Foxlations", "DeepSync", "Mangayomi Forked", "Zangetsu"),
        ),
        ExtensionCatalog(
            id = "3469589d-a4ad-4211-8397-adeeb878344e",
            name = "m2k3a",
            slug = "m2k3a",
            shortDescription = "Abandoned Mangayomi extension repository. The original repository and all install feeds are unavailable.",
            description = "This repository provided manga, anime, and novel extension catalogues for Mangayomi. The original GitHub repository and all three install feeds are no longer publicly available. No official replacement has been verified.",
            manualUrl = null,
            repoUrl = null,
            iconUrl = "https://github.com/m2k3a.png",
            types = listOf("Manga", "Anime", "Light Novel"),
            language = "all",
            compatibleWith = listOf("mangayomi", "Dartotsu", "Mangayomi", "Zenbu", "Foxlations", "DeepSync", "Mangayomi Forked", "Zangetsu"),
        ),
        )
    }
}
