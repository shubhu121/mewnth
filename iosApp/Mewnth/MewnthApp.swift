import Shared
import SwiftUI
import UserNotifications
import WidgetKit

@main
struct MewnthApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            CalendarView(mewnth: delegate.mewnth)
                .ignoresSafeArea()
                .onOpenURL { url in
                    if url.host() == "day" { delegate.mewnth.openDay(date: url.lastPathComponent) }
                }
        }
        .onChange(of: phase) { _, phase in
            if phase == .active { delegate.mewnth.becameActive() }
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    let mewnth = MewnthIos { snapshot in
        WidgetSnapshot.write(snapshot)
        WidgetCenter.shared.reloadAllTimelines()
    }

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        return true
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification)
        async -> UNNotificationPresentationOptions { [.banner, .sound, .list] }

    @MainActor
    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        if let day = response.notification.request.content.userInfo["day"] as? String {
            mewnth.openDay(date: day)
        }
    }
}

private struct CalendarView: UIViewControllerRepresentable {
    let mewnth: MewnthIos

    func makeUIViewController(context: Context) -> UIViewController { mewnth.viewController() }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
