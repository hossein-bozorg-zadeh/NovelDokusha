package my.noveldokusha.scraper

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.select.Elements
import java.util.concurrent.ConcurrentHashMap

/**
 * Selector fallback list with memory, inspired by Scrapling's "smart element
 * tracking": when a site changes its markup, the scraper tries the next known
 * selector and remembers the one that worked, so the next request skips the
 * dead ones.
 *
 * Keys are stable strings such as "wuxiaspot.chapter.text".
 */
object AdaptiveSelectors {

    private val preferredIndex = ConcurrentHashMap<String, Int>()

    fun selectFirst(
        doc: Document,
        key: String,
        vararg selectors: String,
    ): Element? {
        preferredIndex[key]?.let { cached ->
            if (cached in selectors.indices) {
                doc.selectFirst(selectors[cached])?.let { return it }
            }
        }
        selectors.forEachIndexed { index, selector ->
            val element = doc.selectFirst(selector) ?: return@forEachIndexed
            preferredIndex[key] = index
            return element
        }
        return null
    }

    fun select(
        doc: Document,
        key: String,
        vararg selectors: String,
    ): Elements {
        preferredIndex[key]?.let { cached ->
            if (cached in selectors.indices) {
                doc.select(selectors[cached]).takeIf { it.isNotEmpty() }?.let { return it }
            }
        }
        selectors.forEachIndexed { index, selector ->
            val elements = doc.select(selector)
            if (elements.isNotEmpty()) {
                preferredIndex[key] = index
                return elements
            }
        }
        return Elements()
    }

    fun text(
        doc: Document,
        key: String,
        vararg selectors: String,
    ): String? = selectFirst(doc, key, *selectors)
        ?.text()
        ?.trim()
        ?.takeIf { it.isNotBlank() }

    /** Only used by tests, so a cached selector from a previous fixture does not leak. */
    internal fun reset() = preferredIndex.clear()
}
