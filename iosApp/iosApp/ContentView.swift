import SwiftUI
import UIKit
import Shared

/// Hosts the shared Compose UI (`App()` in :shared) full screen; Compose handles safe-area insets itself.
struct ContentView: View {
    var body: some View {
        ComposeView().ignoresSafeArea()
    }
}

private struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
