import SwiftUI
import SpikeShared
import MapLibre
import CoreLocation

final class NativeMapFactory: NSObject, IosMapFactory {
    func create(styleJson: String, latitude: Double, longitude: Double) -> UIView {
        return OfflineNativeMap(styleJson: styleJson, latitude: latitude, longitude: longitude)
    }
}

final class OfflineNativeMap: UIView, MLNMapViewDelegate {
    private let map: MLNMapView
    private let failure = UILabel()

    init(styleJson: String, latitude: Double, longitude: Double) {
        map = MLNMapView(frame: .zero, styleJSON: styleJson)
        super.init(frame: .zero)
        map.delegate = self
        map.showsUserLocation = false
        map.setCenter(CLLocationCoordinate2D(latitude: latitude, longitude: longitude),
                      zoomLevel: 16, animated: false)
        map.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        addSubview(map)
        failure.text = "Carte native indisponible. Liste locale accessible."
        failure.numberOfLines = 0
        failure.textAlignment = .center
        failure.adjustsFontForContentSizeCategory = true
        failure.font = .preferredFont(forTextStyle: .body)
        failure.isHidden = true
        failure.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        addSubview(failure)
    }

    required init?(coder: NSCoder) { return nil }

    override func layoutSubviews() {
        super.layoutSubviews()
        map.frame = bounds
        failure.frame = bounds
    }

    func mapViewDidFailLoadingMap(_ mapView: MLNMapView, withError error: Error) {
        mapView.isHidden = true
        failure.isHidden = false
    }
}

struct ComposeHost: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(mapFactory: NativeMapFactory())
    }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

@main
struct SpikeApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeHost().ignoresSafeArea()
        }
    }
}
