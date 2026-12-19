import Foundation

struct WidgetEntry {
    let date: Date
    let snapshot: WidgetSnapshot?
    let day: WidgetSnapshot.Day?
    let stale: Bool
}

struct WidgetSnapshot: Codable {
    struct Day: Codable {
        let date: String
        let lunar: String
    }

    let version: Int
    let place: String
    let temp: Double
    let description: String
    let updatedAt: Int64
    let days: [Day]

    static func decode(_ data: Data) -> WidgetSnapshot? {
        guard let value = try? JSONDecoder().decode(Self.self, from: data),
              value.version == 1, !value.place.isEmpty, !value.description.isEmpty,
              value.updatedAt > 0, (1...7).contains(value.days.count) else { return nil }
        let format = dateFormat(in: .gmt)
        guard var date = format.date(from: value.days[0].date) else { return nil }
        for day in value.days {
            guard format.string(from: date) == day.date, !day.lunar.isEmpty else { return nil }
            date = date.addingTimeInterval(86_400) // In UTC only, to validate consecutive ISO dates.
        }
        return value
    }

    var updated: Date { Date(timeIntervalSince1970: Double(updatedAt)) }

    private static func dateFormat(in timeZone: TimeZone) -> DateFormatter {
        let format = DateFormatter()
        format.locale = Locale(identifier: "en_US_POSIX")
        format.calendar = Calendar(identifier: .gregorian)
        format.timeZone = timeZone
        format.dateFormat = "yyyy-MM-dd"

        return format
    }

    func entries(from now: Date, timeZone: TimeZone = .current) -> [WidgetEntry] {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        let format = Self.dateFormat(in: timeZone)
        let staleAt = updated.addingTimeInterval(2 * 3600)
        var entries = [WidgetEntry]()
        var date = now
        while let day = days.first(where: { $0.date == format.string(from: date) }),
              let midnight = calendar.dateInterval(of: .day, for: date)?.end {
            entries.append(WidgetEntry(date: date, snapshot: self, day: day, stale: date >= staleAt))
            if date < staleAt && staleAt < midnight {
                entries.append(WidgetEntry(date: staleAt, snapshot: self, day: day, stale: true))
            }
            date = midnight
        }
        // Explicit final entry removes yesterday's date even if WidgetKit delays reloading.
        entries.append(WidgetEntry(date: date, snapshot: nil, day: nil, stale: true))
        return entries
    }
}
