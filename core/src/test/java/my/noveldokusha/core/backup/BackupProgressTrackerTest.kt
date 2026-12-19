package my.noveldokusha.core.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupProgressTrackerTest {

    private val tracker = BackupProgressTracker()

    @Test
    fun `start marks the operation active with preparing stage`() {
        tracker.start(BackupOperation.RESTORE)

        val state = tracker.state.value
        assertTrue(state.active)
        assertEquals(BackupOperation.RESTORE, state.operation)
        assertEquals(BackupStage.PREPARING, state.stage)
        assertNull(state.progress)
        assertNull(state.success)
        assertTrue(state.updatedAtMillis > 0L)
    }

    @Test
    fun `stage and progress update only while active`() {
        tracker.stage(BackupStage.DATABASE, progress = 0.5f)
        tracker.progress(0.9f)
        assertEquals(BackupProgress(), tracker.state.value)

        tracker.start(BackupOperation.BACKUP)
        tracker.stage(BackupStage.DATABASE)
        assertEquals(BackupStage.DATABASE, tracker.state.value.stage)
        assertNull(tracker.state.value.progress)

        tracker.progress(1.7f)
        assertEquals(1f, tracker.state.value.progress!!, 0f)
        tracker.progress(-0.2f)
        assertEquals(0f, tracker.state.value.progress!!, 0f)

        tracker.stage(BackupStage.IMAGES, progress = 0.8f)
        assertEquals(BackupStage.IMAGES, tracker.state.value.stage)
        assertEquals(0.8f, tracker.state.value.progress!!, 0f)
    }

    @Test
    fun `finish reports success or failure and becomes inactive`() {
        tracker.start(BackupOperation.BACKUP)
        tracker.progress(0.4f)
        tracker.finish(BackupOperation.BACKUP, success = true)

        val success = tracker.state.value
        assertFalse(success.active)
        assertEquals(BackupStage.FINISHED, success.stage)
        assertEquals(1f, success.progress!!, 0f)
        assertEquals(true, success.success)
        assertNull(success.message)

        tracker.start(BackupOperation.RESTORE)
        tracker.progress(0.3f)
        tracker.finish(BackupOperation.RESTORE, success = false, message = "Invalid backup")

        val failure = tracker.state.value
        assertFalse(failure.active)
        assertEquals(BackupOperation.RESTORE, failure.operation)
        assertEquals(false, failure.success)
        assertEquals("Invalid backup", failure.message)
        assertEquals(0.3f, failure.progress!!, 0f)
    }

    @Test
    fun `finish for a different operation starts from a clean base`() {
        tracker.start(BackupOperation.BACKUP)
        tracker.progress(0.9f)
        tracker.finish(BackupOperation.RESTORE, success = false, message = "boom")

        val state = tracker.state.value
        assertEquals(BackupOperation.RESTORE, state.operation)
        assertFalse(state.active)
        assertNull(state.progress)
        assertEquals(false, state.success)
        assertEquals("boom", state.message)
    }
}
