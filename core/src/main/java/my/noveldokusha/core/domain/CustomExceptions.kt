package my.noveldokusha.core.domain

import java.io.IOException


class WebViewCookieManagerInitializationFailedException :
    IOException("Webview cookies not found for websited")

class CloudfareVerificationBypassFailedException(
    message: String = "Cloudfare verification failed"
) : IOException(message)

/**
 * A request failed permanently after exhausting the retry policy
 * (connection reset, DNS failure, TLS error, ...).
 */
class ScraperNetworkException(
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

/**
 * The source answered with an anti-bot / rate-limit page that the scraper
 * cannot interpret. Kept separate from generic IO errors so the UI can show
 * "try again later" instead of a stack trace.
 */
class ScraperBlockedException(
    message: String,
    val statusCode: Int? = null
) : IOException(message)
