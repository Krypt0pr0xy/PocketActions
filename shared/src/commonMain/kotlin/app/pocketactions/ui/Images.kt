package app.pocketactions.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import app.pocketactions.net.Http
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Small image loader: downloads, scales down to [maxPx] and keeps ~16 MB of bitmaps in memory. */
object Images {
    /** Replaceable for UI tests (no network). */
    var download: (String) -> ByteArray? = { url -> runCatching { Http.get(url, 8_000, 3_000_000).takeIf { it.code == 200 }?.body }.getOrNull() }

    // LRU cache of ~16 MB; only touched from the UI thread (decoding runs on the IO dispatcher)
    private val cache = LinkedHashMap<String, ImageBitmap>()
    private var cacheBytes = 0L
    private const val CACHE_MAX = 16L * 1024 * 1024
    private val failed = HashSet<String>()

    suspend fun load(url: String, maxPx: Int): ImageBitmap? {
        if (!Http.isWebUrl(url)) return null
        val key = "$url@$maxPx"
        cache.remove(key)?.let { cache[key] = it; return it }
        if (key in failed) return null
        val bmp = withContext(app.pocketactions.ioDispatcher) {
            val bytes = download(url) ?: return@withContext null
            runCatching { decodeImage(bytes, maxPx) }.getOrNull()
        }
        if (bmp == null) failed += key else put(key, bmp)
        return bmp
    }

    // Bild-Adresse von Produktseiten (og:image / schema.org), höchstens 3 Abrufe gleichzeitig
    private val pageImages = HashMap<String, String?>()
    private val pageLimit = kotlinx.coroutines.sync.Semaphore(3)

    /** Replaceable for UI tests (no network). */
    var fetchPage: (String) -> String? = { url -> Http.get(url, 10_000).takeIf { it.code == 200 }?.text() }

    suspend fun pageImage(pageUrl: String): String? {
        if (!Http.isWebUrl(pageUrl)) return null
        if (pageImages.containsKey(pageUrl)) return pageImages[pageUrl]
        val u = pageLimit.withPermit {
            withContext(app.pocketactions.ioDispatcher) {
                runCatching { fetchPage(pageUrl)?.let { app.pocketactions.net.Scraper.parseProductPage(it, pageUrl).imageUrl } }.getOrNull()
            }
        }
        pageImages[pageUrl] = u
        return u
    }

    private fun put(key: String, b: ImageBitmap) {
        cache[key] = b
        cacheBytes += b.width.toLong() * b.height * 4
        while (cacheBytes > CACHE_MAX && cache.size > 1) {
            val first = cache.keys.first()
            cache.remove(first)?.let { cacheBytes -= it.width.toLong() * it.height * 4 }
        }
    }
}

/**
 * Decodes an image, scaled down so that it is about [maxPx] wide (>100 MP is refused: decompression bombs).
 */
expect fun decodeImage(bytes: ByteArray, maxPx: Int): ImageBitmap?

/** Remote image with a neutral placeholder; [maxPx] = decode size. */
@Composable
fun RemoteImage(url: String?, contentDescription: String?, modifier: Modifier, shape: Shape, maxPx: Int = 300) {
    // a failed image disappears instead of leaving an empty box
    var done by remember(url) { mutableStateOf(false) }
    var img by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        img = url?.let { Images.load(it, maxPx) }
        done = true
    }
    if (done && img == null) return
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        img?.let { Image(it, contentDescription, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) }
    }
}
