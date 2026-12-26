import Foundation
import Shared
import SwiftUI
import WidgetKit

// Read only the app's private weather file. Coordinates never enter the App Group.
private struct AirLocation: Decodable {
    struct Place: Decodable { let lat: Double; let lon: Double }
    let place: Place

    static func current() -> String? {
        let file = URL.applicationSupportDirectory.appendingPathComponent("weather.json")
        guard let data = try? Data(contentsOf: file),
              let place = try? JSONDecoder().decode(Self.self, from: data).place,
              (-90.0...90.0).contains(place.lat), (-180.0...180.0).contains(place.lon) else { return nil }
        return String(format: "%.2f,%.2f", locale: Locale(identifier: "en_US_POSIX"), place.lat, place.lon)
    }
}

@MainActor
final class DashboardStore: ObservableObject {
    @Published private(set) var board = Dashboard()
    @Published private(set) var account: Account?
    @Published private(set) var locked = false
    @Published private(set) var loading = false
    @Published var notice = ""
    private let cache = URL.applicationSupportDirectory.appendingPathComponent("market-cache.json")
    private let session: URLSession
    private var generation = UUID()
    private var airPlace = UserDefaults.standard.string(forKey: "ggg-air-place")
    private var pendingAir = false
    private let codec = DashboardCodec.shared

    init() {
        let config = URLSessionConfiguration.ephemeral
        config.httpShouldSetCookies = false
        config.urlCache = nil
        config.timeoutIntervalForRequest = 15
        session = URLSession(configuration: config, delegate: NoRedirect(), delegateQueue: nil)
        board = Dashboard.load(BoardStorage.file)
        let markets = Dashboard.load(cache)
        for panel in [Panel.rates, .gold, .air, .fuel] {
            if let stamp = markets.saved[panel] {
                board.saved[panel] = stamp
                board.failures[panel] = markets.failures[panel]
            }
        }
        board.rates = markets.rates ?? board.rates
        board.gold = markets.gold ?? board.gold
        board.fuel = markets.fuel ?? board.fuel
        board.air = markets.air ?? board.air
        invalidateAirIfNeeded()
        readAccount()
        updateCalendar()
    }

    @discardableResult
    private func invalidateAirIfNeeded() -> Bool {
        let place = AirLocation.current()
        guard airPlace != place || (place == nil && board.air != nil) else { return false }
        airPlace = place
        board.air = nil
        board.saved[.air] = nil
        board.failures[.air] = nil
        UserDefaults.standard.removeObject(forKey: "attempt-\(Panel.air.rawValue)")
        return true
    }

    func weatherChanged() async {
        guard invalidateAirIfNeeded() else { return }
        persist()
        if loading { pendingAir = true }
        else { await refresh(panels: [.air]) }
    }

    private func readAccount() {
        do {
            account = try AccountStore.read()
            if locked { notice = "" }
            locked = false
        } catch {
            locked = true
            notice = "Không đọc được Keychain. Hãy mở khóa thiết bị và thử lại."
            return
        }
        if account == nil { board.clearWork(configured: false) }
        board.configured = account != nil
    }

    private func updateCalendar() {
        if let json = codec.week(today: BoardDay.key(Date())),
           let days = try? JSONDecoder().decode([WidgetSnapshot.Day].self, from: Data(json.utf8)) {
            board.days = days
        }
    }

    private func persist() {
        do {
            var markets = board
            markets.clearWork(configured: false)
            try FileManager.default.createDirectory(at: cache.deletingLastPathComponent(), withIntermediateDirectories: true)
            try JSONEncoder().encode(markets).write(to: cache, options: .atomic)
            UserDefaults.standard.set(airPlace, forKey: "ggg-air-place")
        } catch { notice = "Không lưu được bảng giá." }
        guard !locked else { return }
        guard let file = BoardStorage.file else {
            notice = "Chưa kết nối App Group. Widget chưa thể nhận dữ liệu."
            return
        }
        do {
            try JSONEncoder().encode(board.summary).write(to: file, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            var url = file
            var values = URLResourceValues()
            values.isExcludedFromBackup = true
            try url.setResourceValues(values)
        } catch { notice = "Không thể lưu dữ liệu cho widget GGG." }
        WidgetCenter.shared.reloadTimelines(ofKind: "GGG")
        WidgetCenter.shared.reloadTimelines(ofKind: "GGG2")
        WidgetCenter.shared.reloadTimelines(ofKind: "GoldPrices")
    }

    func replace(_ next: Account?) throws {
        if let next, !next.valid { throw URLError(.badURL) }
        // Invalidate pending responses and remove the previous profile before switching the key.
        generation = UUID()
        loading = false
        if let file = BoardStorage.file, FileManager.default.fileExists(atPath: file.path) {
            try FileManager.default.removeItem(at: file)
        }
        board.clearWork(configured: false)
        WidgetCenter.shared.reloadTimelines(ofKind: "GGG")
        WidgetCenter.shared.reloadTimelines(ofKind: "GGG2")
        try AccountStore.save(next)
        locked = false
        account = next
        board.configured = next != nil
        notice = next == nil ? "Đã xóa cấu hình và dữ liệu công việc." : ""
        persist()
    }

    private func request(_ panel: Panel, day: String) throws -> URLRequest {
        switch panel {
        case .air:
            guard let pair = airPlace?.split(separator: ","), pair.count == 2,
                  let url = URL(string: "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=\(pair[0])&longitude=\(pair[1])&current=us_aqi,pm2_5")
            else { throw URLError(.badURL) }
            return URLRequest(url: url)
        case .fuel:
            return URLRequest(url: URL(string: "https://vietfuel-api.tranqui.workers.dev/api/fuel-prices")!, timeoutInterval: 45)
        case .rates:
            return URLRequest(url: URL(string: "https://portal.vietcombank.com.vn/Usercontrols/TVPortal.TyGia/pXML.aspx?b=68")!)
        case .gold:
            return URLRequest(url: URL(string: "https://www.vang.today/api/prices")!)
        default:
            guard let account else { throw URLError(.userAuthenticationRequired) }
            return try account.request(panel, day: day)
        }
    }

    private func accept(_ data: Data, panel: Panel, day: String) throws {
        let body = String(decoding: data, as: UTF8.self)
        func decode<T: Decodable>(_ raw: String?) throws -> T {
            guard let raw else { throw URLError(.cannotParseResponse) }
            return try JSONDecoder().decode(T.self, from: Data(raw.utf8))
        }
        switch panel {
        case .air:
            board.air = try decode(codec.air(body: body)) as AirReading
        case .fuel:
            board.fuel = try decode(codec.fuel(body: body)) as FuelSheet
        case .rates:
            guard let rates = RateParser.parse(data) else { throw URLError(.cannotParseResponse) }
            board.rates = rates
        case .gold:
            board.gold = try decode(codec.gold(body: body)) as MarketTable
        case .attendance:
            board.attendance = try decode(codec.attendance(body: body, day: day)) as Punches
            board.workDay = day
        case .tickets:
            board.tickets = try decode(codec.tickets(body: body)) as PendingTasks
        }
        board.saved[panel] = Date()
        board.failures[panel] = nil
    }

    func refresh(manual: Bool = false, panels: [Panel] = Panel.allCases) async {
        guard !loading else { return }
        if locked { readAccount() }
        let token = generation
        loading = true
        if invalidateAirIfNeeded() { persist() }
        let requestedPlace = airPlace
        updateCalendar()
        if board.days.first?.date != Dashboard.load(BoardStorage.file).days.first?.date { persist() }
        defer {
            if token == generation {
                loading = false
                persist()
                if pendingAir {
                    pendingAir = false
                    Task { await self.refresh(panels: [.air]) }
                }
            }
        }
        let day = BoardDay.key(Date(), zone: BoardDay.vietnam)
        if manual && !locked { notice = "" }
        var requests: [(Panel, URLRequest)] = []
        for panel in panels {
            guard token == generation, !Task.isCancelled else { return }
            if panel.personal && account == nil { continue }
            if panel == .air && airPlace == nil { continue }
            let reuse: TimeInterval = panel == .air || panel == .fuel ? panel.lifetime : 900
            let differentDay = panel == .attendance && day != board.workDay
            if !manual, !differentDay, board.failures[panel] == nil,
               let saved = board.saved[panel], (0..<reuse).contains(Date().timeIntervalSince(saved)) { continue }
            let limit: TimeInterval = panel == .rates ? 300 : panel == .gold ? 30 : panel.personal ? 0 : 60
            let stamp = "attempt-\(panel.rawValue)"
            let last = UserDefaults.standard.object(forKey: stamp) as? Date
            if let last, (0..<limit).contains(Date().timeIntervalSince(last)) {
                if manual && (panel == .gold || panel == .rates) { notice = "Vietcombank cập nhật sau 5 phút, giá vàng sau 30 giây." }
                continue
            }
            if !panel.personal { UserDefaults.standard.set(Date(), forKey: stamp) }
            do {
                requests.append((panel, try request(panel, day: day)))
            } catch {
                board.fail(panel, code: 400)
            }
        }

        // A slow public source must not consume the entire background refresh window.
        let client = session
        await withTaskGroup(of: (Panel, Int, Data).self) { group in
            for (panel, request) in requests {
                group.addTask {
                    do {
                        let (data, response) = try await client.data(for: request)
                        return (panel, (response as? HTTPURLResponse)?.statusCode ?? 0, data)
                    } catch {
                        return (panel, 0, Data())
                    }
                }
            }
            var denied = false
            for await (panel, code, data) in group {
                guard token == generation, !Task.isCancelled else {
                    group.cancelAll()
                    return
                }
                if panel == .air && (requestedPlace != airPlace || requestedPlace != AirLocation.current()) { continue }
                if denied && panel.personal { continue }
                guard code == 200 else {
                    board.fail(panel, code: code)
                    if panel.personal && [401, 403].contains(code) {
                        denied = true
                        persist()
                    }
                    continue
                }
                do {
                    try accept(data, panel: panel, day: day)
                } catch {
                    board.fail(panel, code: -1)
                }
            }
        }
    }
}
