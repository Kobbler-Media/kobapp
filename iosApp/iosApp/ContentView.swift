import UIKit
import SwiftUI
import ComposeApp

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    @ObservedObject private var fullscreen = Fullscreen.shared

    var body: some View {
        ComposeView()
            .ignoresSafeArea(.all)
            .statusBarHidden(fullscreen.isActive)
            .persistentSystemOverlays(fullscreen.isActive ? .hidden : .automatic)
    }
}
