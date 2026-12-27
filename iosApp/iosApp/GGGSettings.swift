import SwiftUI
import WidgetKit

struct GGGSettings: View {
    @EnvironmentObject private var updates: UpdateCheck
    @ObservedObject var store: DashboardStore
    @State private var environment = Account.Environment.production
    @State private var endpoint = Account.Environment.production.server
    @State private var tenant = ""
    @State private var username = ""
    @State private var key = ""
    @State private var confirmClear = false
    @AppStorage("ggg-fuel-region", store: BoardStorage.group.flatMap { UserDefaults(suiteName: $0) }) private var fuelRegion = 1
    @State private var options = BoardStorage.settings
    @State private var page = SlidePosition(panel: .gold)
    @State private var editing = EditMode.inactive
    private var pages: [SlidePosition] { options.pages(store.board) }

    private var provisionedKey: String {
        guard environment == .production, Account.normalizeEndpoint(endpoint) == environment.server,
              store.account == nil, !store.locked,
              let values = UserDefaults.standard.dictionary(forKey: "com.apple.configuration.managed") else { return "" }
        return values["GGGProductionKey"] as? String ?? ""
    }
    @State private var error = ""

    private var draft: Account {
        Account(environment: environment, tenant: tenant.trimmingCharacters(in: .whitespacesAndNewlines),
                username: username.trimmingCharacters(in: .whitespacesAndNewlines), key: key,
                endpoint: Account.normalizeEndpoint(endpoint) ?? endpoint)
    }

    private var unchanged: Bool {
        guard let saved = store.account else { return false }
        return draft.baseURL != nil && saved.baseURL == draft.baseURL &&
            saved.environment == environment && saved.tenant == draft.tenant &&
            saved.username == draft.username && key.isEmpty
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    preview
                        .listRowInsets(EdgeInsets(top: 12, leading: 10, bottom: 12, trailing: 10))
                } header: {
                    Text("Widget GWeather")
                } footer: {
                    #if GGG_SIDELOAD
                    if store.sharingFailed && (store.account != nil || store.routeProfile != nil) {
                        Text("Không ghi được dữ liệu cho widget. Kiểm tra quyền Keychain Sharing khi ký lại IPA. Bạn vẫn có thể xem mục Công việc bên dưới.").foregroundStyle(.orange)
                    }
                    Text("Widget tự lấy vị trí và dữ liệu công khai. Thứ tự thẻ, giờ công và ticket chỉ đồng bộ nếu bản ký cho phép chia sẻ Keychain. Nếu thẻ báo chưa đồng bộ, mở tab GWeather để xem mục Công việc.")
                    #else
                    Text("Vuốt để chọn thẻ trên widget. Giờ công và tên ticket có thể hiện trên màn hình chính.")
                    #endif
                }
                CommuteSection(store: store)
                slideEditor
                #if !GGG_SIDELOAD
                Section("GWeather 2 · 2×2") {
                    Button("Chuyển trang GWeather 2") {
                        let now = Date()
                        let next = BoardStorage.smallRotation.current(at: now, interval: options.widgetInterval, advance: 1, hasRoute: store.board.route != nil)
                        BoardStorage.smallRotation = SmallRotation(page: next, start: now)
                        WidgetCenter.shared.reloadTimelines(ofKind: "GWeather2")
                    }
                    Text("Tám trang và thẻ di chuyển khi có tuyến, dùng chung thời gian tự chuyển. Chấm công và số ticket vẫn hiện khi bạn ẩn thẻ trên GWeather.")
                        .font(.caption).foregroundStyle(.secondary)
                }
                #endif
                Section {
                    Picker("Môi trường", selection: Binding(get: { environment }, set: { option in
                        guard option != environment else { return }
                        environment = option
                        endpoint = store.account?.environment == option ? (store.account?.baseURL ?? option.server) : option.server
                        key = provisionedKey
                        error = ""
                    })) {
                        ForEach(Account.Environment.allCases, id: \.self) { Text($0.rawValue).tag($0) }
                    }.pickerStyle(.segmented)
                    Text("Địa chỉ API NDA").font(.caption).foregroundStyle(.secondary)
                    TextField("Tên miền hoặc địa chỉ HTTPS", text: Binding(get: { endpoint }, set: { value in
                        if Account.normalizeEndpoint(value) != Account.normalizeEndpoint(endpoint) { key = "" }
                        endpoint = value
                        error = ""
                    })).keyboardType(.URL).accessibilityIdentifier("ndaEndpoint")
                    if draft.baseURL == nil {
                        Text("Nhập tên miền hoặc địa chỉ HTTPS hợp lệ.").font(.caption).foregroundStyle(.red)
                    } else {
                        Text("Dùng chung cho chấm công và ticket. Ứng dụng tự thêm /api/widgets/…")
                            .font(.caption).foregroundStyle(.secondary)
                    }
                    if endpoint != environment.server {
                        Button("Khôi phục địa chỉ mặc định") {
                            endpoint = environment.server
                            key = provisionedKey
                            error = ""
                        }
                    }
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
                    Text("Khóa gồm 32–512 ký tự, được lưu trong Keychain. Khi đổi máy chủ, môi trường hoặc tài khoản, hãy nhập lại khóa.")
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
                        if let tickets = store.board.tickets, !tickets.rows.isEmpty {
                            DisclosureGroup("Xem ticket (\(tickets.rows.count)/\(tickets.openCount))") {
                                ForEach(tickets.rows.indices, id: \.self) { index in
                                    let item = tickets.rows[index]
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(item.ticketId).font(.caption.bold()).foregroundStyle(.purple)
                                        Text(item.title ?? "Chưa có tiêu đề").fixedSize(horizontal: false, vertical: true)
                                    }
                                }
                            }
                        }
                    }
                }
                Section("Thông tin ứng dụng") {
                    Button(updates.checking ? "Đang kiểm tra…" : "Kiểm tra cập nhật") {
                        Task { await updates.check(manual: true) }
                    }.disabled(updates.checking)
                    if !updates.message.isEmpty {
                        Text(updates.message).font(.footnote).foregroundStyle(.secondary)
                    }
                    HStack(spacing: 12) {
                        Image("Brand").resizable().scaledToFit().frame(width: 64, height: 64).clipShape(Circle())
                        VStack(alignment: .leading, spacing: 4) {
                            Text("GWeather").font(.headline)
                            Text("GGG NET · " + (Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""))
                                .foregroundStyle(.secondary)
                        }
                    }
                }
            }
            .environment(\.editMode, $editing)
            .navigationTitle("GWeather")
            .scrollDismissesKeyboard(.immediately)
            .keyboardDoneButton()
            .onChange(of: options) { value in
                if BoardStorage.settings.widgetInterval != value.widgetInterval {
                    BoardStorage.smallRotation = SmallRotation(page: .calendar, start: Date())
                }
                BoardStorage.settings = value
                #if GGG_SIDELOAD
                store.shareWork(value)
                #endif
                WidgetCenter.shared.reloadTimelines(ofKind: "GWeather2")
                page = value.pages(store.board).first ?? SlidePosition(panel: .gold)
                WidgetCenter.shared.reloadTimelines(ofKind: "GWeather")
            }
            .onChange(of: pages) { updated in
                if !updated.contains(page), let first = updated.first { page = first }
            }
            .onAppear {
                page = BoardStorage.rotation.page(at: Date(), pages: pages, interval: options.widgetInterval)
                key = provisionedKey
                if let account = store.account {
                    environment = account.environment
                    endpoint = account.baseURL ?? account.environment.server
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

    private var slideEditor: some View {
        Section {
            ForEach(options.order, id: \.self) { panel in
                Toggle(isOn: Binding(get: { !options.hidden.contains(panel) }, set: { enabled in
                    if enabled { options.hidden.remove(panel) }
                    else if options.visible.count > 1 { options.hidden.insert(panel) }
                })) {
                    Label(panel.title, systemImage: panel.icon)
                }
                .disabled(options.visible == [panel] && editing == .inactive)
            }
            .onMove { source, target in options.order.move(fromOffsets: source, toOffset: target) }
            Picker("Giá xăng dầu", selection: $fuelRegion) {
                Text("Vùng 1").tag(1)
                Text("Vùng 2").tag(2)
            }.onChange(of: fuelRegion) { _ in
                WidgetCenter.shared.reloadTimelines(ofKind: "GWeather")
                WidgetCenter.shared.reloadTimelines(ofKind: "GWeather2")
            }
            Picker("Tự chuyển thẻ", selection: $options.secondsPerPage) {
                ForEach(SlideOptions.seconds, id: \.self) { value in
                    Text(value == 0 ? "Tắt" : "\(value) giây").tag(value)
                }
            }
        } header: {
            HStack {
                Text("Thứ tự và hiển thị")
                Spacer()
                Button(editing.isEditing ? "Xong" : "Sắp xếp") {
                    withAnimation { editing = editing.isEditing ? .inactive : .active }
                }.accessibilityIdentifier("gggReorder")
            }
        } footer: {
            Text("Bản xem trước chuyển theo giây. Khi bật, widget màn hình chính đề nghị đổi thẻ mỗi 5 phút theo lịch iOS. Chạm thẻ để chuyển ngay trên iOS 17 trở lên. Giá tham khảo từ VietFuelAPI. US AQI và PM2.5 ước tính từ Open-Meteo · CAMS ENSEMBLE.")
        }
    }

    private var preview: some View {
        TimelineView(.periodic(from: Date(), by: 60)) { timeline in
            let date = timeline.date
            let weather = WeatherFile.widget?.snapshot()?.entries(from: date).first
            let lunar = store.board.days.first { $0.date == BoardDay.key(date) }?.lunar
            VStack(spacing: 6) {
                GGGHeader(date: date, weather: weather, lunar: lunar)
                TabView(selection: Binding(get: { page }, set: { value in
                    guard value != page else { return }
                    page = value
                    BoardStorage.select(value)
                    WidgetCenter.shared.reloadTimelines(ofKind: "GWeather")
                })) {
                    ForEach(pages, id: \.self) { position in
                        PanelCard(panel: position.panel, line: store.board.line(position.panel, at: date, ticket: position.ticket))
                            .tag(position)
                    }
                }.tabViewStyle(.page(indexDisplayMode: .never)).frame(height: 72)
                PageDots(pages: pages, selected: page, airBand: store.board.air?.band)
            }
        }
        .task(id: PreviewCycle(page: page, pages: pages, seconds: options.secondsPerPage)) {
            let delay = options.secondsPerPage
            guard delay > 0, pages.count > 1 else { return }
            do { try await Task.sleep(nanoseconds: UInt64(delay) * 1_000_000_000) }
            catch { return }
            guard !Task.isCancelled, let index = pages.firstIndex(of: page) else { return }
            // Preview ticks must not reload WidgetKit or override manual page selection.
            withAnimation { page = pages[(index + 1) % pages.count] }
        }
    }

    private struct PreviewCycle: Equatable {
        let page: SlidePosition
        let pages: [SlidePosition]
        let seconds: Int
    }

    private func message(_ code: Int) -> String {
        switch code {
        case -1: return "Phản hồi không đúng định dạng JSON. Kiểm tra địa chỉ API NDA."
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
            endpoint = account?.baseURL ?? environment.server
            tenant = account?.tenant ?? ""
            username = account?.username ?? ""
            if account != nil { sync() }
        } catch {
            self.error = "Không lưu được cấu hình. Hãy kiểm tra Keychain và thử lại."
        }
    }
}
