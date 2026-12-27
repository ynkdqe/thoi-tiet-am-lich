#if GGG_STANDALONE_WIDGET
import Foundation
import CoreLocation
import Shared

// The extension never reads app preferences or account credentials.
@MainActor
final class WidgetSources {
    static let shared = WidgetSources()
    private let locator = WidgetLocation()
    private var flight: Task<Void, Never>?
    private let codec = DashboardCodec.shared
    private let client: URLSession = {
        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = 8
        config.timeoutIntervalForResource = 10
        config.urlCache = nil
        config.httpShouldSetCookies = false
        return URLSession(configuration: config)
    }()

    func refresh() async {
        if let flight { await flight.value; return }
        let task = Task { await load() }
        flight = task
        await task.value
        flight = nil
    }

    private func load() async {
        guard let folder = BoardStorage.folder, let file = BoardStorage.file,
              let weather = WeatherFile.widget else { return }
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        var board = Dashboard.load(file)
        let now = Date()
        if let json = codec.week(today: BoardDay.key(now)),
           let days = try? JSONDecoder().decode([WidgetSnapshot.Day].self, from: Data(json.utf8)) {
            board.days = days
        }
        var urls: [Panel: URL] = [:]
        for panel in [Panel.gold, .fuel, .rates] {
            let elapsed = now.timeIntervalSince(board.saved[panel] ?? .distantPast)
            if !(0..<(panel == .fuel ? panel.lifetime : 1800)).contains(elapsed) {
                urls[panel] = panel.publicURL(location: nil)
            }
        }
        let age = now.timeIntervalSince(weather.snapshot()?.updated ?? .distantPast)
        var forecastURL: URL?
        if !locator.authorized {
            try? FileManager.default.removeItem(at: weather.url)
            board.air = nil
            board.saved[.air] = nil
        } else if !(0..<1800).contains(age) || board.air == nil {
            if let point = await locator.point() {
                let lat = String(format: "%.2f", locale: Locale(identifier: "en_US_POSIX"), point.latitude)
                let lon = String(format: "%.2f", locale: Locale(identifier: "en_US_POSIX"), point.longitude)
                forecastURL = URL(string: "https://api.open-meteo.com/v1/forecast?latitude=\(lat)&longitude=\(lon)&current=temperature_2m,weather_code")
                urls[.air] = Panel.air.publicURL(location: "\(lat),\(lon)")
            }
        }

        let session = client
        await withTaskGroup(of: (Panel?, Data?).self) { group in
            func download(_ panel: Panel?, _ url: URL) {
                group.addTask {
                    guard let (data, response) = try? await session.data(from: url),
                          (response as? HTTPURLResponse)?.statusCode == 200 else { return (panel, nil) }
                    return (panel, data)
                }
            }
            if let forecastURL { download(nil, forecastURL) }
            for (panel, url) in urls { download(panel, url) }
            for await (panel, data) in group {
                guard let panel else {
                    if locator.authorized, let data, let snapshot = forecast(data, days: board.days, now: now),
                       let json = try? JSONEncoder().encode(snapshot) {
                        try? json.write(to: weather.url, options: .atomic)
                    }
                    continue
                }
                guard let data else { board.fail(panel, code: 0); continue }
                let body = String(decoding: data, as: UTF8.self)
                do {
                    switch panel {
                    case .rates:
                        guard let rates = RateParser.parse(data) else { throw URLError(.cannotParseResponse) }
                        board.rates = rates
                    case .gold: board.gold = try decode(codec.gold(body: body))
                    case .air:
                        guard locator.authorized else { continue }
                        board.air = try decode(codec.air(body: body))
                    case .fuel: board.fuel = try decode(codec.fuel(body: body))
                    case .attendance, .tickets, .commute: continue
                    }
                    board.saved[panel] = now
                    board.failures[panel] = nil
                } catch { board.fail(panel, code: -1) }
            }
        }
        if let json = try? JSONEncoder().encode(board.summary) {
            try? json.write(to: file, options: .atomic)
        }
    }

    private func decode<T: Decodable>(_ text: String?) throws -> T {
        guard let text else { throw URLError(.cannotParseResponse) }
        return try JSONDecoder().decode(T.self, from: Data(text.utf8))
    }

    private func forecast(_ data: Data, days: [WidgetSnapshot.Day], now: Date) -> WidgetSnapshot? {
        struct Response: Decodable {
            struct Current: Decodable { let temperature_2m: Double; let weather_code: Int32 }
            let current: Current
        }
        guard !days.isEmpty, let result = try? JSONDecoder().decode(Response.self, from: data) else { return nil }
        return WidgetSnapshot(version: 1, place: "Vị trí hiện tại", temp: result.current.temperature_2m,
                              description: WeatherKt.describeWeatherCode(code: result.current.weather_code),
                              updatedAt: Int64(now.timeIntervalSince1970), days: days)
    }
}

@MainActor
private final class WidgetLocation: NSObject, @preconcurrency CLLocationManagerDelegate {
    private let manager = CLLocationManager()
    private var timeout: DispatchWorkItem?
    private var pending: CheckedContinuation<CLLocationCoordinate2D?, Never>?
    var authorized: Bool { manager.isAuthorizedForWidgetUpdates }

    func point() async -> CLLocationCoordinate2D? {
        guard authorized, pending == nil else { return nil }
        return await withCheckedContinuation { continuation in
            pending = continuation
            manager.delegate = self
            manager.desiredAccuracy = kCLLocationAccuracyKilometer
            manager.requestLocation()
            let expiry = DispatchWorkItem { [weak self] in self?.finish(nil) }
            timeout = expiry
            DispatchQueue.main.asyncAfter(deadline: .now() + 5, execute: expiry)
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        finish(locations.last(where: {
            $0.horizontalAccuracy >= 0 && abs($0.timestamp.timeIntervalSinceNow) < 900 &&
                CLLocationCoordinate2DIsValid($0.coordinate)
        })?.coordinate)
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) { finish(nil) }

    private func finish(_ point: CLLocationCoordinate2D?) {
        timeout?.cancel()
        timeout = nil
        manager.delegate = nil
        let continuation = pending
        pending = nil
        continuation?.resume(returning: authorized ? point : nil)
    }
}
#endif
