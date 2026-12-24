package my.noveldokusha.network.interceptors

import android.content.Context
import android.os.Looper
import android.webkit.CookieManager
import dagger.hilt.android.qualifiers.ApplicationContext
import my.noveldokusha.core.domain.CloudfareVerificationBypassFailedException
import my.noveldokusha.network.challenge.CloudflareChallengeCoordinator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Detects a Cloudflare security verification and hands it to a visible
 * [my.noveldokusha.network.challenge.CloudflareChallengeActivity].
 *
 * Detection accepts the modern `cf-mitigated: challenge` marker (also sent with
 * HTTP 200) in addition to 403/429/503 responses from Cloudflare. The previous
 * implementation used an invisible, unattached WebView: managed challenges
 * never finished and interactive challenges (Turnstile) could not be completed
 * at all, so every protected catalog timed out after 30 seconds. The visible
 * activity lets the user finish either kind of challenge and closes itself as
 * soon as `cf_clearance` exists.
 *
 * Locks are per host, so one challenged site does not stall other sources.
 */
internal class CloudFareVerificationInterceptor(
    @ApplicationContext private val appContext: Context
) : Interceptor {

    private companion object {
        const val CLEARANCE_COOKIE = "cf_clearance"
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

        // Opening the activity requires the main thread, so blocking the main thread would deadlock.
        if (Looper.myLooper() == Looper.getMainLooper()) {
            response.close()
            throw IOException("Cloudflare challenge must be resolved off the main thread")
        }

        val lock = hostLocks.getOrPut(request.url.host) { ReentrantLock() }
        return lock.withLock {
            response.close()

            clearStaleClearance(request)

            val result = try {
                CloudflareChallengeCoordinator.solve(
                    context = appContext,
                    url = request.url.toString(),
                    userAgent = request.header("User-Agent"),
                    isCancelled = { chain.call().isCanceled() },
                )
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                throw IOException(e.message, e)
            }

            when (result) {
                CloudflareChallengeCoordinator.Result.SOLVED -> Unit
                CloudflareChallengeCoordinator.Result.BLOCKED ->
                    throw CloudfareVerificationBypassFailedException(
                        "Cloudflare blocked this request from the current network " +
                                "(blocked page). Try another network or VPN server."
                    )
                CloudflareChallengeCoordinator.Result.FAILED ->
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

    /**
     * A clearance bound to an old IP/user agent keeps failing, and domain
     * cookies need to be cleared on the domain itself as well as host-only.
     */
    private fun clearStaleClearance(request: Request) {
        val host = request.url.host
        val baseHost = host.removePrefix("www.")
        val origin = "${request.url.scheme}://$host/"
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        listOf(
            "$CLEARANCE_COOKIE=; Max-Age=0; path=/",
            "$CLEARANCE_COOKIE=; Max-Age=0; path=/; domain=$host",
            "$CLEARANCE_COOKIE=; Max-Age=0; path=/; domain=.$host",
            "$CLEARANCE_COOKIE=; Max-Age=0; path=/; domain=$baseHost",
            "$CLEARANCE_COOKIE=; Max-Age=0; path=/; domain=.$baseHost",
        ).distinct().forEach { cookie ->
            runCatching { cookieManager.setCookie(origin, cookie) }
        }
        cookieManager.flush()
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
}
