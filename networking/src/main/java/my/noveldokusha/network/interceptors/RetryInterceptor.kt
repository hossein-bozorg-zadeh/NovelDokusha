package my.noveldokusha.network.interceptors

import my.noveldokusha.core.domain.ScraperNetworkException
import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.io.InterruptedIOException
import kotlin.random.Random

/**
 * Retries requests that failed because of rate limiting or a transient
 * server/network error.
 *
 * This is the OkHttp equivalent of Scrapling's "automatic retries + AutoThrottle"
 * behaviour: exponential backoff with jitter, and `Retry-After` is honoured when
 * the server sends it.
 *
 * POST is retried too when its body is replayable (a [okhttp3.FormBody] is).
 * Several sources search with POST, and a retry after a timeout used to be
 * impossible: the search simply failed while every GET recovered.
 */
internal class RetryInterceptor(
    private val maxRetries: Int = 3,
    private val baseDelayMs: Long = 600L,
    private val maxDelayMs: Long = 20_000L,
) : Interceptor {

    private val retryableCodes = setOf(408, 425, 429, 500, 502, 503, 504)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val canRetry = request.isReplayable()
        var attempt = 0

        while (true) {
            val response = try {
                chain.proceed(request)
            } catch (e: IOException) {
                if (!canRetry || attempt >= maxRetries) {
                    if (canRetry) throw ScraperNetworkException(
                        "Request to ${request.url.host} failed after ${attempt + 1} attempts",
                        e
                    )
                    throw e
                }
                val wait = backoffMs(attempt)
                Timber.w(e, "Network error on ${request.url}; retrying in ${wait}ms")
                sleep(wait)
                attempt++
                continue
            }

            // A Cloudflare challenge is handled by CloudFareVerificationInterceptor,
            // which wraps this interceptor. Retrying it here would only burn the
            // retry budget while the challenge stays unsolved.
            if (response.isCloudflareChallenge()) {
                return response
            }

            if (!canRetry || response.code !in retryableCodes || attempt >= maxRetries) {
                if (canRetry && response.code == 429) {
                    Timber.w("Rate limited by ${request.url.host} after ${attempt + 1} attempts")
                }
                return response
            }

            val retryAfterMs = response.header("Retry-After")
                ?.trim()
                ?.toLongOrNull()
                ?.times(1000)
            val wait = (retryAfterMs ?: backoffMs(attempt)).coerceAtMost(maxDelayMs)
            Timber.w("HTTP ${response.code} on ${request.url}; retrying in ${wait}ms")
            response.close()
            sleep(wait)
            attempt++
        }
    }

    /**
     * GET/HEAD/OPTIONS never carry a body. Other methods are retried only when
     * OkHttp can send the body again, so a streamed upload is never replayed.
     */
    private fun okhttp3.Request.isReplayable(): Boolean {
        if (method == "GET" || method == "HEAD" || method == "OPTIONS") return true
        if (method != "POST") return false
        val body = body ?: return true
        return !body.isOneShot() && !body.isDuplex()
    }

    private fun Response.isCloudflareChallenge(): Boolean {
        if (header("cf-mitigated")?.equals("challenge", ignoreCase = true) == true) return true
        val looksLikeCloudflare = header("cf-ray") != null ||
                header("Server")?.contains("cloudflare", ignoreCase = true) == true
        return looksLikeCloudflare && code in setOf(403, 429, 503)
    }

    private fun backoffMs(attempt: Int): Long {
        val exponential = (baseDelayMs shl attempt).coerceAtMost(maxDelayMs)
        val jitter = Random.nextLong(0, (exponential / 2).coerceAtLeast(1))
        return exponential + jitter
    }

    private fun sleep(millis: Long) {
        try {
            Thread.sleep(millis)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("Interrupted while backing off")
        }
    }
}
