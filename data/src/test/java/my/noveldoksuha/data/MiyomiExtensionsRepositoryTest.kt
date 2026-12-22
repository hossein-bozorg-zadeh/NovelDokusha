package my.noveldoksuha.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiyomiExtensionsRepositoryTest {

    @Test
    fun `parses only novel and light novel extension lists`() {
        val json = """
            {
              "success": true,
              "data": [
                {
                  "id": "lnreader",
                  "name": "LNReader Plugins",
                  "slug": "lnreader-plugins",
                  "shortDescription": "Novel plugins",
                  "description": "Long description",
                  "manualUrl": "https://example.com/plugins.json",
                  "repoUrl": "https://github.com/LNReader/lnreader-plugins",
                  "iconUrl": "https://example.com/icon.png",
                  "types": ["Light Novel"],
                  "language": "all",
                  "compatibleWith": ["LNReader", "Bunori"]
                },
                {
                  "id": "anime-only",
                  "name": "Anime Only",
                  "slug": "anime",
                  "types": ["Anime"],
                  "manualUrl": "https://example.com/anime.json"
                },
                {
                  "id": "mixed",
                  "name": "Mixed Extensions",
                  "slug": "mixed",
                  "description": "Has novels too",
                  "types": ["Manga", "Novel"],
                  "compatibleWith": []
                }
              ]
            }
        """.trimIndent()

        val catalogs = MiyomiExtensionsRepository.parseCatalogs(json)

        assertEquals(2, catalogs.size)
        val lnreader = catalogs.first { it.id == "lnreader" }
        assertEquals("LNReader Plugins", lnreader.name)
        assertEquals("https://example.com/plugins.json", lnreader.importUrl)
        assertEquals("https://github.com/LNReader/lnreader-plugins", lnreader.homepageUrl)
        assertEquals(listOf("LNReader", "Bunori"), lnreader.compatibleWith)
        assertEquals("all", lnreader.language)
        val mixed = catalogs.first { it.id == "mixed" }
        assertEquals("Has novels too", mixed.description)
        assertNull(mixed.importUrl)
    }

    @Test
    fun `bundled snapshot includes novel extension lists introduced by miyomi`() {
        val names = MiyomiExtensionsRepository.bundledDefaults.map { it.name }

        assertTrue(names.contains("LNReader Plugins"))
        assertTrue(MiyomiExtensionsRepository.bundledDefaults.size >= 10)
        assertNotNull(MiyomiExtensionsRepository.bundledDefaults.firstOrNull { it.importUrl != null })
    }
}
