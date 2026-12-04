package ch.pocketactions.app

import android.content.Intent
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

/**
 * Nimmt geteilte Links (z. B. aus der Galaxus- oder Brack-App: "Teilen" -> PocketActions)
 * entgegen und reicht sie an Flutter weiter.
 */
class MainActivity : FlutterActivity() {
    private var channel: MethodChannel? = null
    private var pendingText: String? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        pendingText = extractText(intent)
        channel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "pocketactions/share").also {
            it.setMethodCallHandler { call, result ->
                if (call.method == "getInitialShare") {
                    result.success(pendingText)
                    pendingText = null
                } else {
                    result.notImplemented()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val text = extractText(intent) ?: return
        channel?.invokeMethod("onShare", text)
    }

    private fun extractText(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        return intent.getStringExtra(Intent.EXTRA_TEXT)
    }
}
