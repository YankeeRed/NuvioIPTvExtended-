/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia.music

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nuvio.mobilemedia.MediaHeader
import com.nuvio.mobilemedia.R
import kotlin.concurrent.thread

/**
 * Spotify's own sign-in page. Once it is done, the sign-in goes to the open profile, encrypted, and this page forgets
 * it again. Was somebody signed in before, that is tried first, without typing anything. What is typed goes to Spotify only; the app doesn't see it.
 */
class SpotifyLoginActivity : ComponentActivity() {
    private val main = Handler(Looper.getMainLooper())
    private var loading by mutableStateOf(true)
    /** Signed in; now getting the key. */
    private var reading by mutableStateOf(false)
    @Volatile private var ended = false
    /** What Spotify left once somebody was signed in. */
    @Volatile private var login: String? = null
    /** Trying the sign-in of last time. */
    private var again = false
    private var web: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        forget()
        runCatching { library.spotifyWeb.run { init(applicationContext); kept() } }.getOrNull()?.let { cookies ->
            again = true
            val jar = CookieManager.getInstance()
            cookies.split(';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { jar.setCookie("https://open.spotify.com", "$it; Domain=.spotify.com; Path=/; Secure") }
        }
        setContent {
            MaterialTheme(darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = MusicPalette.background) {
                    Column(Modifier.safeDrawingPadding()) {
                        Box(Modifier.padding(horizontal = 16.dp)) { MediaHeader(stringResource(R.string.mimp_account), onBack = { finish() }) }
                        if (loading && !reading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Box(Modifier.weight(1f)) {
                            AndroidView({ page() }, Modifier.fillMaxSize())
                            if (reading) Surface(Modifier.fillMaxSize(), color = MusicPalette.background) {
                                Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                                    CircularProgressIndicator()
                                    Text(stringResource(R.string.mimp_reading), color = MusicPalette.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun page(): WebView = WebView(this).also { view ->
        web = view
        // Without this the page is told that it is 0 high, and Spotify's form, as high as the page, stays out of sight.
        view.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        // Spotify turns away browsers inside apps that say so.
        view.settings.userAgentString = view.settings.userAgentString.replace("; wv", "").replace(Regex(" Version/[0-9.]+"), "")
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
        view.webViewClient = object : WebViewClient() {
            // Only web pages: "Open the app" links stay out.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "https"
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { loading = true; look() }
            override fun onPageFinished(view: WebView, url: String?) { loading = false; look() }
            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) = look()
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                // The web player shows its key with every question it asks Spotify.
                if (reading && !ended && request.url.host == "api-partner.spotify.com") {
                    fun head(name: String) = request.requestHeaders.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
                    val access = head("authorization")?.removePrefix("Bearer ")?.takeIf { it.isNotBlank() }
                    if (access != null) end(SpotifyKey(access, head("client-token"), head("spotify-app-version")))
                }
                return null
            }
        }
        view.loadUrl(SIGN_IN)
    }

    /** Spotify leaves this cookie once somebody is signed in. */
    private fun look() {
        if (reading || ended) return
        val cookies = CookieManager.getInstance().getCookie("https://open.spotify.com") ?: return
        if (cookies.split(';').none { it.trim().startsWith("sp_dc=") }) return
        reading = true
        main.postDelayed(giveUp, 45_000L)
        thread {
            val signedIn = cookies.split(';').map { it.trim() }.filter { it.startsWith("sp_dc=") || it.startsWith("sp_key=") }.joinToString("; ")
            login = signedIn
            val key = runCatching { library.spotifyWeb.keyFrom(signedIn) }.getOrNull()
            if (key != null) end(key)
            else main.post {
                // Otherwise the web player itself fetches the key; a phone's browser would only be sent to the app.
                if (!ended) web?.run { settings.userAgentString = SpotifyWebStore.AGENT; loadUrl("https://open.spotify.com/") }
            }
        }
    }

    private val giveUp = Runnable { end(null) }

    private fun end(key: SpotifyKey?) {
        main.post {
            if (ended) return@post
            if (key == null && again) {
                // Spotify no longer knows that sign-in: a new one then.
                again = false
                main.removeCallbacks(giveUp)
                runCatching { library.spotifyWeb.forgetKept() }
                forget()
                reading = false
                web?.loadUrl(SIGN_IN)
                return@post
            }
            ended = true
            // The profile may have been closed in between.
            runCatching { if (key != null) library.spotifyWeb.signedIn(key, login) else library.spotifyWeb.signInFailed() }
            finish()
        }
    }

    /** Takes Spotify's cookies and storage out of the app's browser. */
    private fun forget() {
        val jar = CookieManager.getInstance()
        for (site in listOf("https://open.spotify.com", "https://accounts.spotify.com")) {
            jar.getCookie(site)?.split(';')?.map { it.substringBefore('=').trim() }?.filter { it.isNotEmpty() }?.forEach { name ->
                val gone = "$name=; Path=/; Max-Age=0; Secure"
                jar.setCookie(site, gone)
                jar.setCookie(site, "$gone; Domain=.spotify.com")
            }
            WebStorage.getInstance().deleteOrigin(site)
        }
        jar.flush()
    }

    override fun onDestroy() {
        ended = true
        main.removeCallbacksAndMessages(null)
        web?.run { stopLoading(); destroy() }
        web = null
        forget()
        super.onDestroy()
    }

    private companion object {
        const val SIGN_IN = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
    }
}
