import Foundation

extension WeatherFile {
    static var widget: WeatherFile? {
        guard let folder = BoardStorage.folder else { return nil }
        return WeatherFile(url: folder.appendingPathComponent("weather-widget.json"))
    }
}
