import SwiftUI
import Shared

struct RouteProfile: Codable, Equatable {
    var home = ""
    var office = ""
    var start = "08:00"
    var end = "17:30"
    var bike = false
    var key = ""

    var valid: Bool {
        !key.isEmpty && CommuteClient.shared.valid(home: home, office: office, start: start, end: end)
    }

    var directions: URL? {
        let back = CommuteClient.shared.goingHome(start: start, end: end)
        var url = URLComponents(string: "https://www.google.com/maps/dir/")
        url?.queryItems = [
            URLQueryItem(name: "api", value: "1"),
            URLQueryItem(name: "origin", value: back ? office : home),
            URLQueryItem(name: "destination", value: back ? home : office),
            URLQueryItem(name: "travelmode", value: bike ? "two-wheeler" : "driving")
        ]
        return url?.url
    }
}

struct CommuteSection: View {
    @ObservedObject var store: DashboardStore
    @State private var draft = RouteProfile()
    @State private var error = ""
    @State private var expanded = false

    private var profile: RouteProfile {
        var result = draft
        result.home = result.home.trimmingCharacters(in: .whitespacesAndNewlines)
        result.office = result.office.trimmingCharacters(in: .whitespacesAndNewlines)
        result.key = result.key.trimmingCharacters(in: .whitespacesAndNewlines)
        if result.key.isEmpty { result.key = store.routeProfile?.key ?? "" }
        return result
    }

    var body: some View {
        Section {
            if let route = store.board.route {
                PanelCard(panel: .commute, line: route.line(at: Date()))
                if let reason = route.error { Text(reason).foregroundStyle(.orange) }
                if let url = store.routeProfile?.directions { Link("Mở Google Maps", destination: url) }
            }
            DisclosureGroup("Cấu hình TomTom", isExpanded: $expanded) {
                TextField("Nhà", text: $draft.home)
                TextField("Công ty", text: $draft.office)
                LabeledContent("Đi làm") {
                    TextField("HH:mm", text: $draft.start).multilineTextAlignment(.trailing)
                }
                LabeledContent("Về nhà") {
                    TextField("HH:mm", text: $draft.end).multilineTextAlignment(.trailing)
                }
                Picker("Phương tiện", selection: $draft.bike) {
                    Text("Ô tô").tag(false)
                    Text("Xe máy").tag(true)
                }.pickerStyle(.segmented)
                SecureField(store.routeProfile == nil ? "API key TomTom" : "Key mới (để trống nếu giữ nguyên)", text: $draft.key)
                Text("Nhập địa chỉ tại Việt Nam hoặc vĩ độ, kinh độ. TomTom nhận hai điểm khi tính tuyến. Bật Routing API và Geocoding nếu dùng địa chỉ. Khóa lưu trong Keychain.")
                    .font(.footnote).foregroundStyle(.secondary)
                if !profile.valid && !draft.home.isEmpty && !draft.office.isEmpty {
                    Text("Kiểm tra key, hai địa điểm và giờ HH:mm khác nhau.").font(.footnote)
                }
                Button(store.routeLoading ? "Đang tải…" : "Lưu và cập nhật") {
                    do {
                        try store.setRoute(profile)
                        draft.key = ""
                        error = ""
                        Task { await store.refreshRoute(manual: true) }
                    } catch { self.error = "Không lưu được cấu hình TomTom." }
                }.disabled(!profile.valid || store.routeLoading)
                if store.routeProfile != nil || store.board.route != nil {
                    Button("Xóa tuyến và khóa TomTom", role: .destructive) {
                        do {
                            try store.setRoute(nil)
                            draft = RouteProfile()
                            error = ""
                        } catch { self.error = "Không xóa được cấu hình TomTom." }
                    }
                }
                if !error.isEmpty { Text(error).foregroundStyle(.red) }
            }
        } header: {
            Text("Thời gian di chuyển")
        } footer: {
            Text("Ước tính nếu đi ngay theo chiều có giờ khởi hành gần nhất. Không theo dõi GPS nền.")
        }
        .onAppear {
            draft = store.routeProfile ?? RouteProfile()
            draft.key = ""
        }
        .onDisappear { draft.key = "" }
    }
}
