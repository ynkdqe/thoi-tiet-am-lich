import SwiftUI

struct FinanceView: View {
    @ObservedObject var store: DashboardStore
    @Binding var panel: Panel
    @State private var currency = "USD"
    @State private var amount = "1"
    @State private var toVND = true
    @State private var transfer = false

    private var table: MarketTable? { panel == .rates ? store.board.rates : store.board.gold }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    Picker("Bảng giá", selection: $panel) {
                        Text("Ngoại tệ").tag(Panel.rates)
                        Text("Giá vàng").tag(Panel.gold)
                    }.pickerStyle(.segmented)
                    HStack {
                        VStack(alignment: .leading) {
                            Text(panel == .rates ? "Vietcombank" : "Vang.today").font(.headline)
                            if let table { Text(table.updated).font(.caption).foregroundStyle(.secondary) }
                        }
                        Spacer()
                        if store.loading { ProgressView() }
                        Button { Task { await store.refresh(manual: true, panels: [panel]) } } label: {
                            Label("Làm mới", systemImage: "arrow.clockwise").labelStyle(.iconOnly)
                        }.disabled(store.loading)
                    }
                    if !store.notice.isEmpty { Text(store.notice).font(.footnote).foregroundStyle(.secondary) }
                    if let table {
                        if store.board.line(panel, at: Date()).stale {
                            Label("Dữ liệu cũ", systemImage: "clock").foregroundStyle(.orange)
                        }
                        if panel == .rates {
                            converter(table)
                            prices("Ngoại tệ · VND", table.quotes, transfer: true)
                        } else {
                            prices("Trong nước · đ/lượng", table.quotes.filter { $0.name != "XAU/USD" })
                            prices("Thế giới · USD/oz", table.quotes.filter { $0.name == "XAU/USD" })
                        }
                    } else if !store.loading {
                        Label("Chưa có bảng giá. Kéo xuống để thử lại.", systemImage: "arrow.down.circle")
                    }
                }.padding()
            }
            .scrollDismissesKeyboard(.interactively)
            .keyboardDoneButton()
            .refreshable { await store.refresh(manual: true, panels: [panel]) }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Tỉ giá & vàng")
        }
    }

    @ViewBuilder private func converter(_ table: MarketTable) -> some View {
        if let chosen = table.row(currency) ?? table.quotes.first {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Text("Quy đổi").font(.headline)
                    Spacer()
                    Picker("Ngoại tệ", selection: $currency) {
                        ForEach(table.quotes) { Text($0.name).tag($0.name) }
                    }
                }
                HStack {
                    TextField("Số tiền", text: $amount).keyboardType(.decimalPad)
                        .textFieldStyle(.roundedBorder)
                    Text(toVND ? chosen.name : "VND")
                    Button { toVND.toggle() } label: { Image(systemName: "arrow.left.arrow.right") }
                        .accessibilityLabel("Đảo chiều quy đổi")
                }
                if toVND {
                    Picker("Hình thức", selection: $transfer) {
                        Text("Tiền mặt").tag(false)
                        Text("Chuyển khoản").tag(true)
                    }.pickerStyle(.segmented)
                }
                Text(chosen.convert(amount, toVND: toVND, byTransfer: transfer) + " " + (toVND ? "VND" : chosen.name))
                    .font(.title2.bold()).foregroundStyle(.teal).lineLimit(1).minimumScaleFactor(0.6)
            }
            .padding().background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20))
        }
    }

    @ViewBuilder private func prices(_ title: String, _ rows: [MarketRow], transfer: Bool = false) -> some View {
        if !rows.isEmpty {
            VStack(alignment: .leading, spacing: 12) {
                Text(title).font(.headline)
                ViewThatFits(in: .horizontal) {
                    priceGrid(rows, transfer: transfer)
                    VStack(alignment: .leading, spacing: 10) {
                        ForEach(rows) { row in
                            Divider()
                            Text(row.name).fontWeight(.semibold)
                            LabeledContent("Mua", value: price(row.buy))
                            if transfer { LabeledContent("Mua CK", value: price(row.transfer)) }
                            LabeledContent("Bán", value: price(row.sell))
                        }
                    }
                }.font(.footnote.monospacedDigit())
            }
            .frame(maxWidth: .infinity, alignment: .leading).padding()
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20))
        }
    }

    private func priceGrid(_ rows: [MarketRow], transfer: Bool) -> some View {
        Grid(horizontalSpacing: 8, verticalSpacing: 10) {
            GridRow {
                Text(transfer ? "Mã" : "Loại").gridColumnAlignment(.leading)
                Text("Mua").frame(maxWidth: .infinity, alignment: .trailing)
                if transfer { Text("Mua CK").frame(maxWidth: .infinity, alignment: .trailing) }
                Text("Bán").frame(maxWidth: .infinity, alignment: .trailing)
            }.font(.caption.bold()).foregroundStyle(.secondary)
            ForEach(rows) { row in
                Divider().gridCellUnsizedAxes(.horizontal)
                GridRow {
                    Text(row.name).fontWeight(.semibold)
                    Text(price(row.buy)).frame(maxWidth: .infinity, alignment: .trailing)
                    if transfer { Text(price(row.transfer)).frame(maxWidth: .infinity, alignment: .trailing) }
                    Text(price(row.sell)).frame(maxWidth: .infinity, alignment: .trailing)
                }
            }
        }.lineLimit(1).minimumScaleFactor(0.85)
    }
}
