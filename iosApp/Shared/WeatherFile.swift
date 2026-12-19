import Foundation

struct WeatherFile {
    let url: URL

    func read() -> String? {
        try? String(contentsOf: url, encoding: .utf8)
    }

    func write(_ json: String) throws {
        try FileManager.default.createDirectory(at: url.deletingLastPathComponent(),
                                                withIntermediateDirectories: true)
        try Data(json.utf8).write(to: url, options: .atomic)
    }

    func snapshot() -> WidgetSnapshot? {
        guard let data = try? Data(contentsOf: url) else { return nil }
        return WidgetSnapshot.decode(data)
    }

    func replaceWidget(with json: String) throws {
        // Re-encode only the public fields. Clear the previous place on missing data.
        let snapshot = WidgetSnapshot.decode(Data(json.utf8))
        try JSONEncoder().encode(snapshot).write(to: url, options: .atomic)
    }
}
