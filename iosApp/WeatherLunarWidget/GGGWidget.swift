import SwiftUI
import WidgetKit
import AppIntents

private struct BoardEntry: TimelineEntry {
    let date: Date
    let board: Dashboard
    let weather: WidgetEntry?
    let pages: [SlidePosition]
    let position: SlidePosition
    var smallPage: SmallPage = .calendar
}

private struct BoardProvider: TimelineProvider {
    var small = false
    func placeholder(in context: Context) -> BoardEntry {
        BoardEntry(date: Date(), board: Dashboard(), weather: nil, pages: SlideOptions().pages(Dashboard()), position: SlidePosition(panel: .gold))
    }

    func getSnapshot(in context: Context, completion: @escaping (BoardEntry) -> Void) {
        completion(entries().first ?? placeholder(in: context))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<BoardEntry>) -> Void) {
        #if GGG_STANDALONE_WIDGET
        Task { @MainActor in
            await WidgetSources.shared.refresh()
            completion(Timeline(entries: entries(), policy: .after(Date().addingTimeInterval(1800))))
        }
        #else
        completion(Timeline(entries: entries(), policy: .atEnd))
        #endif
    }

    private func entries() -> [BoardEntry] {
        let now = Date()
        let board = BoardStorage.widgetBoard()
        let forecast = WeatherFile.widget?.snapshot()
        let rotation = BoardStorage.rotation
        let square = small ? BoardStorage.smallRotation : nil
        let options = BoardStorage.settings
        let pages = options.pages(board)
        let interval = options.widgetInterval
        var times: Set<Date> = [now, now.addingTimeInterval(21600)]
        if interval > 0 && (small || pages.count > 1) {
            let elapsed = max(0, now.timeIntervalSince(square?.start ?? rotation.start))
            let next = now.addingTimeInterval(interval - elapsed.truncatingRemainder(dividingBy: interval))
            for index in 0..<Int(21600 / interval) {
                times.insert(next.addingTimeInterval(Double(index) * interval))
            }
        }
        for zone in [TimeZone.current, BoardDay.vietnam] {
            times.insert(BoardDay.midnight(after: now, zone: zone))
        }
        if let forecast { times.insert(forecast.updated.addingTimeInterval(7200)) }
        if let trip = board.route?.summary {
            times.insert(Date(timeIntervalSince1970: Double(trip.validUntil)))
        }
        for (kind, stamp) in board.saved {
            times.insert(stamp.addingTimeInterval(kind.lifetime))
        }
        return times.sorted().filter { $0 >= now && $0 <= now.addingTimeInterval(21600) }.map { date in
            let position = rotation.page(at: date, pages: pages, interval: interval)
            return BoardEntry(date: date, board: board, weather: forecast?.entries(from: date).first, pages: pages, position: position,
                smallPage: square?.current(at: date, interval: interval, hasRoute: board.route != nil) ?? .calendar)
        }
    }
}

private extension View {
    @ViewBuilder func boardSurface() -> some View {
        if #available(iOS 17.0, *) {
            self.containerBackground(for: .widget) { Color(.systemBackground) }
        } else {
            self.padding(10).background(Color(.systemBackground))
        }
    }
}

struct GGGWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "GWeather", provider: BoardProvider()) { entry in
            let panel = entry.position.panel
            let day = entry.board.days.first { $0.date == BoardDay.key(entry.date) }
            VStack(spacing: 5) {
                Link(destination: URL(string: "gweather://home")!) {
                    GGGHeader(date: entry.date, weather: entry.weather, lunar: day?.lunar ?? entry.weather?.day?.lunar)
                }
                let card = PanelCard(panel: panel, line: entry.board.line(panel, at: entry.date, ticket: entry.position.ticket))
                if #available(iOS 17.0, *), entry.pages.count > 1 {
                    Button(intent: NextGGGPanel()) { card }
                        .buttonStyle(.plain).accessibilityHint("Chuyển thẻ tiếp theo")
                } else {
                    card
                }
                PageDots(pages: entry.pages, selected: entry.position, airBand: entry.board.air?.band)
            }
            .widgetURL(URL(string: "gweather://ggg"))
            .boardSurface()
        }
        .configurationDisplayName("GWeather")
        .description("Thời tiết, lịch âm, AQI, vàng, tỉ giá, xăng dầu, chấm công và ticket.")
        .supportedFamilies([.systemMedium])
    }
}

struct GoldWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "GoldPrices", provider: BoardProvider()) { entry in
            GoldContent(entry: entry)
                .widgetURL(URL(string: "gweather://gold"))
                .boardSurface()
        }
        .configurationDisplayName("Giá vàng")
        .description("Giá mua và bán trong nước và thế giới từ Vang.today.")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

private struct GoldContent: View {
    @Environment(\.widgetFamily) var family
    let entry: BoardEntry

    var body: some View {
        let board = entry.board
        let line = board.line(.gold, at: entry.date)
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Label("Giá vàng", systemImage: "chart.bar.fill").font(.headline)
                Spacer()
                Text(line.stale ? "Dữ liệu cũ" : "Vang.today").font(.caption).foregroundStyle(.secondary)
            }
            Text("Mua / Bán · triệu đ/lượng").font(.caption2).foregroundStyle(.secondary)
            if let gold = board.gold {
                ForEach(Array(gold.quotes.filter { $0.name != "XAU/USD" }.prefix(family == .systemLarge ? 8 : 2))) { row in
                    HStack {
                        Text(row.name)
                        Spacer()
                        Text("\(price(row.buy.map { $0 / 1e6 }, digits: 3)) / \(price(row.sell.map { $0 / 1e6 }, digits: 3))")
                            .monospacedDigit()
                    }
                }
                if let world = line.second { Text(world).foregroundStyle(.secondary) }
            } else {
                Text("Chưa tải được bảng giá.")
            }
        }
        .font(.caption.bold()).lineLimit(1).minimumScaleFactor(0.75)
    }
}

struct SmallGGGWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "GWeather2", provider: BoardProvider(small: true)) { entry in
            Group {
                if #available(iOS 17.0, *) {
                    Button(intent: NextSmallPage()) { SmallContent(entry: entry) }
                        .buttonStyle(.plain).accessibilityHint("Chuyển trang tiếp theo")
                } else {
                    SmallContent(entry: entry)
                }
            }
            .widgetURL(URL(string: "gweather://ggg"))
            .boardSurface()
        }
        .configurationDisplayName("GWeather 2")
        .description("Lịch, thời tiết, AQI, vàng, tỉ giá, xăng dầu, chấm công và ticket.")
        .supportedFamilies([.systemSmall])
    }
}

private struct SmallContent: View {
    let entry: BoardEntry
    private var page: SmallPage { entry.smallPage }
    private var board: Dashboard { entry.board }

    private var accent: Color {
        switch page {
        case .gold, .fuel: return .orange
        case .air: return AirReading.color(board.air?.band)
        case .attendance: return board.line(.attendance, at: entry.date).alert ? .orange : .green
        case .tickets: return .purple
        case .commute: return .blue
        default: return .blue
        }
    }

    private func heading(_ title: String, _ icon: String, stale: Bool = false) -> some View {
        Label(title + (stale ? " · cũ" : ""), systemImage: icon)
            .font(.caption.bold()).foregroundStyle(accent)
            .frame(maxWidth: .infinity).padding(.vertical, 4)
            .background(accent.opacity(0.14), in: Capsule())
    }

    private func pair(_ row: MarketRow?, scale: Double = 1) -> String {
        func format(_ value: Double?) -> String {
            price(value.map { $0 / scale }, digits: scale > 1 ? 3 : 2, minimum: 2)
        }
        return "\(format(row?.buy)) / \(format(row?.sell))"
    }

    @ViewBuilder private var content: some View {
        switch page {
        case .calendar:
            let lunar = board.days.first { $0.date == BoardDay.key(entry.date) }?.lunar ?? entry.weather?.day?.lunar
            heading("Lịch", "moon.stars.fill")
            Text(BoardDay.key(entry.date, pattern: "dd/MM")).font(.largeTitle.bold())
            Text("Âm lịch: \(lunar ?? "—")")
        case .weather:
            let weather = entry.weather?.snapshot
            heading("Thời tiết", GGGHeader.symbol(for: entry.weather),
                    stale: weather != nil && entry.weather?.stale == true)
            Text(weather.map { "\(price($0.temp, digits: 0))°C" } ?? "—°C").font(.largeTitle.bold())
            Text(weather?.place ?? "Chọn vị trí")
        case .gold:
            heading("Mua / Bán", Panel.gold.icon, stale: board.line(.gold, at: entry.date).stale)
            Text("SJC · triệu đ/lượng").font(.caption2).foregroundStyle(.secondary)
            Text(pair(board.gold?.row("Miếng SJC"), scale: 1e6)).bold()
            Text("Thế giới · USD/oz").font(.caption2).foregroundStyle(.secondary)
            Text(pair(board.gold?.row("XAU/USD"))).bold()
        case .rates:
            heading("VCB · Giá bán", Panel.rates.icon, stale: board.line(.rates, at: entry.date).stale)
            ForEach(["USD", "EUR"], id: \.self) { code in
                Text(code).font(.caption2).foregroundStyle(.secondary)
                Text(price(board.rates?.row(code)?.sell) + " đ").font(.headline)
            }
        case .air:
            let line = board.line(.air, at: entry.date)
            heading("US AQI", Panel.air.icon, stale: line.stale)
            if let air = board.air {
                Text(entry.weather?.snapshot?.place ?? "Không khí").font(.caption2)
                Text(String(air.aqi)).font(.largeTitle.bold()).foregroundStyle(AirReading.color(air.band))
                Text(air.label).font(.caption.bold())
                Text(air.detail).font(.caption2)
            } else { Text(line.text).lineLimit(2) }
        case .commute:
            let line = board.line(.commute, at: entry.date)
            heading(line.title, Panel.commute.icon, stale: line.stale)
            Text(line.badge).font(.title2.bold())
            Text(line.text).font(.caption).lineLimit(2)
        case .fuel:
            let line = board.line(.fuel, at: entry.date)
            heading("Xăng dầu · V\(BoardStorage.fuelRegion)", Panel.fuel.icon, stale: line.stale)
            if let fuel = board.fuel {
                ForEach(fuel.rows, id: \.label) { row in
                    HStack {
                        Text(row.shortName)
                        Spacer(minLength: 3)
                        Text(row.amount(BoardStorage.fuelRegion)).bold()
                    }.font(.caption)
                }
                Text(fuel.shortDate + " · đ/lít").font(.caption2)
            } else { Text(line.text) }
        case .attendance:
            let line = board.line(.attendance, at: entry.date)
            heading("Chấm công", Panel.attendance.icon, stale: line.stale)
            if line.title != Panel.attendance.title { Text(line.title).font(.caption2) }
            Text(line.text).bold().lineLimit(2)
            if !line.badge.isEmpty { Text(line.badge).foregroundStyle(accent) }
        case .tickets:
            let line = board.line(.tickets, at: entry.date)
            heading("Ticket", Panel.tickets.icon, stale: line.stale)
            if board.configured, let count = board.tickets?.openCount {
                Text(String(count)).font(.largeTitle.bold())
                Text("Cần xử lý")
            } else {
                Text(line.text).lineLimit(2)
            }
        }
    }

    var body: some View {
        VStack(spacing: 3) {
            content
            HStack(spacing: 4) {
                ForEach(SmallPage.pages(board.route != nil), id: \.self) { item in
                    Capsule().fill(accent.opacity(item == page ? 1 : 0.28))
                        .frame(width: item == page ? 14 : 5, height: 5)
                }
            }.accessibilityHidden(true).padding(.top, 3)
        }
        .font(.subheadline).monospacedDigit().lineLimit(1).minimumScaleFactor(0.65)
        .multilineTextAlignment(.center).frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(accent.opacity(page == .air ? 0.15 : 0), in: RoundedRectangle(cornerRadius: 14))
        .contentShape(Rectangle()).privacySensitive(page == .attendance || page == .tickets || page == .commute)
    }
}
