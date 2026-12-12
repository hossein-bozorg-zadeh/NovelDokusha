package my.noveldokusha.scraper

import android.net.Uri
import my.noveldokusha.network.NetworkClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Returns the same body for every request. Offline tests use it to exercise the
 * selectors in sources that fetch cover/description/chapter archive HTML.
 */
internal class TestNetworkClient(
    private val body: String,
    private val code: Int = 200,
) : NetworkClient {

    var lastUrl: String? = null
        private set

    override suspend fun call(request: Request.Builder, followRedirects: Boolean): Response {
        lastUrl = request.build().url.toString()
        return response()
    }

    override suspend fun get(url: String): Response {
        lastUrl = url
        return response()
    }

    override suspend fun get(url: Uri.Builder): Response = get(url.build().toString())

    private fun response(): Response = Response.Builder()
        .request(Request.Builder().url(lastUrl ?: "https://example.com/").build())
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("OK")
        .body(body.toResponseBody("text/html".toMediaType()))
        .build()
}
