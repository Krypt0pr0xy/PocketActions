package app.pocketactions.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.pocketactions.net.Http
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard

actual fun decodeImage(bytes: ByteArray, maxPx: Int): ImageBitmap? {
    val img = Image.makeFromEncoded(bytes)
    val w = img.width
    val h = img.height
    if (w <= 0 || h <= 0 || w.toLong() * h > 100_000_000L) return null
    if (w <= maxPx * 2) return img.toComposeImageBitmap()
    val nw = maxPx
    val nh = (h.toLong() * maxPx / w).toInt().coerceAtLeast(1)
    val surface = Surface.makeRasterN32Premul(nw, nh)
    surface.canvas.drawImageRect(img, Rect.makeWH(nw.toFloat(), nh.toFloat()))
    return surface.makeImageSnapshot().toComposeImageBitmap()
}

@Composable
actual fun rememberOpenUrl(): (String) -> Unit = { url ->
    if (Http.isWebUrl(url)) NSURL.URLWithString(url)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
}

@Composable
actual fun rememberClipboard(): () -> String? = { UIPasteboard.generalPasteboard.string }

@androidx.compose.runtime.Composable
actual fun rememberScanner(onResult: (String) -> Unit): (() -> Unit)? = null

@androidx.compose.runtime.Composable
actual fun rememberSaveFile(onDone: (Boolean) -> Unit): ((name: String, content: String) -> Unit)? = null

@androidx.compose.runtime.Composable
actual fun rememberOpenFile(onText: (String) -> Unit): (() -> Unit)? = null
