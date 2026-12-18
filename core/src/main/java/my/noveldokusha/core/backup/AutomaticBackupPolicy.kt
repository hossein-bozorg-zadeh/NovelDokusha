package my.noveldokusha.core.backup

/**
 * Naming and retention rules for archives in the automatic backup folder.
 * Manual backups use a different prefix and are never pruned.
 */
object AutomaticBackupPolicy {
    const val PREFIX = "noveldokusha_auto_backup_"
    const val DEFAULT_RETENTION = 3
    const val MIN_RETENTION = 1

    fun fileName(timestamp: String): String = "$PREFIX$timestamp.zip"

    /**
     * Returns the oldest automatic backup file names beyond [retention].
     * Names share the `yyyy-MM-dd_HH-mm` timestamp format, so sorting them
     * lexicographically is chronological. At least one backup is always kept.
     */
    fun expiredFileNames(fileNames: List<String>, retention: Int): List<String> {
        val keep = retention.coerceAtLeast(MIN_RETENTION)
        return fileNames
            .filter { it.startsWith(PREFIX) && it.endsWith(".zip") }
            .sorted()
            .dropLast(keep)
    }
}
