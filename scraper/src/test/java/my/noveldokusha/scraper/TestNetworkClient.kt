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
    private val bodyForUrl: ((String) -> String)? = null,
) : NetworkClient {

    var lastUrl: String? = null
        private set

    val requestedUrls = mutableListOf<String>()

    override suspend fun call(request: Request.Builder, followRedirects: Boolean): Response {
        lastUrl = request.build().url.toString()
        requestedUrls += lastUrl!!
        return response()
    }

    override suspend fun get(url: String): Response {
        lastUrl = url
        requestedUrls += url
        return response()
    }

    override suspend fun get(url: Uri.Builder): Response = get(url.build().toString())

    private fun response(): Response {
        val current = lastUrl ?: "https://example.com/"
        return Response.Builder()
            .request(Request.Builder().url(current).build())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("OK")
            .body((bodyForUrl?.invoke(current) ?: body).toResponseBody("text/html".toMediaType()))
            .build()
    }
}
