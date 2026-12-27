import Foundation

enum BoardStorage {
    static var group: String? { Bundle.main.object(forInfoDictionaryKey: "WeatherAppGroup") as? String }
    static var folder: URL? {
        #if GGG_SIDELOAD
        // Each process owns its own cache. No container entitlement is required.
        return URL.applicationSupportDirectory
        #else
        guard let group else { return nil }
        return FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)
        #endif
    }
    static var file: URL? {
        folder?.appendingPathComponent("ggg-summary.json")
    }
    private static var defaults: UserDefaults { group.flatMap { UserDefaults(suiteName: $0) } ?? .standard }

    static var fuelRegion: Int {
        get { defaults.integer(forKey: "ggg-fuel-region") == 2 ? 2 : 1 }
    }

    static var smallRotation: SmallRotation {
        get {
            if let data = defaults.data(forKey: "ggg2-rotation"),
               let value = try? JSONDecoder().decode(SmallRotation.self, from: data) { return value }
            let value = SmallRotation(page: .calendar, start: Date())
            defaults.set(try? JSONEncoder().encode(value), forKey: "ggg2-rotation")
            return value
        }
        set { defaults.set(try? JSONEncoder().encode(newValue), forKey: "ggg2-rotation") }
    }

    static var settings: SlideOptions {
        get {
            #if GGG_STANDALONE_WIDGET
            return WorkBridge.read()?.options ?? SlideOptions()
            #else
            guard let data = defaults.data(forKey: "ggg-options"),
                  var value = try? JSONDecoder().decode(SlideOptions.self, from: data),
                  value.order.count == Set(value.order).count,
                  !value.visible.isEmpty, SlideOptions.seconds.contains(value.secondsPerPage)
            else { return SlideOptions() }
            value.addMissingPanels()
            return value
            #endif
        }
        set {
            defaults.set(try? JSONEncoder().encode(newValue), forKey: "ggg-options")
            select(SlidePosition(panel: newValue.visible.first ?? .gold))
        }
    }

    static func widgetBoard() -> Dashboard {
        #if GGG_STANDALONE_WIDGET
        return Dashboard.load(file).mergingWork(WorkBridge.read())
        #else
        return Dashboard.load(file)
        #endif
    }

    static var rotation: Rotation {
        if let data = defaults.data(forKey: "ggg-rotation"),
           let value = try? JSONDecoder().decode(Rotation.self, from: data) { return value }
        let first = Rotation(panel: settings.visible.first ?? .gold, start: Date())
        select(SlidePosition(panel: first.panel), at: first.start)
        return first
    }

    static func select(_ position: SlidePosition, at date: Date = Date()) {
        let rotation = Rotation(panel: position.panel, start: date, ticket: position.ticket)
        defaults.set(try? JSONEncoder().encode(rotation), forKey: "ggg-rotation")
    }
}

struct SlidePosition: Hashable {
    let panel: Panel
    var ticket = 0
}

struct SlideOptions: Codable, Equatable {
    static let seconds = [0, 5, 10, 15, 30]
    var order: [Panel] = [.gold, .rates, .air, .fuel, .attendance, .tickets, .commute]
    var hidden = Set<Panel>()
    // Retain the existing storage key so upgrades preserve Tắt and the chosen number.
    enum CodingKeys: String, CodingKey {
        case order, hidden
        case secondsPerPage = "minutesPerPage"
    }
    var secondsPerPage = 5
    var visible: [Panel] { order.filter { !hidden.contains($0) } }
    // WidgetKit coalesces short entries. Never generate thousands of entries per timeline.
    var widgetInterval: TimeInterval { secondsPerPage == 0 ? 0 : 300 }

    mutating func addMissingPanels() {
        for panel in Panel.allCases where !order.contains(panel) { order.append(panel) }
    }

    func pages(_ board: Dashboard) -> [SlidePosition] {
        visible.filter { $0 != .commute || board.route != nil || visible.count == 1 }.flatMap { panel -> [SlidePosition] in
            let count = panel == .tickets ? max(1, min(3, board.tickets?.rows.count ?? 0)) : 1
            return (0..<count).map { SlidePosition(panel: panel, ticket: $0) }
        }
    }
}

struct Rotation: Codable {
    let panel: Panel
    let start: Date
    var ticket: Int? = nil

    func page(at date: Date, pages: [SlidePosition], interval: TimeInterval, advance: Int = 0) -> SlidePosition {
        guard !pages.isEmpty else { return SlidePosition(panel: .gold) }
        let initial = SlidePosition(panel: panel, ticket: ticket ?? 0)
        let first = pages.firstIndex(of: initial) ?? pages.firstIndex(where: { $0.panel == panel }) ?? 0
        let offset = interval > 0 ? Int(max(0, date.timeIntervalSince(start)) / interval) : 0
        return pages[(first + offset + advance) % pages.count]
    }
}

enum SmallPage: Int, Codable, CaseIterable {
    case calendar, weather, gold, rates, attendance, tickets, air, fuel, commute
    static var allCases: [SmallPage] {
        [.calendar, .weather, .air, .gold, .rates, .fuel, .attendance, .tickets, .commute]
    }
    static func pages(_ hasRoute: Bool) -> [SmallPage] {
        allCases.filter { $0 != .commute || hasRoute }
    }
}

struct SmallRotation: Codable {
    let page: SmallPage
    let start: Date

    func current(at date: Date, interval: TimeInterval, advance: Int = 0, hasRoute: Bool = false) -> SmallPage {
        let pages = SmallPage.pages(hasRoute)
        let steps = interval > 0 ? Int(max(0, date.timeIntervalSince(start)) / interval) : 0
        return pages[((pages.firstIndex(of: page) ?? 0) + steps + advance) % pages.count]
    }
}
