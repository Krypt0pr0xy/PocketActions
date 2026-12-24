package app.pocketactions.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfURL
import platform.Foundation.writeToURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.darwin.NSObject

/** Oberster sichtbarer Controller, um Dialoge (Dateiauswahl, Scanner) zu zeigen. */
internal fun topController(): UIViewController? {
    var c = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (c?.presentedViewController != null) c = c.presentedViewController
    return c
}

private class PickerDelegate(val onPicked: (List<NSURL>) -> Unit, val onCancel: () -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) =
        onPicked(didPickDocumentsAtURLs.filterIsInstance<NSURL>())
    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = onCancel()
}

/** Datei in "Dateien" sichern (Export der Datensicherung). */
@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberSaveFile(onDone: (Boolean) -> Unit): ((name: String, content: String) -> Unit)? {
    val holder = remember { arrayOfNulls<PickerDelegate>(1) }
    return { name, content ->
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + name.replace("/", "_"))
        @Suppress("CAST_NEVER_SUCCEEDS")
        val ok = (NSString.create(string = content)).writeToURL(url, atomically = true, encoding = NSUTF8StringEncoding, error = null)
        if (!ok) onDone(false) else {
            val d = PickerDelegate({ onDone(it.isNotEmpty()); holder[0] = null }, { onDone(false); holder[0] = null })
            holder[0] = d
            val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
            picker.delegate = d
            topController()?.presentViewController(picker, animated = true, completion = null) ?: onDone(false)
        }
    }
}

/** JSON-Datei aus "Dateien" öffnen (Import der Datensicherung). */
@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberOpenFile(onText: (String) -> Unit): (() -> Unit)? {
    val holder = remember { arrayOfNulls<PickerDelegate>(1) }
    return {
        val d = PickerDelegate({ urls ->
            holder[0] = null
            val u = urls.firstOrNull() ?: return@PickerDelegate
            val access = u.startAccessingSecurityScopedResource()
            val text = NSString.stringWithContentsOfURL(u, encoding = NSUTF8StringEncoding, error = null)
            if (access) u.stopAccessingSecurityScopedResource()
            text?.let(onText)
        }, { holder[0] = null })
        holder[0] = d
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOfNotNull(UTTypeJSON, UTTypePlainText), asCopy = true)
        picker.delegate = d
        topController()?.presentViewController(picker, animated = true, completion = null)
    }
}
