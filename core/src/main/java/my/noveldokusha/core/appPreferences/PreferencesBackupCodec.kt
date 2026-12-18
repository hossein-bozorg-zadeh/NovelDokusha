package my.noveldokusha.core.appPreferences

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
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

/**
 * Pure JSON codec for the optional `preferences.json` backup entry.
 *
 * Device-local keys (the automatic backup folder URI, whose SAF permission
 * cannot follow the backup to another device) are neither exported nor
 * restored. Decoding validates every entry before returning anything so a
 * malformed archive cannot partially overwrite settings.
 */
internal object PreferencesBackupCodec {
    const val CURRENT_VERSION = 1

    private val EXCLUDED_KEYS = setOf("GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI")

    private const val TYPE_BOOLEAN = "boolean"
    private const val TYPE_FLOAT = "float"
    private const val TYPE_INT = "int"
    private const val TYPE_LONG = "long"
    private const val TYPE_STRING = "string"
    private const val TYPE_STRING_SET = "stringSet"

    fun encode(values: Map<String, *>): String {
        val entries = values.mapNotNull { (key, raw) ->
            if (key in EXCLUDED_KEYS) return@mapNotNull null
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
                version = CURRENT_VERSION,
                values = entries,
            )
        )
    }

    fun decode(json: String): Map<String, Any> {
        val backup = try {
            Json.decodeFromString<PreferencesBackup>(json)
        } catch (e: SerializationException) {
            throw IllegalArgumentException("Invalid preferences backup", e)
        }
        require(backup.version == CURRENT_VERSION) {
            "Unsupported preferences backup version ${backup.version}"
        }

        val decoded = LinkedHashMap<String, Any>()
        backup.values.forEach { (key, entry) ->
            if (key !in EXCLUDED_KEYS) {
                decoded[key] = decodePreference(key, entry)
            }
        }
        return decoded
    }

    private fun decodePreference(key: String, entry: PreferenceBackupEntry): Any {
        fun invalid(expected: String): Nothing =
            throw IllegalArgumentException("Invalid $expected preference for $key")

        return when (entry.type) {
            TYPE_BOOLEAN -> (entry.value as? JsonPrimitive)
                ?.takeUnless { it.isString }
                ?.booleanOrNull ?: invalid(TYPE_BOOLEAN)

            TYPE_FLOAT -> (entry.value as? JsonPrimitive)
                ?.takeUnless { it.isString }
                ?.floatOrNull ?: invalid(TYPE_FLOAT)

            TYPE_INT -> (entry.value as? JsonPrimitive)
                ?.takeUnless { it.isString }
                ?.intOrNull ?: invalid(TYPE_INT)

            TYPE_LONG -> (entry.value as? JsonPrimitive)
                ?.takeUnless { it.isString }
                ?.longOrNull ?: invalid(TYPE_LONG)

            TYPE_STRING -> (entry.value as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.content ?: invalid(TYPE_STRING)

            TYPE_STRING_SET -> {
                val array = entry.value as? JsonArray ?: invalid(TYPE_STRING_SET)
                array.mapTo(LinkedHashSet()) { element ->
                    (element as? JsonPrimitive)
                        ?.takeIf { it.isString }
                        ?.content ?: invalid(TYPE_STRING_SET)
                }
            }

            else -> throw IllegalArgumentException(
                "Unknown preference type ${entry.type} for $key"
            )
        }
    }
}
