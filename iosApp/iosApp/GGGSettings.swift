import SwiftUI
import WidgetKit

struct GGGSettings: View {
    @ObservedObject var store: DashboardStore
    @State private var environment = Account.Environment.production
    @State private var tenant = ""
    @State private var username = ""
    @State private var key = ""
    @State private var confirmClear = false
    @State private var page = BoardStorage.rotation.page(at: Date())
    @State private var error = ""

    private var draft: Account {
        Account(environment: environment, tenant: tenant.trimmingCharacters(in: .whitespacesAndNewlines),
                username: username.trimmingCharacters(in: .whitespacesAndNewlines), key: key)
    }

    private var unchanged: Bool {
        guard let saved = store.account else { return false }
        return saved.environment == environment && saved.tenant == draft.tenant &&
            saved.username == draft.username && key.isEmpty
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    preview
                        .listRowInsets(EdgeInsets(top: 12, leading: 10, bottom: 12, trailing: 10))
                } header: {
                    Text("Widget GGG")
                } footer: {
                    Text("Vuốt để chọn thẻ trên widget. Giờ công và tên ticket có thể hiện trên màn hình chính.")
                }
                Section {
                    Picker("Môi trường", selection: $environment) {
                        ForEach(Account.Environment.allCases, id: \.self) { Text($0.rawValue).tag($0) }
                    }.pickerStyle(.segmented).onChange(of: environment) { _ in key = "" }
                    Text(environment.server).font(.caption).foregroundStyle(.secondary)
                    TextField("Tenant (tên hoặc UUID)", text: $tenant).accessibilityIdentifier("ndaTenant")
                    TextField("Username NDA", text: $username).accessibilityIdentifier("ndaUsername")
                    SecureField(unchanged ? "API key mới (tùy chọn)" : "API key", text: $key)
                        .accessibilityIdentifier("ndaKey")
                    if !error.isEmpty { Text(error).foregroundStyle(.red) }
                    Button {
                        if unchanged { sync() } else { save(draft) }
                    } label: {
                        HStack {
                            Text(unchanged ? "Đồng bộ lại" : "Lưu và đồng bộ")
                            Spacer()
                            if store.loading { ProgressView() }
                        }
                    }
                    .disabled(store.loading || !(unchanged || draft.valid))
                    if store.account != nil || store.locked {
                        Button("Xóa cấu hình", role: .destructive) { confirmClear = true }
                    }
                } header: {
                    Text("Kết nối NDA")
                } footer: {
                    Text("Khóa gồm 32–512 ký tự, được lưu trong Keychain. Khi đổi môi trường hoặc tài khoản, hãy nhập lại khóa.")
                }
                .textInputAutocapitalization(.never).autocorrectionDisabled()
                if !store.notice.isEmpty { Text(store.notice).font(.footnote) }
                if store.account != nil {
                    Section("Công việc") {
                        ForEach([Panel.attendance, .tickets], id: \.self) { panel in
                            PanelCard(panel: panel, line: store.board.line(panel, at: Date()))
                            if let code = store.board.failures[panel] {
                                Text(message(code)).font(.footnote).foregroundStyle(.orange)
                            }
                        }
                    }
                }
                Section("Thông tin ứng dụng") {
                    HStack(spacing: 12) {
                        Image("Brand").resizable().scaledToFit().frame(width: 64, height: 64)
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Thời tiết và Âm lịch").font(.headline)
                            Text("GGG DF1 · " + (Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""))
                                .foregroundStyle(.secondary)
                        }
                    }
                }
            }
            .navigationTitle("GGG")
            .onAppear {
                if let account = store.account {
                    environment = account.environment
                    tenant = account.tenant
                    username = account.username
                }
            }
            .onDisappear { key = "" }
            .confirmationDialog("Xóa khóa và dữ liệu công việc?", isPresented: $confirmClear) {
                Button("Xóa cấu hình", role: .destructive) { save(nil) }
                Button("Hủy", role: .cancel) {}
            }
        }
    }

    private var preview: some View {
        TimelineView(.periodic(from: Date(), by: 60)) { timeline in
            let date = timeline.date
            let weather = WeatherFile.widget?.snapshot()?.entries(from: date).first
            let lunar = store.board.days.first { $0.date == BoardDay.key(date) }?.lunar
            VStack(spacing: 6) {
                GGGHeader(date: date, weather: weather, lunar: lunar)
                TabView(selection: $page) {
                    ForEach(Panel.allCases, id: \.self) { panel in
                        PanelCard(panel: panel, line: store.board.line(panel, at: date)).tag(panel)
                    }
                }.tabViewStyle(.page(indexDisplayMode: .never)).frame(height: 72)
                PageDots(panel: page)
                    .onChange(of: page) { value in
                        BoardStorage.select(value)
                        WidgetCenter.shared.reloadTimelines(ofKind: "GGG")
                    }
            }
        }
    }

    private func message(_ code: Int) -> String {
        switch code {
        case 401: return "401 · Kiểm tra môi trường, API key, tenant và username."
        case 403: return "403 · Nhờ quản trị viên kiểm tra quyền truy cập."
        case 404: return "404 · Kiểm tra API và liên kết hồ sơ nhân viên."
        case 400: return "400 · Kiểm tra tham số yêu cầu."
        default: return "Không đồng bộ được. Hãy kiểm tra kết nối và thử lại."
        }
    }

    private func sync() {
        error = ""
        Task { await store.refresh(manual: true, panels: [.attendance, .tickets]) }
    }

    private func save(_ account: Account?) {
        do {
            try store.replace(account)
            error = ""
            key = ""
            tenant = account?.tenant ?? ""
            username = account?.username ?? ""
            if account != nil { sync() }
        } catch {
            self.error = "Không lưu được cấu hình. Hãy kiểm tra Keychain và thử lại."
        }
    }
}
