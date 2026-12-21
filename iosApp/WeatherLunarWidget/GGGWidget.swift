import SwiftUI
import WidgetKit
import AppIntents

private struct BoardEntry: TimelineEntry {
    let date: Date
    let board: Dashboard
    let weather: WidgetEntry?
    let panel: Panel
}

private struct BoardProvider: TimelineProvider {
    func placeholder(in context: Context) -> BoardEntry {
        BoardEntry(date: Date(), board: Dashboard(), weather: nil, panel: .rates)
    }

    func getSnapshot(in context: Context, completion: @escaping (BoardEntry) -> Void) {
        completion(entries().first ?? placeholder(in: context))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<BoardEntry>) -> Void) {
        completion(Timeline(entries: entries(), policy: .atEnd))
    }

    private func entries() -> [BoardEntry] {
        let now = Date()
        let board = Dashboard.load(BoardStorage.file)
        let forecast = WeatherFile.widget?.snapshot()
        let rotation = BoardStorage.rotation
        let elapsed = max(0, now.timeIntervalSince(rotation.start))
        let next = now.addingTimeInterval(Rotation.interval - elapsed.truncatingRemainder(dividingBy: Rotation.interval))
        var times = Set((0..<12).map { next.addingTimeInterval(Double($0) * Rotation.interval) })
        times.insert(now)
        for zone in [TimeZone.current, BoardDay.vietnam] {
            times.insert(BoardDay.midnight(after: now, zone: zone))
        }
        if let forecast { times.insert(forecast.updated.addingTimeInterval(7200)) }
        for (kind, stamp) in board.saved {
            times.insert(stamp.addingTimeInterval(kind.personal ? 7200 : 3600))
        }
        return times.sorted().filter { $0 >= now && $0 <= now.addingTimeInterval(21600) }.map { date in
            let panel = rotation.page(at: date)
            return BoardEntry(date: date, board: board, weather: forecast?.entries(from: date).first, panel: panel)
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
        StaticConfiguration(kind: "GGG", provider: BoardProvider()) { entry in
            let panel = entry.panel
            let day = entry.board.days.first { $0.date == BoardDay.key(entry.date) }
            VStack(spacing: 5) {
                Link(destination: URL(string: "weatherlunar://home")!) {
                    GGGHeader(date: entry.date, weather: entry.weather, lunar: day?.lunar ?? entry.weather?.day?.lunar)
                }
                let card = PanelCard(panel: panel, line: entry.board.line(panel, at: entry.date))
                if #available(iOS 17.0, *) {
                    Button(intent: NextGGGPanel()) { card }
                        .buttonStyle(.plain).accessibilityHint("Chuyển thẻ tiếp theo")
                } else {
                    card
                }
                PageDots(panel: panel)
            }
            .widgetURL(URL(string: "weatherlunar://ggg"))
            .boardSurface()
        }
        .configurationDisplayName("GGG")
        .description("Thời tiết, lịch âm, tỉ giá, vàng, chấm công và ticket.")
        .supportedFamilies([.systemMedium])
    }
}

struct GoldWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "GoldPrices", provider: BoardProvider()) { entry in
            GoldContent(entry: entry)
                .widgetURL(URL(string: "weatherlunar://gold"))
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
                Text("Mở ứng dụng để tải bảng giá.")
            }
        }
        .font(.caption.bold()).lineLimit(1).minimumScaleFactor(0.75)
    }
}
