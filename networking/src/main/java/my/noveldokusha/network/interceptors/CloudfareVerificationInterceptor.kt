package my.noveldokusha.network.interceptors

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import my.noveldokusha.core.domain.CloudfareVerificationBypassFailedException
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.coroutines.resume

/**
 * Detects a Cloudflare security verification and solves it in a real WebView.
 *
 * Detection accepts the modern `cf-mitigated: challenge` marker, which Cloudflare also
 * sends with HTTP 200, in addition to the classic 403/429/503 responses. The 200 variant
 * used to slip through and be parsed as page content, which looked like "the captcha
 * did nothing".
 *
 * The WebView stays alive until `cf_clearance` is actually present instead of waiting a
 * fixed 20 seconds, so a fast challenge finishes in about a second and a slow one gets up
 * to [CHALLENGE_TIMEOUT_MS]. Locks are per host, so one challenged site no longer stalls
 * every other source in the app.
 */
internal class CloudFareVerificationInterceptor(
    @ApplicationContext private val appContext: Context
) : Interceptor {

    private companion object {
        const val CLEARANCE_COOKIE = "cf_clearance"
        const val CHALLENGE_TIMEOUT_MS = 30_000L
        const val POLL_INTERVAL_MS = 250L
        const val BODY_PEEK_BYTES = 4096L

        val CHALLENGE_CODES = setOf(403, 429, 503)
        val CHALLENGE_MARKERS = listOf(
            "cf_chl_opt",
            "challenge-platform",
            "cf-chl",
            "just a moment",
        )
    }

    private val hostLocks = ConcurrentHashMap<String, ReentrantLock>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var response = chain.proceed(request)

        if (!isChallenge(response)) {
            return response
        }

        // Solving requires the main thread, so blocking the main thread would deadlock.
        if (Looper.myLooper() == Looper.getMainLooper()) {
            response.close()
            throw IOException("Cloudflare challenge must be resolved off the main thread")
        }

        val lock = hostLocks.getOrPut(request.url.host) { ReentrantLock() }
        return lock.withLock {
            response.close()

            val solved = try {
                runBlocking { solveChallenge(request) }
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                throw IOException(e.message, e)
            }

            if (!solved) {
                throw CloudfareVerificationBypassFailedException()
            }

            response = chain.proceed(request)
            if (!isChallenge(response)) {
                return@withLock response
            }

            response.close()
            throw CloudfareVerificationBypassFailedException()
        }
    }

    private fun isChallenge(response: Response): Boolean {
        if (response.header("cf-mitigated")?.equals("challenge", ignoreCase = true) == true) {
            return true
        }

        val server = response.header("Server").orEmpty()
        val looksLikeCloudflare = server.contains("cloudflare", ignoreCase = true) ||
                response.header("cf-ray") != null
        if (!looksLikeCloudflare) {
            return false
        }

        if (response.code in CHALLENGE_CODES) {
            return true
        }

        return response.code == 200 && bodyHasChallengeMarkers(response)
    }

    private fun bodyHasChallengeMarkers(response: Response): Boolean {
        val encoding = response.header("Content-Encoding")
        if (!encoding.isNullOrBlank() && !encoding.equals("identity", ignoreCase = true)) {
            return false
        }

        return try {
            val sample = response.peekBody(BODY_PEEK_BYTES).string()
            CHALLENGE_MARKERS.any { sample.contains(it, ignoreCase = true) }
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun solveChallenge(request: Request): Boolean = withContext(Dispatchers.Main) {
        val url = request.url.toString()
        val cookieManager = CookieManager.getInstance().also { it.setAcceptCookie(true) }
        val userAgent = request.header("User-Agent")
            ?: WebSettings.getDefaultUserAgent(appContext)

        // A clearance bound to an old IP or user agent keeps failing. Drop it before solving.
        cookieManager.setCookie(url, "$CLEARANCE_COOKIE=; Max-Age=0; path=/")

        suspendCancellableCoroutine { continuation ->
            val webView = createWebView(userAgent, cookieManager)
            val handler = Handler(Looper.getMainLooper())
            var pageFinished = false
            var settled = false

            fun settle(solved: Boolean) {
                if (settled) return
                settled = true
                handler.removeCallbacksAndMessages(null)
                cookieManager.flush()
                webView.webViewClient = WebViewClient()
                webView.stopLoading()
                webView.destroy()
                if (continuation.isActive) {
                    continuation.resume(solved)
                }
            }

            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, pageUrl: String) {
                    pageFinished = true
                }
            }

            val deadline = SystemClock.uptimeMillis() + CHALLENGE_TIMEOUT_MS
            val poll = object : Runnable {
                override fun run() {
                    if (settled) return
                    val hasClearance = hasClearance(cookieManager.getCookie(url))
                    if (hasClearance && pageFinished) {
                        return settle(true)
                    }
                    if (SystemClock.uptimeMillis() >= deadline) {
                        return settle(hasClearance)
                    }
                    handler.postDelayed(this, POLL_INTERVAL_MS)
                }
            }

            continuation.invokeOnCancellation { handler.post { settle(false) } }

            Timber.d("Solving Cloudflare challenge on $url")
            handler.postDelayed(poll, POLL_INTERVAL_MS)
            webView.loadUrl(
                url,
                request.headers.toMultimap().mapValues { it.value.firstOrNull().orEmpty() }
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(userAgent: String, cookieManager: CookieManager): WebView =
        WebView(appContext).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.userAgentString = userAgent
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cookieManager.setAcceptThirdPartyCookies(this, true)
        }

    private fun hasClearance(cookieHeader: String?): Boolean =
        cookieHeader
            ?.split(';')
            ?.asSequence()
            ?.map { it.trim() }
            ?.firstOrNull { it.startsWith("$CLEARANCE_COOKIE=") }
            ?.substringAfter('=')
            ?.isNotBlank() == true
}
