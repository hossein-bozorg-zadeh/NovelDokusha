package my.noveldokusha.network

import org.jsoup.Jsoup
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AntiBotPageTest {

    @Test
    fun `cloudflare interstitial is detected`() {
        val html = """
            <!DOCTYPE html><html><head><title>Just a moment...</title></head>
            <body><div class="main-wrapper"><h2>Checking your browser before accessing</h2></div>
            <script src="/cdn-cgi/challenge-platform/h/b/orchestrate/chl_page/v1"></script>
            </body></html>
        """.trimIndent()

        assertTrue(AntiBotPage.isChallenge(html))
    }

    @Test
    fun `normal article page is not a challenge`() {
        val html = """
            <!DOCTYPE html><html><head><title>Chapter 12 - The Long Road</title></head>
            <body><div id="chapter-content">
            <p>Cloudflare was not involved in the making of this chapter.</p>
            </div></body></html>
        """.trimIndent()

        assertFalse(AntiBotPage.isChallenge(html))
    }

    @Test
    fun `challenge title in a document is detected`() {
        val doc = Jsoup.parse(
            "<html><head><title>Attention Required! | Cloudflare</title></head><body></body></html>"
        )

        assertTrue(AntiBotPage.isChallenge(doc))
    }

    @Test
    fun `long page mentioning a challenge marker is not flagged`() {
        val filler = "<p>" + "word ".repeat(4_000) + "</p>"
        val doc = Jsoup.parse(
            "<html><head><title>Some novel</title></head><body>" +
                    filler + "<script src=\"challenge-platform.js\"></script></body></html>"
        )

        assertFalse(AntiBotPage.isChallenge(doc))
    }
}
