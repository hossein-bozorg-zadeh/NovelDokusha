package my.noveldokusha.network.challenge

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Process
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Coordinates Cloudflare verification between the OkHttp interceptor (which
 * blocks a network thread) and [CloudflareChallengeActivity] (which shows a
 * visible WebView on the main thread so the user can finish an interactive
 * challenge).
 *
 * Only one verification window is shown at a time; concurrent requests for
 * other hosts wait on the lock and reuse the resulting cookies afterwards.
 */
internal object CloudflareChallengeCoordinator {

    /** How long the user has to finish a challenge before the request fails. */
    const val CHALLENGE_TIMEOUT_MS = 45_000L

    private const val CANCEL_POLL_MS = 250L

    enum class Result {
        /** A `cf_clearance` cookie was obtained. */
        SOLVED,

        /** Cloudflare served an explicit block page, so retrying cannot help. */
        BLOCKED,

        /** The window was cancelled, timed out, or could not be opened. */
        FAILED,
    }

    private class Pending(
        val id: String,
        val deferred: CompletableDeferred<Result>,
    )

    private val lock = ReentrantLock()

    @Volatile
    private var pending: Pending? = null

    @Volatile
    private var activityRef: WeakReference<CloudflareChallengeActivity>? = null

    fun isWaiting(id: String): Boolean {
        val current = pending
        return current != null && current.id == id && current.deferred.isActive
    }

    fun attach(activity: CloudflareChallengeActivity) {
        activityRef = WeakReference(activity)
    }

    fun detach(activity: CloudflareChallengeActivity) {
        if (activityRef?.get() === activity) activityRef = null
    }

    fun complete(id: String, result: Result) {
        val current = pending
        if (current != null && current.id == id) {
            current.deferred.complete(result)
        }
    }

    /**
     * Opens [CloudflareChallengeActivity] for [url] and blocks until the
     * activity reports a `cf_clearance` cookie, an explicit Cloudflare block,
     * the user cancels, [CHALLENGE_TIMEOUT_MS] elapses, or the HTTP call is
     * cancelled.
     */
    fun solve(
        context: Context,
        url: String,
        userAgent: String?,
        isCancelled: () -> Boolean = { false },
    ): Result = lock.withLock {
        // Android blocks activity starts from the background, and a visible
        // verification window is only reasonable while the user is in the app.
        if (!isAppInForeground(context)) return Result.FAILED

        val id = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<Result>()
        val current = Pending(id, deferred)
        pending = current

        val intent = Intent(context, CloudflareChallengeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(CloudflareChallengeActivity.EXTRA_REQUEST_ID, id)
            putExtra(CloudflareChallengeActivity.EXTRA_URL, url)
            putExtra(CloudflareChallengeActivity.EXTRA_USER_AGENT, userAgent.orEmpty())
        }
        Handler(Looper.getMainLooper()).post {
            runCatching { context.startActivity(intent) }
                .onFailure { deferred.complete(Result.FAILED) }
        }

        try {
            runBlocking {
                var outcome = Result.FAILED
                withTimeoutOrNull(CHALLENGE_TIMEOUT_MS) {
                    while (!isCancelled()) {
                        val result = withTimeoutOrNull(CANCEL_POLL_MS) { deferred.await() }
                        if (result != null) {
                            outcome = result
                            break
                        }
                    }
                }
                outcome
            }
        } finally {
            if (deferred.isActive) deferred.complete(Result.FAILED)
            if (pending === current) pending = null
            Handler(Looper.getMainLooper()).post {
                activityRef?.get()?.dismissChallenge(id)
            }
        }
    }

    private fun isAppInForeground(context: Context): Boolean {
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return true
        val importance = activityManager.runningAppProcesses
            ?.firstOrNull { it.pid == Process.myPid() }
            ?.importance
            ?: return true
        return importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }
}
