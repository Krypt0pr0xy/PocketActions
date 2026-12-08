package app.pocketactions.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import app.pocketactions.net.Http
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun ShopWebView(url: String, modifier: Modifier, onPage: (url: String, html: String) -> Unit) {
    var view by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var lastSig by remember { mutableStateOf("") }

    fun read(w: WebView, force: Boolean) {
        // Erst nur Länge + Adresse vergleichen, ganzes HTML nur bei Änderung holen
        w.evaluateJavascript("(document.documentElement.outerHTML.length + '|' + location.href)") { sigJson ->
            val sig = runCatching { (Json.parseToJsonElement(sigJson) as JsonPrimitive).content }.getOrNull() ?: return@evaluateJavascript
            if (!force && sig == lastSig) return@evaluateJavascript
            lastSig = sig
            w.evaluateJavascript("document.documentElement.outerHTML") { htmlJson ->
                val html = runCatching { (Json.parseToJsonElement(htmlJson) as JsonPrimitive).content }.getOrNull() ?: return@evaluateJavascript
                onPage(sig.substringAfter('|'), html)
            }
        }
    }

    BackHandler(enabled = canGoBack) { view?.goBack() }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webViewClient = object : WebViewClient() {
                    // Nur Web-Links in der App öffnen (keine intent:, market: …)
                    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = !Http.isWebUrl(r.url.toString())
                    override fun onPageFinished(v: WebView, u: String?) {
                        canGoBack = v.canGoBack()
                        read(v, force = true)
                    }
                    override fun doUpdateVisitedHistory(v: WebView, u: String?, isReload: Boolean) {
                        canGoBack = v.canGoBack()
                    }
                }
                loadUrl(url)
                view = this
            }
        },
    )

    // Inhalte, die per Script nachgeladen werden (z. B. Suchtreffer), regelmässig neu lesen
    LaunchedEffect(view) {
        val w = view ?: return@LaunchedEffect
        while (true) {
            delay(1500)
            read(w, force = false)
        }
    }
    DisposableEffect(Unit) { onDispose { view?.destroy() } }
}
