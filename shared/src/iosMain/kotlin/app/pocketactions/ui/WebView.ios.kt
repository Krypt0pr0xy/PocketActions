package app.pocketactions.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import app.pocketactions.net.Http
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.cValue
import kotlinx.coroutines.delay
import platform.CoreGraphics.CGRect
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import platform.darwin.NSObject

/** In-App-Browser (WKWebView): liest das angezeigte HTML wie auf Android, damit Treffer übernommen werden können. */
@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun ShopWebView(url: String, modifier: Modifier, onPage: (url: String, html: String) -> Unit) {
    var view by remember { mutableStateOf<WKWebView?>(null) }
    var lastSig by remember { mutableStateOf("") }

    fun read(w: WKWebView, force: Boolean) {
        w.evaluateJavaScript("(document.documentElement.outerHTML.length + '|' + location.href)") { sig, _ ->
            val s = sig as? String ?: return@evaluateJavaScript
            if (!force && s == lastSig) return@evaluateJavaScript
            lastSig = s
            w.evaluateJavaScript("document.documentElement.outerHTML") { html, _ ->
                (html as? String)?.let { onPage(s.substringAfter('|'), it) }
            }
        }
    }

    val delegate = remember {
        object : NSObject(), WKNavigationDelegateProtocol {
            override fun webView(webView: WKWebView, didFinishNavigation: WKNavigation?) = read(webView, force = true)

            // Nur Web-Links in der App öffnen
            override fun webView(
                webView: WKWebView,
                decidePolicyForNavigationAction: WKNavigationAction,
                decisionHandler: (WKNavigationActionPolicy) -> Unit,
            ) {
                val u = decidePolicyForNavigationAction.request.URL?.absoluteString ?: ""
                decisionHandler(if (Http.isWebUrl(u) || u == "about:blank") WKNavigationActionPolicy.WKNavigationActionPolicyAllow else WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
            }
        }
    }

    UIKitView(
        modifier = modifier,
        factory = {
            val cfg = WKWebViewConfiguration()
            cfg.websiteDataStore = WKWebsiteDataStore.defaultDataStore()
            WKWebView(frame = cValue<CGRect>(), configuration = cfg).apply {
                navigationDelegate = delegate
                allowsBackForwardNavigationGestures = true  // Wischen = Zurück
                NSURL.URLWithString(url)?.let { loadRequest(NSURLRequest.requestWithURL(it)) }
                view = this
            }
        },
    )

    LaunchedEffect(view) {
        val w = view ?: return@LaunchedEffect
        while (true) {
            delay(1500)
            read(w, force = false)
        }
    }
    DisposableEffect(Unit) { onDispose { view?.stopLoading(); view?.navigationDelegate = null } }
}
