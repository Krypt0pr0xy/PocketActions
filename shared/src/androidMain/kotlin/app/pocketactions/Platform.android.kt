package app.pocketactions

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun localOffsetMillis(t: Long): Int = java.util.TimeZone.getDefault().getOffset(t)

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

/** App-Kontext (gesetzt von App bzw. Hintergrundprüfung) – für Cookies und User-Agent der WebView. */
object AndroidContext {
    @Volatile var app: Context? = null

    /** User-Agent der System-WebView: Cookies aus dem Browser der App (z. B. nach gelöstem Captcha) passen dazu. */
    val webViewUserAgent: String? by lazy { app?.let { runCatching { WebSettings.getDefaultUserAgent(it) }.getOrNull() } }

    val cookies: CookieManager? get() = if (app == null) null else runCatching { CookieManager.getInstance() }.getOrNull()
}

actual fun httpOnce(url: String, timeoutMs: Int, maxBytes: Int, userAgent: String, acceptLanguage: String): RawResponse {
    val c = URL(url).openConnection() as HttpURLConnection
    c.instanceFollowRedirects = false
    c.connectTimeout = timeoutMs
    c.readTimeout = timeoutMs
    // Gleiche Cookies und gleicher User-Agent wie im Browser der App: Wer dort ein Captcha löst,
    // bleibt auch für die Abrufe der App freigeschaltet (so empfiehlt es z. B. DataDome für Apps).
    val cm = AndroidContext.cookies
    c.setRequestProperty("User-Agent", AndroidContext.webViewUserAgent ?: userAgent)
    cm?.getCookie(url)?.takeIf { it.isNotBlank() }?.let { c.setRequestProperty("Cookie", it) }
    c.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
    c.setRequestProperty("Accept-Encoding", "gzip")
    c.setRequestProperty("Accept-Language", acceptLanguage)
    try {
        val code = c.responseCode
        if (cm != null) {
            c.headerFields.entries.filter { it.key.equals("Set-Cookie", true) }.flatMap { it.value }.forEach { cm.setCookie(url, it) }
            cm.flush()
        }
        if (code in 300..399) return RawResponse(code, ByteArray(0), null, c.getHeaderField("Location"))
        val raw = (if (code >= 400) c.errorStream else c.inputStream) ?: return RawResponse(code, ByteArray(0), c.contentType)
        val input = if ("gzip".equals(c.contentEncoding, true)) GZIPInputStream(raw) else raw
        val out = ByteArrayOutputStream()
        input.use {
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = it.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > maxBytes) break
            }
        }
        return RawResponse(code, out.toByteArray(), c.contentType)
    } finally {
        c.disconnect()
    }
}
