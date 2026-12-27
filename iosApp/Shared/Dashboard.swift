import Foundation

enum BoardDay {
    static let vietnam = TimeZone(identifier: "Asia/Ho_Chi_Minh")!

    static func key(_ date: Date, zone: TimeZone = .current, pattern: String = "yyyy-MM-dd") -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.timeZone = zone
        formatter.dateFormat = pattern
        return formatter.string(from: date)
    }

    static func midnight(after date: Date, zone: TimeZone) -> Date {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        return calendar.dateInterval(of: .day, for: date)!.end
    }
}

func price(_ value: Double?, digits: Int = 2, minimum: Int = 0) -> String {
    guard let value, value.isFinite else { return "—" }
    let formatter = NumberFormatter()
    formatter.locale = Locale(identifier: "vi_VN")
    formatter.numberStyle = .decimal
    formatter.minimumFractionDigits = minimum
    formatter.maximumFractionDigits = digits
    return formatter.string(from: NSNumber(value: value)) ?? "—"
}

struct MarketRow: Codable, Identifiable {
    let name: String
    let buy: Double?
    let sell: Double?
    let transfer: Double?
    var id: String { name }

    func convert(_ input: String, toVND: Bool, byTransfer: Bool) -> String {
        let decimal = input.replacingOccurrences(of: ",", with: ".")
        guard let amount = Double(decimal), amount.isFinite, amount >= 0,
              let rate = toVND ? (byTransfer ? transfer : buy) : sell, rate > 0 else { return "—" }
        let total = toVND ? amount * rate : amount / rate
        return price(total, digits: toVND ? 0 : (total < 0.01 ? 8 : 2))
    }
}

struct MarketTable: Codable {
    let updated: String
    let quotes: [MarketRow]
    func row(_ code: String) -> MarketRow? { quotes.first { $0.name == code } }
}

struct Punches: Codable {
    let checkIn: String?
    let checkOut: String?
    let status: String
    let late: Bool
    let detail: String?

    var hasTimes: Bool { checkIn != nil || checkOut != nil }
    var subtitle: String {
        if hasTimes { return "Vào: \(checkIn ?? "--:--")  |  Ra: \(checkOut ?? "--:--")" }
        return detail ?? (status.isEmpty ? "Chưa có dữ liệu chấm công" : "Chưa ghi nhận giờ vào/ra")
    }
}

struct TicketItem: Codable, Hashable {
    let ticketId: String
    let title: String?
}

struct PendingTasks: Codable {
    let openCount: Int64
    let ticketId: String?
    let title: String?
    var more: [TicketItem]? = nil
    var rows: [TicketItem] {
        guard openCount > 0, let ticketId else { return [] }
        return [TicketItem(ticketId: ticketId, title: title)] + (more ?? [])
    }
}

struct AirReading: Codable {
    let aqi: Int
    let pm25: Double?
    let band: Int
    let label: String
    var advice: String? = nil
    var detail: String { "PM2.5  \(price(pm25)) µg/m³" }
}

struct FuelSheet: Codable {
    struct Row: Codable {
        let label: String
        let region1: Int?
        let region2: Int?
        var shortName: String { label.replacingOccurrences(of: " RON ", with: " ") }
        func amount(_ region: Int) -> String {
            price((region == 2 ? region2 : region1).map { Double($0) }, digits: 0)
        }
    }
    let date: String
    let rows: [Row]
    var shortDate: String { date.split(separator: "-").suffix(2).reversed().joined(separator: "/") }
}

enum Panel: Int, CaseIterable, Codable {
    case rates, gold, attendance, tickets, air, fuel, commute
    var lifetime: TimeInterval { self == .fuel ? 14400 : personal ? 7200 : 3600 }
    var title: String { ["Tỉ giá", "Giá vàng", "Bảng chấm công", "Ticket công việc", "Chất lượng không khí", "Giá xăng dầu", "Thời gian di chuyển"][rawValue] }
    var icon: String { ["arrow.left.arrow.right.circle", "chart.bar.fill", "clock", "checklist", "wind", "fuelpump.fill", "car.fill"][rawValue] }
    var personal: Bool { self == .attendance || self == .tickets }
}

struct CardLine {
    var title: String
    var text: String
    var badge = ""
    var alert = false
    var second: String?
    var band: Int?
    var fuel: FuelSheet?
    var stale = false
}

struct RouteState: Codable {
    struct Summary: Codable {
        let title, duration, distance, arrival, delay: String
        let stamp, validUntil: Int64
    }
    var summary: Summary?
    var error: String?

    func line(at now: Date) -> CardLine {
        guard let trip = summary else {
            return CardLine(title: "Di chuyển · TomTom", text: error ?? "Đang cập nhật")
        }
        let old = error != nil || now.timeIntervalSince1970 >= Double(trip.validUntil) ||
            now.timeIntervalSince1970 < Double(trip.stamp)
        let detail = [trip.distance, trip.delay, old ? "Cần cập nhật" : "Đến " + trip.arrival]
            .filter { !$0.isEmpty }.joined(separator: " · ")
        return CardLine(title: trip.title + " · TomTom", text: detail, badge: trip.duration, stale: old)
    }
}

struct Dashboard: Codable {
    var route: RouteState?
    var version = 1
    var days: [WidgetSnapshot.Day] = []
    var rates: MarketTable?
    var gold: MarketTable?
    var air: AirReading?
    var fuel: FuelSheet?
    var attendance: Punches?
    var workDay: String?
    var tickets: PendingTasks?
    var configured = false
    var saved: [Panel: Date] = [:]
    var failures: [Panel: Int] = [:]

    mutating func clearWork(configured: Bool) {
        self.configured = configured
        attendance = nil
        workDay = nil
        tickets = nil
        for panel in [Panel.attendance, .tickets] {
            saved[panel] = nil
            failures[panel] = nil
        }
    }

    mutating func fail(_ panel: Panel, code: Int) {
        if panel.personal && [401, 403].contains(code) {
            clearWork(configured: true)
            failures[.attendance] = code
            failures[.tickets] = code
        } else {
            if panel.personal && (400...499).contains(code) && code != 429 {
                if panel == .attendance { attendance = nil; workDay = nil } else { tickets = nil }
                saved[panel] = nil
            }
            failures[panel] = code
        }
    }

    func line(_ panel: Panel, at now: Date, ticket: Int = 0) -> CardLine {
        var line = CardLine(title: panel.title, text: "Chưa có dữ liệu")
        if panel.personal && !configured {
            #if GGG_STANDALONE_WIDGET
            line.text = "Chưa đồng bộ · Mở GWeather để xem"
            #else
            line.text = "Cấu hình GWeather trong ứng dụng"
            #endif
            return line
        }
        if let code = failures[panel] {
            switch code {
            case 400: line.text = "Kiểm tra tham số yêu cầu"
            case 401, 403: line.text = "Kiểm tra quyền truy cập"
            case 404: line.text = "Kiểm tra API và hồ sơ nhân viên"
            default: line.text = "Chưa cập nhật được"
            }
        }
        switch panel {
        case .air:
            guard let air else { return line }
            line.title = air.label
            line.text = air.detail
            line.badge = "US AQI \(air.aqi)"
            line.band = air.band
        case .commute:
            return route?.line(at: now) ?? CardLine(title: panel.title, text: "Cấu hình TomTom trong app")
        case .fuel:
            guard let fuel else { return line }
            line.title = "Xăng dầu · Vùng \(BoardStorage.fuelRegion) · \(fuel.shortDate) · đ/lít"
            line.fuel = fuel
        case .rates:
            guard let rates else { return line }
            line.text = "USD: \(price(rates.row("USD")?.sell)) đ  |  EUR: \(price(rates.row("EUR")?.sell)) đ"
        case .gold:
            guard let gold else { return line }
            let sjc = gold.row("Miếng SJC")
            let world = gold.row("XAU/USD")
            func millions(_ value: Double?) -> String { price(value.map { $0 / 1_000_000 }, digits: 3, minimum: 2) }
            line.text = "SJC  \(millions(sjc?.buy)) / \(millions(sjc?.sell)) triệu đ/lượng"
            line.second = "Thế giới  \(price(world?.buy)) / \(price(world?.sell)) USD/oz"
        case .attendance:
            guard let attendance, workDay == BoardDay.key(now, zone: BoardDay.vietnam) else {
                if failures[panel] == nil { line.text = "Chưa có dữ liệu chấm công" }
                return line
            }
            if attendance.hasTimes, let detail = attendance.detail { line.title = detail }
            line.text = attendance.subtitle
            line.badge = attendance.status
            line.alert = attendance.late
        case .tickets:
            guard let tickets else { return line }
            if tickets.openCount == 0 {
                line.text = "Không có ticket cần xử lý"
            } else {
                line.title = "\(tickets.openCount) ticket đang xử lý"
                let item = tickets.rows.dropFirst(ticket).first ?? tickets.rows.first
                line.text = item?.title ?? "Chưa có tiêu đề"
                line.badge = item?.ticketId ?? ""
            }
        }
        let ttl = panel.lifetime
        let fresh = saved[panel].map { (0..<ttl).contains(now.timeIntervalSince($0)) } ?? false
        line.stale = failures[panel] != nil || !fresh
        if panel == .air && !line.stale { line.second = air?.advice }
        return line
    }

    // Only the selected quotes and display fields belong in the App Group.
    var summary: Dashboard {
        var result = self
        result.tickets?.more = tickets?.more.map { Array($0.prefix(2)) }
        if let rates { result.rates = MarketTable(updated: rates.updated, quotes: rates.quotes.filter { ["USD","EUR"].contains($0.name) }) }
        if let gold { result.gold = MarketTable(updated: gold.updated, quotes: gold.quotes.filter { ["Miếng SJC","XAU/USD"].contains($0.name) }) }
        return result
    }

    static func load(_ url: URL?) -> Dashboard {
        guard let url, let data = try? Data(contentsOf: url),
              let value = try? JSONDecoder().decode(Self.self, from: data), value.version == 1 else { return Dashboard() }
        return value
    }
}
