package my.noveldokusha.core.appPreferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class PreferencesBackupCodecTest {

    @Test
    fun `round trips every supported preference type`() {
        val source = mapOf(
            "THEME_ID" to "Dark",
            "THEME_FOLLOW_SYSTEM" to true,
            "READER_FONT_SIZE" to 16.5f,
            "GLOBAL_APP_AUTOMATIC_LIBRARY_UPDATES_INTERVAL_HOURS" to 24,
            "LONG_VALUE" to 1700000000000L,
            "SOURCES_LANGUAGES" to setOf("en", "ja"),
            "GLOBAL_APP_AUTOMATIC_BACKUP_INCLUDE_IMAGES" to true,
            "GLOBAL_APP_AUTOMATIC_BACKUP_RETENTION" to 5,
            "GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI" to "content://device-local",
        )

        val encoded = PreferencesBackupCodec.encode(source)
        val decoded = PreferencesBackupCodec.decode(encoded)

        assertEquals(source - "GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI", decoded)
        assertFalse(encoded.contains("GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI"))
        assertFalse(encoded.contains("content://device-local"))
    }

    @Test
    fun `decodes a saved v1 fixture and ignores device-local backup folder`() {
        val decoded = PreferencesBackupCodec.decode(fixture("preferences_v1.json"))

        assertEquals("Dark", decoded["THEME_ID"])
        assertEquals(true, decoded["THEME_FOLLOW_SYSTEM"])
        assertEquals(16.5f, decoded["READER_FONT_SIZE"])
        assertEquals(24, decoded["GLOBAL_APP_AUTOMATIC_LIBRARY_UPDATES_INTERVAL_HOURS"])
        assertEquals(1700000000000L, decoded["READER_TEXT_TO_SPEECH_VOICE_ID"])
        assertEquals(setOf("en", "ja"), decoded["SOURCES_LANGUAGES"])
        assertFalse(decoded.containsKey("GLOBAL_APP_AUTOMATIC_BACKUP_FOLDER_URI"))
    }

    @Test
    fun `rejects an invalid payload before returning any settings`() {
        assertThrows(IllegalArgumentException::class.java) {
            PreferencesBackupCodec.decode(fixture("preferences_invalid.json"))
        }
    }

    @Test
    fun `rejects malformed json unknown versions and bad value shapes`() {
        val invalidPayloads = listOf(
            "not json",
            """{"version":2,"values":{}}""",
            """{"version":1,"values":{"X":{"type":"unknown","value":1}}}""",
            """{"version":1,"values":{"X":{"type":"boolean","value":"true"}}}""",
            """{"version":1,"values":{"X":{"type":"string","value":1}}}""",
            """{"version":1,"values":{"X":{"type":"stringSet","value":[1]}}}""",
        )

        invalidPayloads.forEach { payload ->
            assertThrows(payload, IllegalArgumentException::class.java) {
                PreferencesBackupCodec.decode(payload)
            }
        }
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResourceAsStream("/fixtures/$name")) {
            "Missing fixture $name"
        }.bufferedReader().use { it.readText() }
}
