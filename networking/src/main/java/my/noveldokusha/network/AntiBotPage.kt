package my.noveldokusha.network

import my.noveldokusha.core.domain.ScraperBlockedException
import org.jsoup.nodes.Document

/**
 * Detects "this is not the page you asked for, it is an anti-bot interstitial"
 * responses that reach the scraper as a normal 200/403 HTML document.
 *
 * Scrapers then fail with a clear [ScraperBlockedException] instead of either
 * returning the challenge text as if it were a chapter, or crashing on a
 * missing selector (`!!` on a null element).
 */
object AntiBotPage {

    private val challengeTitles = listOf(
        "just a moment",
        "attention required",
        "access denied",
        "ddos-guard",
        "verify you are human",
        "checking your browser",
        "one more step",
        "security check",
        "cloudflare",
        "请稍候",
        "请稍等",
    )

    private val challengeMarkers = listOf(
        "cf-challenge",
        "challenge-platform",
        "cf_chl_opt",
        "cf-spinner",
        "turnstile",
        "ddos-guard",
        "incapsula",
        "sucuri",
        "enable javascript and cookies to continue",
        "checking your browser before accessing",
        "verifying you are human",
    )

    /**
     * Challenge pages are tiny (a few KB) compared to real article pages, so a
     * marker only counts as a challenge when the document is also short. This
     * avoids flagging a novel that happens to discuss Cloudflare.
     */
    private const val MAX_CHALLENGE_TEXT_LENGTH = 1200

    fun isChallenge(doc: Document): Boolean {
        val title = doc.title().lowercase()
        if (challengeTitles.any { it in title }) return true

        val text = doc.body()?.text().orEmpty()
        val html = doc.outerHtml().lowercase()
        val hasMarker = challengeMarkers.any { it in html }
        return hasMarker && text.length < MAX_CHALLENGE_TEXT_LENGTH
    }

    fun isChallenge(html: String): Boolean {
        val title = Regex(
            "<title[^>]*>(.*?)</title>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        ).find(html)?.groupValues?.get(1)?.lowercase().orEmpty()
        if (challengeTitles.any { it in title }) return true

        val lower = html.lowercase()
        val hasMarker = challengeMarkers.any { it in lower }
        // HTML fragments (chapter lists loaded through AJAX endpoints) have no
        // <head>; requiring one avoids flagging them just because the CDN
        // injects a challenge script elsewhere on the site.
        val isFullDocument = lower.contains("<head")
        return hasMarker && isFullDocument && html.length < 20_000
    }

    /**
     * Throws when [doc] is an anti-bot page. Call this right after downloading a
     * page that is expected to contain real content.
     */
    fun check(url: String, doc: Document) {
        if (isChallenge(doc)) {
            throw ScraperBlockedException(
                "The source returned an anti-bot verification page for $url. " +
                        "Open the site once in the built-in browser to solve it, then retry."
            )
        }
    }

    fun check(url: String, html: String) {
        if (isChallenge(html)) {
            throw ScraperBlockedException(
                "The source returned an anti-bot verification page for $url. " +
                        "Open the site once in the built-in browser to solve it, then retry."
            )
        }
    }

    /**
     * True when [text] looks like the visible text of a challenge page, for
     * sources that only hand us the extracted text.
     */
    fun isChallengeText(text: String): Boolean {
        if (text.length >= MAX_CHALLENGE_TEXT_LENGTH) return false
        val lower = text.lowercase()
        return challengeTitles.any { it in lower }
    }
}
