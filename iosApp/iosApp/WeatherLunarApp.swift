import CoreLocation
import Shared
import SwiftUI
import WidgetKit
import OSLog

@main
struct WeatherLunarApp: App {
    @State private var widgetVisit = 0

    var body: some Scene {
        WindowGroup {
            WeatherView()
                .id(widgetVisit)
                .ignoresSafeArea(.keyboard)
                .onOpenURL { url in
                    if url.scheme == "weatherlunar" && url.host == "home" {
                        widgetVisit += 1
                    }
                }
        }
    }
}

private struct WeatherView: UIViewControllerRepresentable {
    func makeCoordinator() -> AppHost { AppHost() }

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.mainViewController(host: context.coordinator)
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

private final class AppHost: NSObject, IosHost {
    private let location = LocationService()
    private let cache = WeatherFile(url: URL.applicationSupportDirectory.appendingPathComponent("weather.json"))

    func readCache() -> String? { cache.read() }

    func writeCache(json: String) {
        do {
            try cache.write(json)
        } catch {
            Logger().error("Cannot persist weather cache")
        }
    }

    func updateWidget(json: String) {
        guard let file = WeatherFile.widget else { return }
        do {
            try file.replaceWidget(with: json)
            WidgetCenter.shared.reloadAllTimelines()
        } catch {
            Logger().error("Cannot update widget snapshot")
        }
    }

    func locate(callback: @escaping (KotlinDouble, KotlinDouble) -> KotlinUnit,
                failure: @escaping () -> KotlinUnit) {
        location.request { coordinate in
            if let coordinate {
                _ = callback(KotlinDouble(value: coordinate.latitude),
                             KotlinDouble(value: coordinate.longitude))
            } else {
                _ = failure()
            }
        }
    }
}
