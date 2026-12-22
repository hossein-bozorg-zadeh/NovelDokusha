package my.noveldoksuha.data.merge

import my.noveldokusha.feature.local_database.tables.Chapter
import my.noveldokusha.scraper.domain.ChapterResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterMatcherTest {

    private fun existing(url: String, title: String, position: Int, read: Boolean = false) =
        Chapter(
            title = title,
            url = url,
            bookUrl = "https://primary.example/novel/book",
            position = position,
            read = read,
        )

    private fun candidate(url: String, title: String) = ChapterResult(title = title, url = url)

    @Test
    fun `matches chapters by number despite different title formats and adds new chapters`() {
        val existing = listOf(
            existing("https://primary.example/book/chapter-1", "Chapter 1: Nightmare Begins", 0, read = true),
            existing("https://primary.example/book/chapter-2", "Chapter 2: Slave Caravan", 1),
        )
        val candidates = listOf(
            candidate("https://alt.example/book/ch-1", "Ch. 1 Nightmare Begins"),
            candidate("https://alt.example/book/ch-2", "Ch. 2 Slave Caravan"),
            candidate("https://alt.example/book/ch-3", "Ch. 3 Shadow Slave"),
            candidate("https://alt.example/book/ch-4", "Ch. 4 The Awakening"),
        )

        val result = ChapterMatcher.match(existing, candidates)

        assertEquals(2, result.matched.size)
        assertEquals("https://alt.example/book/ch-1", result.matched[0].alternative.url)
        assertEquals("https://primary.example/book/chapter-1", result.matched[0].existing.url)
        assertEquals("https://alt.example/book/ch-2", result.matched[1].alternative.url)
        assertEquals(listOf("Ch. 3 Shadow Slave", "Ch. 4 The Awakening"), result.newChapters.map { it.result.title })
        assertEquals(0, result.positions["https://primary.example/book/chapter-1"])
        assertEquals(1, result.positions["https://primary.example/book/chapter-2"])
        assertEquals(2, result.positions["https://alt.example/book/ch-3"])
        assertEquals(3, result.positions["https://alt.example/book/ch-4"])
    }

    @Test
    fun `existing chapter read state and url are kept through the mapping`() {
        val existing = listOf(
            existing("https://primary.example/book/chapter-1", "Chapter 1", 0, read = true),
        )
        val candidateUrl = "https://alt.example/book/chapter-1"
        val result = ChapterMatcher.match(existing, listOf(candidate("$candidateUrl-1", "Chapter 1")))

        val matched = result.matched.single()
        assertTrue(matched.existing.read)
        assertEquals("https://primary.example/book/chapter-1", matched.existing.url)
        assertEquals("https://alt.example/book/chapter-1-1", matched.alternative.url)
        assertTrue(result.newChapters.isEmpty())
    }

    @Test
    fun `matches special chapters by name`() {
        val existing = listOf(
            existing("https://primary.example/book/prologue", "Prologue", 0),
            existing("https://primary.example/book/chapter-1", "Chapter 1: The Start", 1),
        )
        val candidates = listOf(
            candidate("https://alt.example/book/prologue", "Prologue: Before the Storm"),
            candidate("https://alt.example/book/1", "Chapter 1 - The Start"),
        )

        val result = ChapterMatcher.match(existing, candidates)

        assertEquals(2, result.matched.size)
        assertTrue(result.newChapters.isEmpty())
    }

    @Test
    fun `does not match across volumes when chapter numbers collide`() {
        val existing = listOf(
            existing("https://primary.example/volume-1/chapter-5", "Volume 1 Chapter 5: A", 0),
            existing("https://primary.example/volume-2/chapter-5", "Volume 2 Chapter 5: B", 1),
        )
        val candidates = listOf(
            candidate("https://alt.example/book/volume-2/chapter-5", "Volume 2 Chapter 5: B"),
            candidate("https://alt.example/book/volume-1/chapter-5", "Volume 1 Chapter 5: A"),
        )

        val result = ChapterMatcher.match(existing, candidates)

        assertEquals(2, result.matched.size)
        val byExisting = result.matched.associateBy { it.existing.url }
        assertEquals(
            "https://alt.example/book/volume-1/chapter-5",
            byExisting.getValue("https://primary.example/volume-1/chapter-5").alternative.url,
        )
        assertEquals(
            "https://alt.example/book/volume-2/chapter-5",
            byExisting.getValue("https://primary.example/volume-2/chapter-5").alternative.url,
        )
        assertTrue(result.newChapters.isEmpty())
    }

    @Test
    fun `never assigns the same candidate chapter to two existing chapters`() {
        val existing = listOf(
            existing("https://primary.example/book/c1", "Chapter 1: First", 0),
            existing("https://primary.example/book/c1-dup", "Chapter 1: Duplicate", 1),
        )
        val candidates = listOf(
            candidate("https://alt.example/book/1", "Chapter 1: First"),
        )

        val result = ChapterMatcher.match(existing, candidates)

        assertEquals(1, result.matched.size)
        assertEquals("https://primary.example/book/c1", result.matched.single().existing.url)
    }

    @Test
    fun `keeps unmatched existing chapters between their matched neighbours`() {
        val existing = listOf(
            existing("https://primary.example/book/1", "Chapter 1", 0),
            existing("https://primary.example/book/bonus", "Bonus Side Story", 1),
            existing("https://primary.example/book/2", "Chapter 2", 2),
        )
        val candidates = listOf(
            candidate("https://alt.example/book/1", "Chapter 1"),
            candidate("https://alt.example/book/2", "Chapter 2"),
            candidate("https://alt.example/book/3", "Chapter 3"),
        )

        val result = ChapterMatcher.match(existing, candidates)
        val positions = result.positions
        val bonusPos = positions.getValue("https://primary.example/book/bonus")
        val onePos = positions.getValue("https://primary.example/book/1")
        val twoPos = positions.getValue("https://primary.example/book/2")
        val threePos = positions.getValue("https://alt.example/book/3")

        assertTrue(onePos < bonusPos && bonusPos < twoPos)
        assertTrue(twoPos < threePos)
        assertEquals(4, positions.size)
    }

    @Test
    fun `keeps existing order when nothing matches`() {
        val existing = listOf(
            existing("https://primary.example/book/1", "Chapter 1", 0),
            existing("https://primary.example/book/2", "Chapter 2", 1),
        )
        val candidates = listOf(
            candidate("https://alt.example/book/10", "Chapter 10"),
            candidate("https://alt.example/book/11", "Chapter 11"),
        )

        val result = ChapterMatcher.match(existing, candidates)

        assertTrue(result.matched.isEmpty())
        assertEquals(2, result.newChapters.size)
        val positions = result.positions
        assertTrue(
            positions.getValue("https://primary.example/book/1") <
                positions.getValue("https://primary.example/book/2")
        )
        assertTrue(
            positions.getValue("https://primary.example/book/2") <
                positions.getValue("https://alt.example/book/10")
        )
    }

    @Test
    fun `extracts numbers from titles and urls`() {
        assertEquals("12", ChapterMatcher.extractNumber("Chapter 12: The Gate"))
        assertEquals("12.5", ChapterMatcher.extractNumber("Ch. 12.5 Interlude"))
        assertEquals("7", ChapterMatcher.extractNumber("Volume 2 Chapter 7"))
        assertEquals("7", ChapterMatcher.extractNumberFromUrl("https://site.example/book/volume-2/chapter-7/"))
        assertNull(ChapterMatcher.extractNumber("Prologue"))
        assertNotNull(ChapterMatcher.specialKey("Prologue"))
    }
}
