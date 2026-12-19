package my.noveldokusha.core.backup

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Naming and retention rules for archives in the automatic backup folder.
 * Manual backups use a different prefix and are never pruned.
 */
object AutomaticBackupPolicy {
    const val PREFIX = "noveldokusha_auto_backup_"
    const val MANUAL_PREFIX = "noveldokusha_backup_"
    const val DEFAULT_RETENTION = 3
    const val MIN_RETENTION = 1
    const val TIMESTAMP_PATTERN = "yyyy-MM-dd_HH-mm"
    private val TIMESTAMP_REGEX = Regex("\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}")

    fun fileName(timestamp: String): String = "$PREFIX$timestamp.zip"

    fun manualFileName(timestamp: String): String = "$MANUAL_PREFIX$timestamp.zip"

    fun isAutomaticFile(name: String): Boolean = hasPrefixAndTimestamp(name, PREFIX)

    fun isManualFile(name: String): Boolean = hasPrefixAndTimestamp(name, MANUAL_PREFIX)

    private fun hasPrefixAndTimestamp(name: String, prefix: String): Boolean {
        if (!name.startsWith(prefix) || !name.endsWith(".zip")) return false
        val timestamp = name.substring(prefix.length, name.length - ".zip".length)
        return TIMESTAMP_REGEX.matches(timestamp)
    }

    fun isBackupFile(name: String): Boolean = isAutomaticFile(name) || isManualFile(name)

    /**
     * Parses the timestamp embedded in a backup file name. Returns null when
     * the name is not a backup or does not follow the timestamp format.
     */
    fun parseTimestampMillis(name: String): Long? {
        val stamp = when {
            isAutomaticFile(name) -> name.removePrefix(PREFIX).removeSuffix(".zip")
            isManualFile(name) -> name.removePrefix(MANUAL_PREFIX).removeSuffix(".zip")
            else -> return null
        }
        return try {
            SimpleDateFormat(TIMESTAMP_PATTERN, Locale.US)
                .apply { isLenient = false }
                .parse(stamp)
                ?.time
        } catch (e: ParseException) {
            null
        }
    }

    /**
     * Returns the oldest automatic backup file names beyond [retention].
     * Names share the `yyyy-MM-dd_HH-mm` timestamp format, so sorting them
     * lexicographically is chronological. At least one backup is always kept.
     * Manual backups (the user's explicit "Back up now" or file picker
     * backups) are never returned.
     */
    fun expiredFileNames(fileNames: List<String>, retention: Int): List<String> {
        val keep = retention.coerceAtLeast(MIN_RETENTION)
        return fileNames
            .filter(::isAutomaticFile)
            .sorted()
            .dropLast(keep)
    }
}
