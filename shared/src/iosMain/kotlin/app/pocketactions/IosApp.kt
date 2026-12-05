package app.pocketactions

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.window.ComposeUIViewController
import app.pocketactions.data.KFile
import app.pocketactions.data.Note
import app.pocketactions.data.Settings
import app.pocketactions.data.Store
import app.pocketactions.data.ThemeMode
import app.pocketactions.ui.AppTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import platform.BackgroundTasks.BGAppRefreshTask
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSDate
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.UIKit.UIViewController
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

/** Einstieg der iPhone-App (aus Swift): Zustand, Hintergrundprüfung, Benachrichtigungen. */
object IosApp {
    const val TASK = "app.pocketactions.refresh"

    val dir: KFile by lazy {
        val base = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
        KFile("$base/PocketActions").also { it.mkdirs() }
    }
    private val store by lazy { Store(dir) }

    val state: AppState by lazy {
        AppState(store, MainScope()).also { a ->
            a.onSettingsChanged = { s ->
                schedule(s)
                if (s.notifications) requestNotifications()
            }
            a.onNotes = { it.forEach(::show) }
            a.start()
        }
    }

    private val delegate = NoteDelegate()

    /** Aus application(_:didFinishLaunchingWithOptions:) aufrufen. */
    fun setup() {
        UNUserNotificationCenter.currentNotificationCenter().delegate = delegate
        BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(TASK, usingQueue = null) { task ->
            (task as? BGAppRefreshTask)?.let { refresh(it) }
        }
        schedule(store.loadSettings())
        requestNotifications()
    }

    fun onResume() = state.reload()

    /** Geteilter Link (Share-Extension / URL). */
    fun share(text: String) = state.handleShared(text)

    fun schedule(s: Settings) {
        val bg = BGTaskScheduler.sharedScheduler
        bg.cancelTaskRequestWithIdentifier(TASK)
        val req = BGAppRefreshTaskRequest(identifier = TASK)
        req.earliestBeginDate = NSDate.dateWithTimeIntervalSince1970((nowMillis() + s.intervalHours * 3_600_000L) / 1000.0)
        bg.submitTaskRequest(req, error = null)
    }

    private fun refresh(task: BGAppRefreshTask) {
        schedule(store.loadSettings())
        val job = CoroutineScope(Dispatchers.Default).launch {
            val notes = runCatching { BackgroundCheck.run(dir) }.getOrNull()
            notes?.forEach { show(it) }
            task.setTaskCompletedWithSuccess(notes != null)
        }
        task.expirationHandler = {
            job.cancel()
            task.setTaskCompletedWithSuccess(false)
        }
    }

    fun requestNotifications() {
        UNUserNotificationCenter.currentNotificationCenter()
            .requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ -> }
    }

    private fun show(n: Note) {
        val c = UNMutableNotificationContent()
        c.setTitle(n.title)
        c.setBody(n.text)
        c.setUserInfo(mapOf<Any?, Any?>("product" to n.productId.toString()))
        val req = UNNotificationRequest.requestWithIdentifier("pa-${n.id}", c, null)
        UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(req, null)
    }
}

/** Tippen auf eine Meldung: Artikel öffnen. */
private class NoteDelegate : NSObject(), UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) {
        (didReceiveNotificationResponse.notification.request.content.userInfo["product"] as? String)?.toLongOrNull()?.let { IosApp.state.openProduct(it) }
        withCompletionHandler()
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) = withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList)
}

/** Die Compose-Oberfläche in einem UIViewController (für die SwiftUI-App). */
fun MainViewController(): UIViewController = ComposeUIViewController {
    val a = IosApp.state
    val dark = when (a.settings.theme) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    AppTheme(dark = dark, style = a.settings.style) { Main(a) }
}
