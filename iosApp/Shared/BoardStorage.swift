import Foundation

enum BoardStorage {
    static var group: String? { Bundle.main.object(forInfoDictionaryKey: "WeatherAppGroup") as? String }
    static var file: URL? {
        guard let group else { return nil }
        return FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)?
            .appendingPathComponent("ggg-summary.json")
    }
    static var rotation: Rotation {
        guard let group, let defaults = UserDefaults(suiteName: group),
              let data = defaults.data(forKey: "ggg-rotation"),
              let value = try? JSONDecoder().decode(Rotation.self, from: data) else {
            let now = Date()
            select(.rates, at: now)
            return Rotation(panel: .rates, start: now)
        }
        return value
    }

    static func select(_ panel: Panel, at date: Date = Date()) {
        guard let group, let data = try? JSONEncoder().encode(Rotation(panel: panel, start: date)) else { return }
        UserDefaults(suiteName: group)?.set(data, forKey: "ggg-rotation")
    }
}

struct Rotation: Codable {
    let panel: Panel
    let start: Date
    static let interval: TimeInterval = 1800

    func page(at date: Date) -> Panel {
        let offset = Int(max(0, date.timeIntervalSince(start)) / Self.interval)
        return Panel(rawValue: (panel.rawValue + offset) % Panel.allCases.count) ?? .rates
    }
}
