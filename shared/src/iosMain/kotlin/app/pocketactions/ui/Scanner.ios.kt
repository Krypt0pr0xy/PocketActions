package app.pocketactions.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureMetadataOutput
import platform.AVFoundation.AVCaptureMetadataOutputObjectsDelegateProtocol
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMetadataMachineReadableCodeObject
import platform.AVFoundation.AVMetadataObjectTypeCode128Code
import platform.AVFoundation.AVMetadataObjectTypeEAN13Code
import platform.AVFoundation.AVMetadataObjectTypeEAN8Code
import platform.AVFoundation.AVMetadataObjectTypeQRCode
import platform.AVFoundation.AVMetadataObjectTypeUPCECode
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeSystem
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIControlStateNormal
import platform.UIKit.UIViewController
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSSelectorFromString
import kotlinx.cinterop.ObjCAction

/** Barcode/QR mit der Kamera (AVFoundation): Vollbild, beim ersten Code schliessen. */
@OptIn(ExperimentalForeignApi::class)
private class ScannerController(val onResult: (String) -> Unit) : UIViewController(nibName = null, bundle = null), AVCaptureMetadataOutputObjectsDelegateProtocol {
    private val session = AVCaptureSession()
    private var done = false

    override fun viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.blackColor
        val device = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo)
        val input = device?.let { AVCaptureDeviceInput.deviceInputWithDevice(it, error = null) }
        if (input == null || !session.canAddInput(input)) { close(); return }
        session.addInput(input)
        val out = AVCaptureMetadataOutput()
        if (!session.canAddOutput(out)) { close(); return }
        session.addOutput(out)
        out.setMetadataObjectsDelegate(this, queue = dispatch_get_main_queue())
        val wanted = listOf(AVMetadataObjectTypeEAN13Code, AVMetadataObjectTypeEAN8Code, AVMetadataObjectTypeUPCECode, AVMetadataObjectTypeCode128Code, AVMetadataObjectTypeQRCode)
        out.metadataObjectTypes = wanted.filter { out.availableMetadataObjectTypes.contains(it) }
        val preview = AVCaptureVideoPreviewLayer(session = session)
        preview.videoGravity = AVLayerVideoGravityResizeAspectFill
        preview.setFrame(view.layer.bounds)
        view.layer.addSublayer(preview)
        val b = UIButton.buttonWithType(UIButtonTypeSystem)
        b.setTitle("Abbrechen", forState = UIControlStateNormal)
        b.setTitleColor(UIColor.whiteColor, forState = UIControlStateNormal)
        b.setFrame(CGRectMake(20.0, 50.0, 120.0, 44.0))
        b.addTarget(this, action = NSSelectorFromString("cancel"), forControlEvents = UIControlEventTouchUpInside)
        view.addSubview(b)
        dispatch_async(dispatch_get_global_queue(0, 0u)) { session.startRunning() }
    }

    @ObjCAction
    fun cancel() = close()

    private fun close() {
        if (session.running) session.stopRunning()
        dismissViewControllerAnimated(true, completion = null)
    }

    override fun captureOutput(output: AVCaptureOutput, didOutputMetadataObjects: List<*>, fromConnection: AVCaptureConnection) {
        if (done) return
        val code = didOutputMetadataObjects.filterIsInstance<AVMetadataMachineReadableCodeObject>().firstNotNullOfOrNull { it.stringValue } ?: return
        done = true
        close()
        onResult(code)
    }
}

@Composable
actual fun rememberScanner(onResult: (String) -> Unit): (() -> Unit)? = remember(onResult) {
    {
        val c = ScannerController(onResult)
        c.modalPresentationStyle = platform.UIKit.UIModalPresentationFullScreen
        topController()?.presentViewController(c, animated = true, completion = null)
    }
}
