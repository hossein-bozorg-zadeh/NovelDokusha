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
 *
 * The pacing uses a monotonic clock and sleeps outside the monitor: waiting
 * threads reserve their own slot instead of queueing behind one thread that
 * holds the lock for the whole delay. Wall-clock jumps (NTP, timezone changes)
 * can no longer make a host look idle or wait for minutes.
 */
internal class AutoThrottleInterceptor(
    private val maxConcurrentPerHost: Int = 4,
    private val initialDelayMs: Long = 150L,
    private val maxDelayMs: Long = 10_000L,
) : Interceptor {

    private val hosts = ConcurrentHashMap<String, HostState>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val host = chain.request().url.host
        val state = hosts.getOrPut(host) {
            HostState(maxConcurrentPerHost, initialDelayMs, maxDelayMs)
        }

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
        private val maxDelayMs: Long,
    ) {
        private val semaphore = Semaphore(permits)
        private val lock = Any()
        private var delayMs = initialDelayMs
        private var lastRequestAtNanos = 0L

        fun acquire() = semaphore.acquire()

        fun release() = semaphore.release()

        fun awaitTurn() {
            val waitNanos = synchronized(lock) {
                val now = System.nanoTime()
                val earliest = if (lastRequestAtNanos == 0L) {
                    now
                } else {
                    lastRequestAtNanos + delayMs * 1_000_000L
                }
                val slot = maxOf(now, earliest)
                lastRequestAtNanos = slot
                slot - now
            }
            if (waitNanos > 0) {
                try {
                    Thread.sleep(
                        waitNanos / 1_000_000L,
                        (waitNanos % 1_000_000L).toInt(),
                    )
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
        }

        fun record(statusCode: Int, retryAfterSeconds: Long?) {
            synchronized(lock) {
                delayMs = when {
                    statusCode == 429 || statusCode == 503 -> {
                        val hinted = retryAfterSeconds?.times(1000) ?: (delayMs * 2)
                        hinted.coerceIn(RATE_LIMIT_MIN_DELAY_MS, maxDelayMs)
                    }
                    statusCode in 200..399 ->
                        (delayMs * 9 / 10).coerceAtLeast(MIN_DELAY_MS)
                    else -> delayMs
                }
            }
        }

        fun recordFailure() {
            synchronized(lock) {
                delayMs = (delayMs * 2).coerceAtMost(maxDelayMs)
            }
        }

        private companion object {
            const val MIN_DELAY_MS = 100L
            const val RATE_LIMIT_MIN_DELAY_MS = 500L
        }
    }
}
