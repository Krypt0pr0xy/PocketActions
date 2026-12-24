import SwiftUI
import Shared

/// iPhone-App: die ganze Oberfläche kommt aus dem gemeinsamen Kotlin-Code (shared/).
@main
struct PocketActionsApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var appDelegate
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            ComposeView()
                .ignoresSafeArea()
                .onOpenURL { IosApp.shared.share(text: $0.absoluteString) }
        }
        .onChange(of: phase) { p in
            if p == .active { IosApp.shared.onResume() }
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        IosApp.shared.setup()
        return true
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { IosAppKt.MainViewController() }
    func updateUIViewController(_ vc: UIViewController, context: Context) {}
}
