import UIKit
import ComposeApp

@MainActor
final class Fullscreen: ObservableObject {
    static let shared = Fullscreen()

    @Published private(set) var isActive = false

    var orientations: UIInterfaceOrientationMask {
        if UIDevice.current.userInterfaceIdiom == .pad { return .all }
        return isActive ? .landscape : .allButUpsideDown
    }

    func attach() {
        FullscreenHost.shared.onChange = { enabled in
            MainActor.assumeIsolated { Fullscreen.shared.set(enabled.boolValue) }
        }
    }

    private func set(_ active: Bool) {
        guard active != isActive else { return }
        isActive = active
        for case let scene as UIWindowScene in UIApplication.shared.connectedScenes {
            scene.windows.forEach { $0.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations() }
            // Lifting the restriction leaves an upright phone in landscape until it is next turned.
            if !active, UIDevice.current.userInterfaceIdiom == .phone, !UIDevice.current.orientation.isLandscape {
                scene.requestGeometryUpdate(.iOS(interfaceOrientations: .portrait))
            }
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        Fullscreen.shared.attach()
        return true
    }

    func application(
        _ application: UIApplication,
        supportedInterfaceOrientationsFor window: UIWindow?
    ) -> UIInterfaceOrientationMask {
        Fullscreen.shared.orientations
    }
}
