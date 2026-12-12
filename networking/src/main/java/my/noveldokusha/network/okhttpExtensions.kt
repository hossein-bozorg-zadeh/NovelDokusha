package my.noveldokusha.network

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun Call.await(): Response = withContext(Dispatchers.IO) {
    suspendCancellableCoroutine { continuation ->
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (continuation.isActive) {
                    continuation.resume(response)
                } else {
                    response.close()
                }
            }
        })
        // A timeout in the caller (source health checks, for example) now cancels
        // the underlying HTTP call instead of leaving it running in the background.
        continuation.invokeOnCancellation { cancel() }
    }
}

suspend fun OkHttpClient.call(builder: Request.Builder) = newCall(builder.build()).await()

fun Response.toDocument(): Document {
    val html = body.string()
    // Every source parses pages through here, so an anti-bot interstitial is
    // turned into a clear error once, instead of surfacing as a null selector
    // (or a `!!` crash) deep inside a scraper.
    AntiBotPage.check(request.url.toString(), html)
    return Jsoup.parse(html)
}

fun Response.toJson(): JsonElement {
    return JsonParser.parseString(body.string())
}