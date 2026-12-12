package my.noveldokusha.network.interceptors

import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RetryInterceptorTest {

    private lateinit var server: MockWebServer

    private val client get() = OkHttpClient.Builder()
        .addInterceptor(
            RetryInterceptor(
                maxRetries = 2,
                baseDelayMs = 1,
                maxDelayMs = 10,
            )
        )
        .build()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `retries a transient server error`() {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

        val response = client.newCall(Request.Builder().url(server.url("/")).build()).execute()

        assertEquals(200, response.code)
        assertEquals("ok", response.body?.string())
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `retries a POST with a replayable body`() {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(200).setBody("results"))

        val body = FormBody.Builder().add("q", "shadow slave").build()
        val request = Request.Builder().url(server.url("/search")).post(body).build()
        val response = client.newCall(request).execute()

        assertEquals(200, response.code)
        assertEquals("results", response.body?.string())
        assertEquals(2, server.requestCount)
        assertEquals("q=shadow+slave", server.takeRequest().body.readUtf8())
        assertEquals("q=shadow+slave", server.takeRequest().body.readUtf8())
    }

    @Test
    fun `does not retry a Cloudflare challenge`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("cf-mitigated", "challenge")
                .setBody("<html>Just a moment...</html>")
        )

        val response = client.newCall(Request.Builder().url(server.url("/")).build()).execute()

        assertEquals(403, response.code)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `stops after the retry budget is spent`() {
        repeat(3) { server.enqueue(MockResponse().setResponseCode(500)) }

        val response = client.newCall(Request.Builder().url(server.url("/")).build()).execute()

        assertEquals(500, response.code)
        assertEquals(3, server.requestCount)
        assertTrue(response.isSuccessful.not())
    }
}
