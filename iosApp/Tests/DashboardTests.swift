import XCTest
import Foundation

final class DashboardTests: XCTestCase {
    func testUpdateUsesIpaVersionIndependentlyOfAndroid() throws {
        let json = #"{"tag_name":"v3.0.0","draft":false,"prerelease":false,"assets":[{"name":"GWeather_V3.0.0.apk"},{"name":"GWeather_V1.2.10.ipa"},{"name":"GWeather_V1.2.10-Lite.ipa"}]}"#
        let release = try JSONDecoder().decode(PublishedVersion.self, from: Data(json.utf8))
        let version = try XCTUnwrap(release.ios)
        XCTAssertEqual(version, "1.2.10")
        XCTAssertTrue(PublishedVersion.newer(version, than: "1.2.9"))
        XCTAssertFalse(PublishedVersion.newer(version, than: "1.2.10"))
        XCTAssertFalse(PublishedVersion.newer("1.1.0", than: "1.1"))
        XCTAssertNil(PublishedVersion(assets: release.assets, draft: false, prerelease: true).ios)
        XCTAssertNil(PublishedVersion(assets: [release.assets[0]], draft: false, prerelease: false).ios)
    }

    private let now = Date(timeIntervalSince1970: 1738081800)

    func testRouteSummaryWithoutWorkAccount() throws {
        var board = Dashboard()
        let options = SlideOptions()
        XCTAssertFalse(options.pages(board).contains { $0.panel == .commute })
        XCTAssertFalse(SmallPage.pages(false).contains(.commute))
        let stamp = Int64(now.timeIntervalSince1970)
        board.route = RouteState(summary: .init(title: "Đi làm", duration: "20 phút",
            distance: "8 km", arrival: "08:20", delay: "+3 phút", stamp: stamp, validUntil: stamp + 1800))
        let data = try JSONEncoder().encode(WidgetWork(board, options: options))
        let widget = Dashboard().mergingWork(try JSONDecoder().decode(WidgetWork.self, from: data))
        XCTAssertFalse(widget.configured)
        XCTAssertTrue(options.pages(widget).contains { $0.panel == .commute })
        XCTAssertTrue(SmallPage.pages(widget.route != nil).contains(.commute))
        let route = try XCTUnwrap(widget.route)
        XCTAssertEqual(route.line(at: now).badge, "20 phút")
        let expired = route.line(at: now.addingTimeInterval(1800))
        XCTAssertTrue(expired.stale)
        XCTAssertFalse(expired.text.contains("08:20"))
        XCTAssertNil(widget.mergingWork(nil).route)
    }

    func testStandaloneSlidesAndPrivateSummary() throws {
        var board = Dashboard()
        board.configured = true
        board.workDay = "2025-01-28"
        board.attendance = Punches(checkIn: "08:05", checkOut: nil, status: "Đúng giờ", late: false, detail: nil)
        board.tickets = PendingTasks(openCount: 4, ticketId: "#1", title: "Một",
            more: (2...4).map { TicketItem(ticketId: "#\($0)", title: nil) })
        board.saved = [.attendance: now, .tickets: now, .gold: now]
        let data = try JSONEncoder().encode(WidgetWork(board, options: SlideOptions()))
        let summary = try JSONDecoder().decode(WidgetWork.self, from: data)
        XCTAssertNil(summary.saved[.gold])
        var local = Dashboard()
        local.saved[.gold] = now.addingTimeInterval(-60)
        let widget = local.mergingWork(summary)
        XCTAssertEqual(widget.saved[.gold], local.saved[.gold])
        XCTAssertEqual(widget.attendance?.checkIn, "08:05")
        XCTAssertEqual(widget.tickets?.openCount, 4)
        XCTAssertEqual(widget.tickets?.rows.count, 3)
        XCTAssertEqual(summary.options.pages(widget).map(\.panel),
                       [.gold, .rates, .air, .fuel, .attendance, .tickets, .tickets, .tickets])
        let disconnected = widget.mergingWork(nil)
        XCTAssertNil(disconnected.attendance)
        XCTAssertNil(disconnected.tickets)
        XCTAssertEqual(SlideOptions().pages(disconnected).count, 6)
        board.fail(.tickets, code: 403)
        let denied = widget.mergingWork(WidgetWork(board, options: SlideOptions()))
        XCTAssertNil(denied.attendance)
        XCTAssertNil(denied.tickets)
        XCTAssertEqual(denied.failures[.attendance], 403)
    }

    func testSecondsPreviewAndBoundedWidgetTimeline() throws {
        XCTAssertEqual(SlideOptions().secondsPerPage, 5)
        XCTAssertEqual(SlideOptions.seconds, [0, 5, 10, 15, 30])
        for seconds in SlideOptions.seconds {
            var options = SlideOptions()
            options.secondsPerPage = seconds
            let data = try JSONEncoder().encode(options)
            let restored = try JSONDecoder().decode(SlideOptions.self, from: data)
            XCTAssertEqual(restored.secondsPerPage, seconds)
            XCTAssertEqual(restored.widgetInterval, seconds == 0 ? 0 : 300)
        }
    }

    func testSmallRotationIncludesAllEightPages() {
        let rotation = SmallRotation(page: .calendar, start: now)
        let sequence = (0...8).map { step in
            rotation.current(at: now.addingTimeInterval(Double(step * 300)), interval: 300)
        }
        XCTAssertEqual(sequence, [.calendar, .weather, .air, .gold, .rates, .fuel, .attendance, .tickets, .calendar])
        XCTAssertEqual(rotation.current(at: now.addingTimeInterval(300), interval: 0), .calendar)
        XCTAssertEqual(rotation.current(at: now, interval: 0, advance: 1), .weather)
    }

    func testWorkDayExpiresAtVietnamMidnight() {
        var board = Dashboard()
        board.configured = true
        board.workDay = "2025-01-28"
        board.attendance = Punches(checkIn: "08:05", checkOut: nil, status: "Đúng giờ", late: false, detail: nil)
        XCTAssertEqual(board.line(.attendance, at: now).text, "Vào: 08:05  |  Ra: --:--")
        let midnight = BoardDay.midnight(after: now, zone: BoardDay.vietnam)
        XCTAssertEqual(midnight.timeIntervalSince(now), 1800)
        XCTAssertEqual(board.line(.attendance, at: midnight).text, "Chưa có dữ liệu chấm công")
        let rotation = Rotation(panel: .gold, start: now)
        let pages = SlideOptions().pages(board)
        XCTAssertEqual(rotation.page(at: midnight, pages: pages, interval: 1800).panel, .rates)
        XCTAssertEqual(rotation.page(at: now.addingTimeInterval(10800), pages: pages, interval: 1800).panel, .gold)
        XCTAssertEqual(rotation.page(at: midnight, pages: pages, interval: 0).panel, .gold)
    }

    func testHiddenSlidesAndTicketOrder() {
        var board = Dashboard()
        board.configured = true
        board.tickets = PendingTasks(openCount: 8, ticketId: "#1", title: "Một",
            more: (2...6).map { TicketItem(ticketId: "#\($0)", title: "Việc \($0)") })
        var options = SlideOptions()
        options.hidden = [.rates, .attendance, .air, .fuel]
        XCTAssertEqual(options.pages(board).map(\.panel), [.gold, .tickets, .tickets, .tickets])
        XCTAssertEqual(board.summary.tickets?.rows.count, 3)
        XCTAssertEqual(board.line(.tickets, at: now, ticket: 1).text, "Việc 2")
        XCTAssertEqual(board.line(.tickets, at: now, ticket: 1).badge, "#2")
    }

    func testPublicRequestsExcludeAccountsAndRequireLocationForAir() {
        XCTAssertNil(Panel.air.publicURL(location: nil))
        XCTAssertNil(Panel.air.publicURL(location: ""))
        for panel in [Panel.attendance, .tickets] {
            XCTAssertNil(panel.publicURL(location: nil))
        }
        for panel in [Panel.gold, .fuel, .rates] {
            XCTAssertEqual(panel.publicURL(location: nil)?.scheme, "https")
        }
    }

    func testPublicFeedsAndOldPreferences() throws {
        var options = SlideOptions()
        options.order = [.tickets, .gold, .rates, .attendance]
        options.hidden = [.rates]
        options.addMissingPanels()
        XCTAssertEqual(options.visible, [.tickets, .gold, .attendance, .air, .fuel, .commute])
        var board = Dashboard()
        board.air = AirReading(aqi: 82, pm25: nil, band: 1, label: "Trung bình", advice: "Nếu nhạy cảm, chú ý khi vận động")
        board.fuel = FuelSheet(date: "2026-12-24", rows: [.init(label: "E5 RON 92-II", region1: 17900, region2: nil)])
        board.saved = [.air: now, .fuel: now]
        let restored = try JSONDecoder().decode(Dashboard.self, from: JSONEncoder().encode(board.summary))
        XCTAssertEqual(restored.line(.air, at: now).badge, "US AQI 82")
        XCTAssertEqual(restored.fuel?.rows.first?.amount(2), "—")
        XCTAssertEqual(restored.line(.air, at: now).second, board.air?.advice)
        XCTAssertNil(restored.line(.air, at: now.addingTimeInterval(3600)).second)
        XCTAssertTrue(restored.line(.air, at: now.addingTimeInterval(3600)).stale)
        XCTAssertFalse(restored.line(.fuel, at: now.addingTimeInterval(3600)).stale)
        XCTAssertTrue(restored.line(.fuel, at: now.addingTimeInterval(14400)).stale)
    }

    func testHolidayAndMissingPunches() {
        let empty = Punches(checkIn: nil, checkOut: nil, status: "", late: false, detail: nil)
        XCTAssertEqual(empty.subtitle, "Chưa có dữ liệu chấm công")
        let off = Punches(checkIn: nil, checkOut: nil, status: "Ngày nghỉ", late: false, detail: "Quốc khánh")
        XCTAssertEqual(off.subtitle, "Quốc khánh")
    }

    func testOfflineAndRevocation() {
        var board = Dashboard()
        board.configured = true
        board.tickets = PendingTasks(openCount: 8, ticketId: "#1", title: "Thử nghiệm")
        board.saved[.tickets] = now
        XCTAssertFalse(board.line(.tickets, at: now).stale)
        board.fail(.tickets, code: 503)
        XCTAssertTrue(board.line(.tickets, at: now).stale)
        XCTAssertEqual(board.tickets?.openCount, 8)
        board.fail(.attendance, code: 401)
        XCTAssertNil(board.tickets)
        XCTAssertNil(board.saved[.tickets])
        XCTAssertEqual(board.line(.tickets, at: now).text, "Kiểm tra quyền truy cập")
        board.clearWork(configured: false)
        XCTAssertTrue(board.failures.isEmpty)
        XCTAssertTrue(board.line(.attendance, at: now).text.contains("Cấu hình"))
    }

    func testRatesAndConversion() throws {
        let xml = """
        <ExrateList><DateTime>12/21/2026 8:30:00 AM</DateTime>
        <Exrate CurrencyCode="USD" Buy="25,000" Transfer="25,100" Sell="25,500"/>
        <Exrate CurrencyCode="ERR" Buy="-1" Sell="-"/></ExrateList>
        """
        let table = try XCTUnwrap(RateParser.parse(Data(xml.utf8)))
        XCTAssertEqual(table.quotes.count, 1)
        let usd = try XCTUnwrap(table.row("USD"))
        XCTAssertEqual(usd.convert("1,5", toVND: true, byTransfer: true), price(37650))
        XCTAssertEqual(usd.convert("25500", toVND: false, byTransfer: false), "1")
        XCTAssertEqual(usd.convert("-1", toVND: true, byTransfer: false), "—")
        XCTAssertNil(RateParser.parse(Data(("<!DOCTYPE x>" + xml).utf8)))
    }

    func testWidgetSummaryLimitsRowsAndRejectsUnknownVersion() throws {
        var board = Dashboard()
        board.rates = MarketTable(updated: "12:00", quotes: ["USD", "EUR", "JPY"].map {
            MarketRow(name: $0, buy: 1, sell: 2, transfer: 1)
        })
        board.saved[.rates] = now
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: file) }
        try JSONEncoder().encode(board.summary).write(to: file)
        XCTAssertEqual(Dashboard.load(file).rates?.quotes.count, 2)
        XCTAssertTrue(board.line(.rates, at: now.addingTimeInterval(3600)).stale)
        board.version = 99
        try JSONEncoder().encode(board).write(to: file)
        XCTAssertNil(Dashboard.load(file).rates)
    }

    func testLegacyProductionAndCustomServer() throws {
        let json = #"{"environment":"Production","tenant":"Test","username":"demo","key":"\#(UUID().uuidString)"}"#
        var account = try JSONDecoder().decode(Account.self, from: Data(json.utf8))
        XCTAssertEqual(account.baseURL, "https://api.gggnda.tech/")
        XCTAssertEqual(try account.request(.tickets, day: "2026-12-21").url?.host, "api.gggnda.tech")
        account.endpoint = "https://admin.gggnda.tech/"
        XCTAssertEqual(account.baseURL, Account.Environment.production.server)
        account.endpoint = " NDA.example.org:8443/Team "
        let saved = try JSONDecoder().decode(Account.self, from: JSONEncoder().encode(account))
        XCTAssertEqual(saved.baseURL, "https://nda.example.org:8443/Team/")
        for panel in [Panel.attendance, .tickets] {
            let url = try XCTUnwrap(saved.request(panel, day: "2026-12-21").url)
            XCTAssertEqual(url.host, "nda.example.org")
            XCTAssertEqual(url.port, 8443)
            XCTAssertEqual(url.path, panel == .attendance ? "/Team/api/widgets/attendance" : "/Team/api/widgets/tickets/pending")
        }
        for value in ["", "http://nda.example", "user@nda.example", "nda.example?key=123",
                      "nda.example#part", "nda.example:99999", "nda.example/../a", "nda.example//api"] {
            account.endpoint = value
            XCTAssertThrowsError(try account.request(.attendance, day: "2026-12-21"))
        }
    }

    func testRequestEncodingAndKeyIsolation() throws {
        let account = Account(environment: .dev, tenant: "Test Group", username: "demo+1", key: UUID().uuidString)
        for panel in [Panel.attendance, .tickets] {
            let request = try account.request(panel, day: "2026-12-21")
            let url = try XCTUnwrap(request.url)
            XCTAssertEqual(url.scheme, "https")
            XCTAssertEqual(url.host, "api-dev.anhnd.me")
            XCTAssertTrue(url.absoluteString.contains("tenant=Test%20Group&username=demo%2B1"))
            XCTAssertFalse(url.absoluteString.contains(account.key))
            XCTAssertTrue(request.value(forHTTPHeaderField: "X-Api-Key") == account.key)
            XCTAssertNil(request.value(forHTTPHeaderField: "Authorization"))
            XCTAssertTrue(url.absoluteString.contains(panel == .attendance ? "date=2026-12-21" : "skipCount=0&maxResultCount=20"))
        }
    }
}
