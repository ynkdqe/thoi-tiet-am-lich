import SwiftUI
import WidgetKit

extension WidgetEntry: TimelineEntry {
    static func empty(_ date: Date) -> WidgetEntry {
        WidgetEntry(date: date, snapshot: nil, day: nil, stale: true)
    }
}

private struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> WidgetEntry { .empty(Date()) }

    func getSnapshot(in context: Context, completion: @escaping (WidgetEntry) -> Void) {
        let now = Date()
        completion(WeatherFile.widget?.snapshot()?.entries(from: now).first ?? .empty(now))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<WidgetEntry>) -> Void) {
        #if GGG_STANDALONE_WIDGET
        Task { @MainActor in
            await WidgetSources.shared.refresh()
            let now = Date()
            let entries = WeatherFile.widget?.snapshot()?.entries(from: now) ?? [.empty(now)]
            completion(Timeline(entries: entries, policy: .after(now.addingTimeInterval(1800))))
        }
        #else
        let now = Date()
        let entries = WeatherFile.widget?.snapshot()?.entries(from: now) ?? [.empty(now)]
        // A refresh in the app asks WidgetCenter to replace this offline timeline.
        completion(Timeline(entries: entries, policy: .never))
        #endif
    }
}

private struct WeatherCard: View {
    let entry: WidgetEntry

    @ViewBuilder private var content: some View {
        if let weather = entry.snapshot, let day = entry.day {
            VStack(alignment: .leading, spacing: 6) {
                Label(weather.place, systemImage: "mappin.and.ellipse")
                    .font(.headline)
                HStack(spacing: 12) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("\(weather.temp, specifier: "%.0f")°C")
                            .font(.system(size: 32, weight: .semibold, design: .rounded))
                        Text(weather.description).font(.subheadline)
                    }
                    Spacer(minLength: 0)
                    Divider()
                    VStack(alignment: .leading, spacing: 6) {
                        Label(entry.date.formatted(.dateTime.day().month().locale(Locale(identifier: "vi_VN"))),
                              systemImage: "calendar")
                        Label(day.lunar, systemImage: "moon.fill")
                            .accessibilityLabel("Âm lịch \(day.lunar)")
                    }
                    .font(.subheadline.weight(.medium))
                }
                HStack(spacing: 4) {
                    if entry.stale {
                        Text("Dữ liệu cũ ·").foregroundStyle(.orange)
                    }
                    Text("Cập nhật")
                    Text(weather.updated, style: .time)
                    Spacer(minLength: 0)
                    Text("Open-Meteo")
                }
                .font(.caption2)
                .foregroundStyle(.secondary)
            }
            .lineLimit(1)
            .minimumScaleFactor(0.7)
        } else {
            VStack(spacing: 8) {
                Label("Thời tiết và Âm lịch", systemImage: "cloud.moon.fill")
                    .font(.headline)
                Text("Mở GWeather, chọn định vị và cho phép widget dùng vị trí.")
                    .font(.subheadline)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(.secondary)
            }
        }
    }

    var body: some View {
        if #available(iOS 17.0, *) {
            content.containerBackground(for: .widget) { Color(.systemBackground) }
        } else {
            content.padding().background(Color(.systemBackground))
        }
    }
}

@main
struct WeatherWidgets: WidgetBundle {
    var body: some Widget {
        WeatherLunarWidget()
        GGGWidget()
        SmallGGGWidget()
        GoldWidget()
    }
}

struct WeatherLunarWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "WeatherLunarWidget", provider: Provider()) { entry in
            WeatherCard(entry: entry)
                .widgetURL(URL(string: "gweather://home"))
        }
        .configurationDisplayName("Thời tiết và Âm lịch")
        .description("Dự báo gần nhất và ngày âm lịch hôm nay.")
        .supportedFamilies([.systemMedium])
    }
}
