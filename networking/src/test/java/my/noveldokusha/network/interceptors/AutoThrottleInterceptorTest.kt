package my.noveldokusha.network.interceptors

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AutoThrottleInterceptorTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun client(initialDelayMs: Long) = OkHttpClient.Builder()
        .addInterceptor(AutoThrottleInterceptor(initialDelayMs = initialDelayMs))
        .build()

    @Test
    fun `spaces requests to the same host`() {
        server.enqueue(MockResponse().setResponseCode(200))
        server.enqueue(MockResponse().setResponseCode(200))
        val client = client(initialDelayMs = 150)

        val started = System.nanoTime()
        repeat(2) {
            client.newCall(Request.Builder().url(server.url("/")).build()).execute().close()
        }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000

        assertTrue("expected at least one 150ms gap, took ${elapsedMs}ms", elapsedMs >= 120)
    }

    @Test
    fun `backs off after a rate limit`() {
        server.enqueue(MockResponse().setResponseCode(429))
        server.enqueue(MockResponse().setResponseCode(200))
        val client = client(initialDelayMs = 20)

        client.newCall(Request.Builder().url(server.url("/")).build()).execute().close()

        val started = System.nanoTime()
        client.newCall(Request.Builder().url(server.url("/")).build()).execute().close()
        val elapsedMs = (System.nanoTime() - started) / 1_000_000

        assertTrue("expected a 500ms rate-limit delay, took ${elapsedMs}ms", elapsedMs >= 400)
    }
}
