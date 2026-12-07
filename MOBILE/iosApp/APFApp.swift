import SwiftUI
import ApfShared

struct ComposeHost: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(environment: "dev", version: Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "")
    }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

@main
struct APFApp: App {
    var body: some Scene {
        WindowGroup { ComposeHost().ignoresSafeArea() }
    }
}
