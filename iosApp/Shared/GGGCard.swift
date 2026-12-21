import SwiftUI

extension Panel {
    var tint: Color {
        switch self {
        case .rates: return .blue
        case .gold: return .orange
        case .attendance: return .green
        case .tickets: return .purple
        }
    }
}

struct PanelCard: View {
    let panel: Panel
    let line: CardLine

    var body: some View {
        Group {
            if panel == .tickets {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 5) {
                        Image(systemName: panel.icon).foregroundStyle(panel.tint)
                        Text(line.title + (line.stale ? " · cũ" : "")).font(.caption.bold())
                            .minimumScaleFactor(0.78)
                        Spacer(minLength: 2)
                        if !line.badge.isEmpty {
                            Text(line.badge).font(.caption2.bold())
                                .padding(.horizontal, 7).padding(.vertical, 2)
                                .background(panel.tint.opacity(0.25), in: Capsule())
                                .frame(maxWidth: 105, alignment: .trailing)
                        }
                    }
                    Text(line.text).font(.caption).lineLimit(2).minimumScaleFactor(0.88)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
            } else {
                regularContent
            }
        }
        .lineLimit(1)
        .padding(.horizontal, 10).padding(.vertical, 5)
        .frame(maxWidth: .infinity, minHeight: 52)
        .background(panel.tint.opacity(0.13), in: RoundedRectangle(cornerRadius: 14))
        .privacySensitive(panel.personal)
    }

    private var regularContent: some View {
        HStack(spacing: 8) {
            Image(systemName: panel.icon).font(.title3).foregroundStyle(panel.tint)
            VStack(alignment: .leading, spacing: 2) {
                Text(line.title + (line.stale ? " · cũ" : "")).font(.subheadline.bold())
                Text(line.text).font(.caption).monospacedDigit()
                if let second = line.second { Text(second).font(.caption).monospacedDigit() }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .minimumScaleFactor(0.76)
            .layoutPriority(line.badge.isEmpty ? 1 : 0)
            if !line.badge.isEmpty {
                Text(line.badge).font(.caption2.bold()).truncationMode(.tail)
                    .lineLimit(1).minimumScaleFactor(0.85)
                    .padding(.horizontal, 7).padding(.vertical, 5)
                    .background((line.alert ? Color.orange : panel.tint).opacity(0.25), in: Capsule())
                    .frame(maxWidth: 85, alignment: .trailing)
                    .layoutPriority(1)
            }
        }
    }
}

struct GGGHeader: View {
    let date: Date
    let weather: WidgetEntry?
    let lunar: String?

    static func symbol(for weather: WidgetEntry?) -> String {
        let text = weather?.snapshot?.description.lowercased() ?? ""
        if text.contains("dông") { return "cloud.bolt.rain.fill" }
        if text.contains("tuyết") { return "cloud.snow.fill" }
        if text.contains("mưa") { return "cloud.rain.fill" }
        if text.contains("quang") { return "sun.max.fill" }
        if text.contains("sương") { return "cloud.fog.fill" }
        return "cloud.sun.fill"
    }

    var body: some View {
        HStack(spacing: 6) {
            HStack(spacing: 7) {
                Image(systemName: Self.symbol(for: weather)).symbolRenderingMode(.multicolor).font(.title)
                VStack(alignment: .leading, spacing: 1) {
                    Text(weather?.snapshot.map { "\(price($0.temp, digits: 0))°C" } ?? "—°C")
                        .font(.title2.bold())
                    Label((weather?.snapshot?.place ?? "Chọn vị trí") + (weather?.snapshot != nil && weather?.stale == true ? " · cũ" : ""),
                          systemImage: "mappin").font(.caption2).foregroundStyle(.secondary)
                }
            }
            .frame(maxWidth: .infinity)
            Divider().frame(height: 34)
            HStack(spacing: 7) {
                Image(systemName: "moon.fill").foregroundStyle(.yellow).font(.title2)
                VStack(alignment: .leading, spacing: 1) {
                    Text(BoardDay.key(date, pattern: "dd/MM")).font(.title2.bold())
                    Text("Âm lịch: \(lunar ?? "—")").font(.caption2).foregroundStyle(.secondary)
                }
            }
            .frame(maxWidth: .infinity)
        }
        .lineLimit(1).minimumScaleFactor(0.7)
    }
}

struct PageDots: View {
    let pages: [SlidePosition]
    let selected: SlidePosition
    var body: some View {
        HStack(spacing: 5) {
            if pages.count > 1 {
                ForEach(pages, id: \.self) { page in
                    Capsule().fill(selected.panel.tint.opacity(selected == page ? 1 : 0.28))
                        .frame(width: selected == page ? 16 : 6, height: 6)
                }
            }
        }
        .accessibilityHidden(true)
    }
}
