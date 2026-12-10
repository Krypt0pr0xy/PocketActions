package app.pocketactions.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import app.pocketactions.net.Http

actual fun decodeImage(bytes: ByteArray, maxPx: Int): ImageBitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    if (o.outWidth <= 0 || o.outHeight <= 0 || o.outWidth.toLong() * o.outHeight > 100_000_000L) return null
    var sample = 1
    while (o.outWidth / (sample * 2) >= maxPx && o.outHeight / (sample * 2) >= maxPx / 2) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}

@Composable
actual fun rememberOpenUrl(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { url ->
            if (Http.isWebUrl(url)) runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}

@Composable
actual fun rememberClipboard(): () -> String? {
    val context = LocalContext.current
    return remember(context) {
        {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        }
    }
}

@Composable
actual fun rememberScanner(onResult: (String) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val cb = androidx.compose.runtime.rememberUpdatedState(onResult)
    return remember(context) {
        {
            // Scanner-Oberfläche und Kamera laufen in den Google-Play-Diensten (keine Berechtigung in der App)
            com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(context).startScan()
                .addOnSuccessListener { b -> b.rawValue?.takeIf { it.isNotBlank() }?.let { cb.value(it) } }
                .addOnFailureListener { e ->
                    android.widget.Toast.makeText(context, "Scanner nicht verfügbar (Google-Play-Dienste): ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                }
        }
    }
}
