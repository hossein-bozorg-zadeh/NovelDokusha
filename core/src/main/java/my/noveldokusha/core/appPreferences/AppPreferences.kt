@file:Suppress("PropertyName")

package my.noveldokusha.core.appPreferences

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.preference.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import my.noveldokusha.core.LanguageCode
import my.noveldokusha.core.SharedPreference_Boolean
import my.noveldokusha.core.SharedPreference_Enum
import my.noveldokusha.core.SharedPreference_Float
import my.noveldokusha.core.SharedPreference_Int
import my.noveldokusha.core.SharedPreference_Serializable
import my.noveldokusha.core.SharedPreference_String
import my.noveldokusha.core.SharedPreference_StringSet
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class PreferencesBackup(
    val version: Int,
    val values: Map<String, PreferenceBackupEntry>,
)

@Serializable
internal data class PreferenceBackupEntry(
    val type: String,
    val value: JsonElement,
)

@Singleton
class AppPreferences @Inject constructor(
    @ApplicationContext val context: Context,
) {
    private val preferences = PreferenceManager.getDefaultSharedPreferences(context)
    private val preferencesChangeListeners =
        mutableSetOf<SharedPreferences.OnSharedPreferenceChangeListener>()

    val THEME_ID = object : Preference<PreferenceThemes>("THEME_ID") {
        override var value by SharedPreference_Enum(name, preferences, PreferenceThemes.Light) {
            enumValueOf(it)
        }
    }
    val THEME_FOLLOW_SYSTEM = object : Preference<Boolean>("THEME_FOLLOW_SYSTEM") {
        override var value by SharedPreference_Boolean(name, preferences, true)
    }
    val READER_FONT_SIZE = object : Preference<Float>("READER_FONT_SIZE") {
        override var value by SharedPreference_Float(name, preferences, 14f)
    }
    val READER_FONT_FAMILY = object : Preference<String>("READER_FONT_FAMILY") {
        override var value by SharedPreference_String(name, preferences, "serif")
    }
    val READER_TEXT_TO_SPEECH_VOICE_ID =
        object : Preference<String>("READER_TEXT_TO_SPEECH_VOICE_ID") {
            override var value by SharedPreference_String(name, preferences, "")
        }
    val READER_TEXT_TO_SPEECH_VOICE_SPEED =
        object : Preference<Float>("READER_TEXT_TO_SPEECH_VOICE_SPEED") {
            override var value by SharedPreference_Float(name, preferences, 1f)
        }
    val READER_TEXT_TO_SPEECH_VOICE_PITCH =
        object : Preference<Float>("READER_TEXT_TO_SPEECH_VOICE_PITCH") {
            override var value by SharedPreference_Float(name, preferences, 1f)
        }

    val READER_TEXT_TO_SPEECH_SAVED_PREDEFINED_LIST =
        object : Preference<List<VoicePredefineState>>(
            "READER_TEXT_TO_SPEECH_SAVED_PREDEFINED_LIST"
        ) {
            override var value by SharedPreference_Serializable<List<VoicePredefineState>>(
                name = name,
                sharedPreferences = preferences,
                defaultValue = listOf(),
                encode = { Json.encodeToString(it) },
                decode = { Json.decodeFromString(it) }
            )
        }

    val READER_SELECTABLE_TEXT = object : Preference<Boolean>("READER_SELECTABLE_TEXT") {
        override var value by SharedPreference_Boolean(name, preferences, false)
    }

    val READER_KEEP_SCREEN_ON = object : Preference<Boolean>("READER_KEEP_SCREEN_ON") {
        override var value by SharedPreference_Boolean(name, preferences, false)
    }

    val READER_FULL_SCREEN = object : Preference<Boolean>("READER_FULL_SCREEN") {
        override var value by SharedPreference_Boolean(name, preferences, true)
    }

    val CHAPTERS_SORT_ASCENDING = object : Preference<TernaryState>("CHAPTERS_SORT_ASCENDING") {
        override var value by SharedPreference_Enum(
            name,
            preferences,
            TernaryState.Active
        ) { enumValueOf(it) }
    }
    val SOURCES_LANGUAGES_ISO639_1 = object : Preference<Set<String>>("SOURCES_LANGUAGES") {
        override var value by SharedPreference_StringSet(
            name,
            preferences,
            setOf(LanguageCode.ENGLISH.iso639_1)
        )
    }
    val FINDER_SOURCES_PINNED = object : Preference<Set<String>>("FINDER_SOURCES_PINNED") {
        override var value by SharedPreference_StringSet(name, preferences, setOf())
    }
    val LIBRARY_FILTER_READ = object : Preference<TernaryState>("LIBRARY_FILTER_READ") {
        override var value by SharedPreference_Enum(
            name,
            preferences,
            TernaryState.Inactive
        ) { enumValueOf(it) }
    }
    val LIBRARY_SORT_LAST_READ = object : Preference<TernaryState>("LIBRARY_SORT_LAST_READ") {
        override var value by SharedPreference_Enum(
            name,
            preferences,
            TernaryState.Inverse
        ) { enumValueOf(it) }
    }
    val BOOKS_LIST_LAYOUT_MODE = object : Preference<ListLayoutMode>("BOOKS_LIST_LAYOUT_MODE") {
        override var value by SharedPreference_Enum(
            name,
            preferences,
            ListLayoutMode.VerticalGrid
        ) { enumValueOf(it) }
    }
    val GLOBAL_TRANSLATION_ENABLED = object : Preference<Boolean>("GLOBAL_TRANSLATION_ENABLED") {
        override var value by SharedPreference_Boolean(name, preferences, false)
    }
    val GLOBAL_TRANSLATION_PREFERRED_SOURCE =
        object : Preference<String>("GLOBAL_TRANSLATIOR_PREFERRED_SOURCE") {
            override var value by SharedPreference_String(name, preferences, "en")
        }
    val GLOBAL_TRANSLATION_PREFERRED_TARGET =
        object : Preference<String>("GLOBAL_TRANSLATION_PREFERRED_TARGET") {
            override var value by SharedPreference_String(name, preferences, "")
        }

    val GLOBAL_APP_UPDATER_CHECKER_ENABLED =
        object : Preference<Boolean>("GLOBAL_APP_UPDATER_CHECKER_ENABLED") {
            override var value by SharedPreference_Boolean(name, preferences, true)
        }

    val GLOBAL_APP_AUTOMATIC_LIBRARY_UPDATES_ENABLED =
        object : Preference<Boolean>("GLOBAL_APP_AUTOMATIC_LIBRARY_UPDATES_ENABLED") {
            override var value by SharedPreference_Boolean(name, preferences, true)
        }

    val GLOBAL_APP_AUTOMATIC_LIBRARY_UPDATES_INTERVAL_HOURS =
        object : Preference<Int>("GLOBAL_APP_AUTOMATIC_LIBRARY_UPDATES_INTERVAL_HOURS") {
            override var value by SharedPreference_Int(name, preferences, 24)
        }

    val GLOBAL_APP_AUTOMATIC_BACKUP_ENABLED =
        object : Preference<Boolean>("GLOBAL_APP_AUTOMATIC_BACKUP_ENABLED") {
            override var value by SharedPreference_Boolean(name, preferences, false)
        }

    /**
     * SAF tree URI of the folder automatic backups are written to. It is
     * device-local (the persisted permission does not survive a device move),
     * so it is excluded from preferences backups.
     */
    val GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI =
        object : Preference<String>("GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI") {
            override var value by SharedPreference_String(name, preferences, "")
        }

    val GLOBAL_APP_AUTOMATIC_BACKUP_INTERVAL_DAYS =
        object : Preference<Int>("GLOBAL_APP_AUTOMATIC_BACKUP_INTERVAL_DAYS") {
            override var value by SharedPreference_Int(name, preferences, 7)
        }


    @Deprecated("Removed", level = DeprecationLevel.HIDDEN)
    val LOCAL_SOURCES_URI_DIRECTORIES =
        object : Preference<Set<String>>("LOCAL_SOURCES_URI_DIRECTORIES") {
            override var value by SharedPreference_StringSet(name, preferences, setOf())
        }

    @Deprecated("Removed", level = DeprecationLevel.HIDDEN)
    val LIBRARY_SORT_READ = object : Preference<TernaryState>("LIBRARY_SORT_READ") {
        override var value by SharedPreference_Enum(
            name,
            preferences,
            TernaryState.Active
        ) { enumValueOf(it) }
    }

    abstract inner class Preference<T>(val name: String) {
        abstract var value: T
        fun flow() = toFlow(name) { value }.flowOn(Dispatchers.IO)
        fun state(scope: CoroutineScope) = toState(
            scope = scope, key = name, mapper = { value }, setter = { value = it }
        )
    }

    /**
     * Serializes the default SharedPreferences to JSON so backups can include
     * app settings (theme, reader, sorting, update intervals, ...).
     */
    fun exportPreferences(): String {
        val values = preferences.all.mapNotNull { (key, raw) ->
            if (key in BACKUP_EXCLUDED_KEYS) return@mapNotNull null
            val entry = when (raw) {
                is Boolean -> PreferenceBackupEntry(TYPE_BOOLEAN, JsonPrimitive(raw))
                is Float -> PreferenceBackupEntry(TYPE_FLOAT, JsonPrimitive(raw))
                is Int -> PreferenceBackupEntry(TYPE_INT, JsonPrimitive(raw))
                is Long -> PreferenceBackupEntry(TYPE_LONG, JsonPrimitive(raw))
                is String -> PreferenceBackupEntry(TYPE_STRING, JsonPrimitive(raw))
                is Set<*> -> PreferenceBackupEntry(
                    TYPE_STRING_SET,
                    JsonArray(raw.map { JsonPrimitive(it.toString()) })
                )

                else -> return@mapNotNull null
            }
            key to entry
        }.toMap()

        return Json.encodeToString(
            PreferencesBackup(
                version = BACKUP_VERSION,
                values = values
            )
        )
    }

    /**
     * Applies a preferences backup written by [exportPreferences]. All entries
     * are validated before anything is written. Throws [IllegalArgumentException]
     * if the payload is malformed or from an unsupported backup version.
     */
    fun restorePreferences(json: String) {
        val backup = Json.decodeFromString<PreferencesBackup>(json)
        require(backup.version == BACKUP_VERSION) {
            "Unsupported preferences backup version ${backup.version}"
        }

        val decoded = backup.values.map { (key, entry) -> key to decodePreference(entry) }
        val editor = preferences.edit()
        decoded.forEach { (key, value) ->
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Float -> editor.putFloat(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is String -> editor.putString(key, value)
                is Set<*> -> editor.putStringSet(key, value.map { it.toString() }.toSet())
            }
        }
        editor.apply()
    }

    private fun decodePreference(entry: PreferenceBackupEntry): Any {
        val primitive = entry.value as? JsonPrimitive
        return when (entry.type) {
            TYPE_BOOLEAN -> primitive?.booleanOrNull
                ?: throw IllegalArgumentException("Invalid boolean preference")
            TYPE_FLOAT -> primitive?.floatOrNull
                ?: throw IllegalArgumentException("Invalid float preference")
            TYPE_INT -> primitive?.intOrNull
                ?: throw IllegalArgumentException("Invalid int preference")
            TYPE_LONG -> primitive?.longOrNull
                ?: throw IllegalArgumentException("Invalid long preference")
            TYPE_STRING -> primitive?.content
                ?: throw IllegalArgumentException("Invalid string preference")
            TYPE_STRING_SET -> {
                val array = entry.value as? JsonArray
                    ?: throw IllegalArgumentException("Invalid string set preference")
                array.map { element ->
                    (element as? JsonPrimitive)?.content
                        ?: throw IllegalArgumentException("Invalid string set entry")
                }.toSet()
            }

            else -> throw IllegalArgumentException("Unknown preference type ${entry.type}")
        }
    }

    companion object {
        const val PREFERENCES_BACKUP_FILE_NAME = "preferences.json"
        private const val BACKUP_VERSION = 1
        private const val TYPE_BOOLEAN = "boolean"
        private const val TYPE_FLOAT = "float"
        private const val TYPE_INT = "int"
        private const val TYPE_LONG = "long"
        private const val TYPE_STRING = "string"
        private const val TYPE_STRING_SET = "stringSet"

        private val BACKUP_EXCLUDED_KEYS = setOf(
            "GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI",
        )
    }

    /**
     * Given a key, returns a flow of values of the mapper if that key preference
     * had any change.
     * Notice: will always return an initial value.
     */
    private fun <T> toFlow(key: String, mapper: (String) -> T): Flow<T> {
        val flow = MutableStateFlow(mapper(key))
        val scope = CoroutineScope(Dispatchers.Default)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, vkey ->
            if (key == vkey)
                scope.launch { flow.value = mapper(vkey) }
        }

        return flow
            .onSubscription {
                preferencesChangeListeners.add(listener)
                preferences.registerOnSharedPreferenceChangeListener(listener)
            }.onCompletion {
                preferencesChangeListeners.remove(listener)
                preferences.unregisterOnSharedPreferenceChangeListener(listener)
            }.flowOn(Dispatchers.Default)
    }

    /**
     * This custom implementation has probably some details wrong
     * Use only OUTSIDE of composable scope (e.g. viewModel)
     */
    private fun <T> toState(
        scope: CoroutineScope,
        key: String,
        mapper: (String) -> T,
        setter: (T) -> Unit
    ): MutableState<T> = object : MutableState<T> {

        private val internalValue = mutableStateOf(mapper(key))
        override var value: T
            get() = internalValue.value
            set(newValue) {
                if (internalValue.value != newValue) {
                    setter(newValue)
                }
            }

        init {
            scope.launch(Dispatchers.IO) {
                toFlow(key, mapper).collect {
                    withContext(Dispatchers.Main) {
                        internalValue.value = it
                    }
                }
            }
        }

        override fun component1(): T = value
        override fun component2() = ::value::set
    }
}