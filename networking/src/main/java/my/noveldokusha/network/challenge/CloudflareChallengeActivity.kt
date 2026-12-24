package my.noveldokusha.network.challenge

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import my.noveldokusha.networking.R

/**
 * Visible WebView that lets the user finish a Cloudflare challenge (managed or
 * interactive) for the app's requests. It closes as soon as a non-empty
 * `cf_clearance` cookie exists for [EXTRA_URL]; the waiting interceptor then
 * retries the original request with the shared cookie jar.
 */
class CloudflareChallengeActivity : Activity() {

    internal companion object {
        const val EXTRA_REQUEST_ID = "request_id"
        const val EXTRA_URL = "url"
        const val EXTRA_USER_AGENT = "user_agent"

        private const val POLL_INTERVAL_MS = 250L
        private const val SAFETY_TIMEOUT_MS = 70_000L
        private const val CLEARANCE_COOKIE = "cf_clearance"

        // Cloudflare's explicit WAF block page. It never sets cf_clearance, so
        // waiting for the full timeout would only keep the user staring at it.
        private const val BLOCK_DETECTION_SCRIPT =
            "(function(){" +
                "var text=(document.title||'')+'\\n'+((document.body&&document.body.innerText)||'');" +
                "var markers=['Sorry, you have been blocked','You are unable to access'," +
                "'Attention Required! | Cloudflare','Error 1020'];" +
                "for(var i=0;i<markers.length;i++){if(text.indexOf(markers[i])>=0)return true;}" +
                "return false;})()"
    }

    private var requestId: String = ""
    private var targetUrl: String = ""
    private var settled = false
    private var startedAt = 0L
    private var webView: WebView? = null

    private val handler = Handler(Looper.getMainLooper())

    private val poll = object : Runnable {
        override fun run() {
            if (settled) return
            if (hasClearance()) {
                finishWith(CloudflareChallengeCoordinator.Result.SOLVED)
                return
            }
            if (SystemClock.uptimeMillis() - startedAt >= SAFETY_TIMEOUT_MS) {
                finishWith(CloudflareChallengeCoordinator.Result.FAILED)
                return
            }
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestId = intent.getStringExtra(EXTRA_REQUEST_ID).orEmpty()
        targetUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
        if (requestId.isEmpty() || targetUrl.isEmpty() ||
            !CloudflareChallengeCoordinator.isWaiting(requestId)
        ) {
            finish()
            return
        }
        startedAt = SystemClock.uptimeMillis()
        CloudflareChallengeCoordinator.attach(this)
        buildContent()
        handler.postDelayed(poll, POLL_INTERVAL_MS)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildContent() {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(20), dp(24), dp(20), dp(12))
        }

        val title = TextView(this).apply {
            text = getString(R.string.cloudflare_challenge_title, hostOf(targetUrl))
            textSize = 20f
            setTextColor(Color.BLACK)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)

        val message = TextView(this).apply {
            text = getString(R.string.cloudflare_challenge_message)
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(6), 0, dp(12))
        }
        root.addView(message)

        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            val userAgent = intent.getStringExtra(EXTRA_USER_AGENT).orEmpty()
            if (userAgent.isNotBlank()) settings.userAgentString = userAgent
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val target = view ?: return
                    target.evaluateJavascript(BLOCK_DETECTION_SCRIPT) { result ->
                        if (result == "true") {
                            finishWith(CloudflareChallengeCoordinator.Result.BLOCKED)
                        }
                    }
                }
            }
        }
        val cookieManager = CookieManager.getInstance().also { it.setAcceptCookie(true) }
        cookieManager.setAcceptThirdPartyCookies(web, true)
        root.addView(
            web,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        webView = web

        val cancel = Button(this).apply {
            text = getString(R.string.cloudflare_challenge_cancel)
            setOnClickListener { finishWith(CloudflareChallengeCoordinator.Result.FAILED) }
        }
        root.addView(
            cancel,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        )

        setContentView(root)
        web.loadUrl(targetUrl)
    }

    private fun hostOf(url: String): String = runCatching {
        android.net.Uri.parse(url).host
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: url

    private fun hasClearance(): Boolean {
        val cookie = CookieManager.getInstance().getCookie(targetUrl) ?: return false
        return cookie.split(';').any { entry ->
            val trimmed = entry.trim()
            trimmed.startsWith("$CLEARANCE_COOKIE=") &&
                trimmed.substringAfter('=').isNotBlank()
        }
    }

    internal fun dismissChallenge(id: String) {
        if (id != requestId) return
        runOnUiThread { finishWith(CloudflareChallengeCoordinator.Result.FAILED) }
    }

    private fun finishWith(result: CloudflareChallengeCoordinator.Result) {
        if (settled) return
        settled = true
        handler.removeCallbacksAndMessages(null)
        CookieManager.getInstance().flush()
        CloudflareChallengeCoordinator.complete(requestId, result)
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        finishWith(CloudflareChallengeCoordinator.Result.FAILED)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (!settled && requestId.isNotEmpty()) {
            settled = true
            CloudflareChallengeCoordinator.complete(
                requestId,
                CloudflareChallengeCoordinator.Result.FAILED
            )
        }
        webView?.let { web ->
            web.stopLoading()
            web.webViewClient = WebViewClient()
            web.destroy()
        }
        webView = null
        CloudflareChallengeCoordinator.detach(this)
        super.onDestroy()
    }
}
