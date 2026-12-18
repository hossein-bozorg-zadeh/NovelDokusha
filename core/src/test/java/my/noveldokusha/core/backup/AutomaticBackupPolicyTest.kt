package my.noveldokusha.core.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomaticBackupPolicyTest {

    @Test
    fun `builds timestamped automatic backup file names`() {
        assertEquals(
            "noveldokusha_auto_backup_2026-12-18_15-30.zip",
            AutomaticBackupPolicy.fileName("2026-12-18_15-30"),
        )
    }

    @Test
    fun `keeps the newest configured number of automatic backups`() {
        val names = listOf(
            "noveldokusha_backup_2026-12-18_10-00.zip",
            "noveldokusha_auto_backup_2026-12-14_10-00.zip",
            "noveldokusha_auto_backup_2026-12-15_10-00.zip",
            "noveldokusha_auto_backup_2026-12-16_10-00.zip",
            "noveldokusha_auto_backup_2026-12-17_10-00.zip",
            "noveldokusha_auto_backup_2026-12-18_10-00.zip",
            "notes.txt",
        )

        assertEquals(
            listOf(
                "noveldokusha_auto_backup_2026-12-14_10-00.zip",
                "noveldokusha_auto_backup_2026-12-15_10-00.zip",
            ),
            AutomaticBackupPolicy.expiredFileNames(names, retention = 3),
        )
        assertEquals(
            listOf("noveldokusha_auto_backup_2026-12-14_10-00.zip"),
            AutomaticBackupPolicy.expiredFileNames(names, retention = 4),
        )
    }

    @Test
    fun `always keeps at least one automatic backup`() {
        val names = listOf(
            "noveldokusha_auto_backup_2026-12-17_10-00.zip",
            "noveldokusha_auto_backup_2026-12-18_10-00.zip",
        )

        assertEquals(
            listOf("noveldokusha_auto_backup_2026-12-17_10-00.zip"),
            AutomaticBackupPolicy.expiredFileNames(names, retention = 0),
        )
        assertTrue(AutomaticBackupPolicy.expiredFileNames(emptyList(), retention = 3).isEmpty())
    }
}
