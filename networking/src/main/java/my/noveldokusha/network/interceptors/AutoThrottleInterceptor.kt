package my.noveldokusha.network.interceptors

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore

/**
 * Per-host politeness layer, modelled after Scrapling's AutoThrottle.
 *
 * - Limits how many concurrent requests may hit the same host.
 * - Enforces a small delay between requests to that host.
 * - Doubles the delay when the host answers 429/503, and slowly speeds back up
 *   after successful responses. `Retry-After` is used as a lower bound.
 *
 * Each host is tracked independently, so one slow/blocked source never slows
 * down the others.
 */
internal class AutoThrottleInterceptor(
    private val maxConcurrentPerHost: Int = 4,
    private val initialDelayMs: Long = 150L,
    private val maxDelayMs: Long = 10_000L,
) : Interceptor {

    private val hosts = ConcurrentHashMap<String, HostState>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val host = chain.request().url.host
        val state = hosts.getOrPut(host) { HostState(maxConcurrentPerHost, initialDelayMs) }

        state.acquire()
        try {
            state.awaitTurn()
            val response = chain.proceed(chain.request())
            state.record(
                statusCode = response.code,
                retryAfterSeconds = response.header("Retry-After")?.trim()?.toLongOrNull()
            )
            return response
        } catch (e: IOException) {
            state.recordFailure()
            throw e
        } finally {
            state.release()
        }
    }

    private class HostState(
        permits: Int,
        initialDelayMs: Long,
    ) {
        private val semaphore = Semaphore(permits)
        private val lock = Any()
        private var delayMs = initialDelayMs
        private var lastRequestAt = 0L

        fun acquire() = semaphore.acquire()

        fun release() = semaphore.release()

        fun awaitTurn() {
            synchronized(lock) {
                val elapsed = System.currentTimeMillis() - lastRequestAt
                val wait = delayMs - elapsed
                if (wait > 0) {
                    try {
                        Thread.sleep(wait)
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                    }
                }
                lastRequestAt = System.currentTimeMillis()
            }
        }

        fun record(statusCode: Int, retryAfterSeconds: Long?) {
            synchronized(lock) {
                delayMs = when {
                    statusCode == 429 || statusCode == 503 -> {
                        val hinted = retryAfterSeconds?.times(1000) ?: (delayMs * 2)
                        hinted.coerceIn(500L, MAX_DELAY_MS)
                    }
                    statusCode in 200..399 ->
                        (delayMs * 9 / 10).coerceAtLeast(MIN_DELAY_MS)
                    else -> delayMs
                }
            }
        }

        fun recordFailure() {
            synchronized(lock) {
                delayMs = (delayMs * 2).coerceAtMost(MAX_DELAY_MS)
            }
        }

        private companion object {
            const val MIN_DELAY_MS = 100L
            const val MAX_DELAY_MS = 10_000L
        }
    }
}
