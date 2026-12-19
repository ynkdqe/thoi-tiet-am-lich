import Foundation
import XCTest

final class WidgetTests: XCTestCase {
    // 23:30 on Lunar New Year's Eve in Việt Nam.
    private let now = Date(timeIntervalSince1970: 1738081800)
    private let vietnam = TimeZone(secondsFromGMT: 7 * 3600)!
    private let json = """
    {"version":1,"place":"Huế","temp":21.5,"description":"Mưa","updatedAt":1738081800,
     "days":[{"date":"2025-01-28","lunar":"29/12"},{"date":"2025-01-29","lunar":"1/1"}]}
    """

    func testTimelineChangesDateAtLocalMidnightThenMarksWeatherStaleAndExpires() throws {
        let data = try XCTUnwrap(WidgetSnapshot.decode(Data(json.utf8)))
        let entries = data.entries(from: now, timeZone: vietnam)
        XCTAssertEqual(entries.map { $0.date.timeIntervalSince(now) }, [0, 1800, 7200, 88200])
        XCTAssertEqual(entries.map { $0.day?.lunar }, ["29/12", "1/1", "1/1", nil])
        XCTAssertEqual(entries.map { $0.stale }, [false, false, true, true])
        XCTAssertNil(entries.last?.snapshot)
    }

    func testCannotUseYesterdayWhenScheduleRunsOut() throws {
        let data = try XCTUnwrap(WidgetSnapshot.decode(Data(json.utf8)))
        let entries = data.entries(from: now.addingTimeInterval(88200), timeZone: vietnam)
        XCTAssertEqual(entries.count, 1)
        XCTAssertNil(entries.first?.snapshot)
    }

    func testUnknownVersionCorruptDataAndMissingLabelCannotBeDisplayed() {
        for broken in ["{", json.replacingOccurrences(of: "version\":1", with: "version\":2"),
                       json.replacingOccurrences(of: "29/12", with: "")] {
            XCTAssertNil(WidgetSnapshot.decode(Data(broken.utf8)))
        }
    }

    func testSpringTransitionExpiresAtLocalMidnightAfter23Hours() throws {
        let start = Date(timeIntervalSince1970: 1741494600) // March 8, 23:30 EST
        let local = try XCTUnwrap(TimeZone(identifier: "America/New_York"))
        let example = json.replacingOccurrences(of: "2025-01-28", with: "2025-03-08")
            .replacingOccurrences(of: "2025-01-29", with: "2025-03-09")
            .replacingOccurrences(of: "1738081800", with: "1741494600")
        let data = try XCTUnwrap(WidgetSnapshot.decode(Data(example.utf8)))
        let entries = data.entries(from: start, timeZone: local)
        XCTAssertEqual(entries.map { $0.date.timeIntervalSince(start) }, [0, 1800, 7200, 84600])
    }

    func testBadDateOrMissingWeatherDoesNotShowPartialSnapshot() {
        for bad in [json.replacingOccurrences(of: "2025-01-29", with: "2025-02-30"),
                    json.replacingOccurrences(of: "2025-01-29", with: "2025-01-28"),
                    json.replacingOccurrences(of: "Mưa", with: "")] {
            XCTAssertNil(WidgetSnapshot.decode(Data(bad.utf8)))
        }
    }

    func testReplacementDiscardsOldPlaceAndPrivateFields() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: file) }
        let original = WeatherFile(url: file)
        let reopened = WeatherFile(url: file)
        XCTAssertNil(original.read())
        try original.write(json)
        XCTAssertEqual(reopened.read(), json)
        let replacement = json.replacingOccurrences(of: "Huế", with: "Hà Nội")
            .replacingOccurrences(of: "{\"version\"", with: "{\"latitude\":42,\"version\"")
        try original.replaceWidget(with: replacement)
        XCTAssertEqual(reopened.snapshot()?.place, "Hà Nội")
        XCTAssertFalse(try XCTUnwrap(reopened.read()).contains("latitude"))
        try original.replaceWidget(with: "")
        XCTAssertNil(reopened.snapshot())
    }
}
