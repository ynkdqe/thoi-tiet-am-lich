import Combine
import CoreLocation
import Shared
import SwiftUI
import WidgetKit
import OSLog
import BackgroundTasks

private let refreshID = (Bundle.main.bundleIdentifier ?? "") + ".dashboard"

@main
@MainActor
struct WeatherLunarApp: App {
    @Environment(\.scenePhase) private var phase
    @StateObject private var store = DashboardStore()
    @State private var widgetVisit = 0
    @State private var tab = 0
    @State private var market = Panel.rates

    private func schedule() {
        let request = BGAppRefreshTaskRequest(identifier: refreshID)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 1800)
        try? BGTaskScheduler.shared.submit(request)
    }

    var body: some Scene {
        WindowGroup {
            TabView(selection: $tab) {
                WeatherView()
                    .id(widgetVisit)
                    .ignoresSafeArea(.keyboard)
                    .tabItem { Label("Trang chủ", systemImage: "cloud.sun.fill") }.tag(0)
                FinanceView(store: store, panel: $market)
                    .tabItem { Label("Tỉ giá & vàng", systemImage: "chart.line.uptrend.xyaxis") }.tag(1)
                GGGSettings(store: store)
                    .tabItem { Label("GGG", systemImage: "square.grid.2x2") }.tag(2)
            }
            .tint(.teal)
            .onReceive(NotificationCenter.default.publisher(for: .gggWeatherSaved)) { _ in
                Task { await store.weatherChanged() }
            }
            .onOpenURL { url in
                guard url.scheme == "weatherlunar" else { return }
                switch url.host {
                case "home":
                    tab = 0
                    widgetVisit += 1
                case "gold":
                    market = .gold
                    tab = 1
                case "ggg": tab = 2
                default: return
                }
                Task { await store.refresh(manual: true) }
            }
            .task(id: phase) {
                guard phase == .active else { return }
                await store.refresh()
                while !Task.isCancelled {
                    do { try await Task.sleep(nanoseconds: 1_800_000_000_000) } catch { return }
                    await store.refresh()
                    try? await MainViewControllerKt.refreshSavedWeather(host: AppHost())
                }
            }
        }
        .onChange(of: phase) { value in
            if value == .background { schedule() }
        }
        .backgroundTask(.appRefresh(refreshID)) {
            await refreshInBackground()
        }
    }

    @MainActor private func refreshInBackground() async {
        schedule()
        async let dashboard: Void = store.refresh()
        try? await MainViewControllerKt.refreshSavedWeather(host: AppHost())
        await dashboard
    }
}

private struct WeatherView: UIViewControllerRepresentable {
    func makeCoordinator() -> AppHost { AppHost() }

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.mainViewController(host: context.coordinator)
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

private extension Notification.Name {
    static let gggWeatherSaved = Notification.Name("gggWeatherSaved")
}

private final class AppHost: NSObject, IosHost {
    private let location = LocationService()
    private let cache = WeatherFile(url: URL.applicationSupportDirectory.appendingPathComponent("weather.json"))

    func readCache() -> String? { cache.read() }

    func writeCache(json: String) {
        do {
            try cache.write(json)
            NotificationCenter.default.post(name: .gggWeatherSaved, object: nil)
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
