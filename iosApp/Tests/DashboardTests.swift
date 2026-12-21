import XCTest
import Foundation

final class DashboardTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1738081800)

    func testSmallRotationIncludesAllSixPages() {
        let rotation = SmallRotation(page: .calendar, start: now)
        let sequence = (0...6).map { step in
            rotation.current(at: now.addingTimeInterval(Double(step * 300)), interval: 300)
        }
        XCTAssertEqual(sequence, [.calendar, .weather, .gold, .rates, .attendance, .tickets, .calendar])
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
        XCTAssertEqual(rotation.page(at: now.addingTimeInterval(7200), pages: pages, interval: 1800).panel, .gold)
        XCTAssertEqual(rotation.page(at: midnight, pages: pages, interval: 0).panel, .gold)
    }

    func testHiddenSlidesAndTicketOrder() {
        var board = Dashboard()
        board.configured = true
        board.tickets = PendingTasks(openCount: 8, ticketId: "#1", title: "Một",
            more: (2...6).map { TicketItem(ticketId: "#\($0)", title: "Việc \($0)") })
        var options = SlideOptions()
        options.hidden = [.rates, .attendance]
        XCTAssertEqual(options.pages(board).map(\.panel), [.gold, .tickets, .tickets, .tickets])
        XCTAssertEqual(board.summary.tickets?.rows.count, 3)
        XCTAssertEqual(board.line(.tickets, at: now, ticket: 1).text, "Việc 2")
        XCTAssertEqual(board.line(.tickets, at: now, ticket: 1).badge, "#2")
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
