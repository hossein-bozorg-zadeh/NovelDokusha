package my.noveldoksuha.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadQueueStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun task(url: String, status: String = "QUEUED", error: String? = null) =
        PersistedDownloadTask(
            chapterUrl = url,
            bookUrl = "book",
            bookTitle = "Book title",
            chapterTitle = "Chapter title",
            position = 3,
            status = status,
            error = error,
        )

    @Test
    fun `missing file loads as empty queue`() {
        val store = DownloadQueueStore(tempFolder.newFile("queue.json").also { it.delete() })
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `saves and restores queued and failed tasks`() {
        val file = tempFolder.newFile("queue.json")
        val store = DownloadQueueStore(file)
        val tasks = listOf(
            task("https://example.com/1"),
            task("https://example.com/2", status = "FAILED", error = "timeout"),
        )

        store.save(tasks)

        assertEquals(tasks, DownloadQueueStore(file).load())
    }

    @Test
    fun `corrupt or blank files are treated as empty`() {
        val file = tempFolder.newFile("queue.json")
        val store = DownloadQueueStore(file)

        file.writeText("")
        assertTrue(store.load().isEmpty())

        file.writeText("not json")
        assertTrue(store.load().isEmpty())

        file.writeText("{}")
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `save creates parent directories and replaces previous content`() {
        val file = tempFolder.root.resolve("nested/dir/queue.json")
        val store = DownloadQueueStore(file)

        store.save(listOf(task("https://example.com/1"), task("https://example.com/2")))
        store.save(listOf(task("https://example.com/3")))

        assertEquals(listOf(task("https://example.com/3")), store.load())
        assertTrue(file.exists())
    }
}
