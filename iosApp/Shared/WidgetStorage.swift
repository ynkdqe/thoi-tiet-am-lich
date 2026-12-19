import Foundation

extension WeatherFile {
    static var widget: WeatherFile? {
        guard let group = Bundle.main.object(forInfoDictionaryKey: "WeatherAppGroup") as? String,
              let folder = FileManager.default.containerURL(
                forSecurityApplicationGroupIdentifier: group
              ) else { return nil }
        return WeatherFile(url: folder.appendingPathComponent("weather-widget.json"))
    }
}
