import XCTest

final class NavigationTests: XCTestCase {
    func testCalendarWithoutLocationOrNetwork() {
        let app = XCUIApplication()
        app.launch()
        let elements = app.descendants(matching: .any)
        let calendar = elements.matching(NSPredicate(format: "label == %@", "Âm lịch")).firstMatch
        XCTAssertTrue(calendar.waitForExistence(timeout: 20))
        calendar.tap()
        let today = elements.matching(NSPredicate(format: "label == %@", "Hôm nay")).firstMatch
        XCTAssertTrue(today.waitForExistence(timeout: 10))
    }

    func testMarketsAndGGGSettings() {
        let app = XCUIApplication()
        app.launch()
        let markets = app.tabBars.buttons["Tỉ giá & vàng"]
        XCTAssertTrue(markets.waitForExistence(timeout: 20))
        markets.tap()
        XCTAssertTrue(app.segmentedControls.buttons["Giá vàng"].waitForExistence(timeout: 5))
        app.segmentedControls.buttons["Giá vàng"].tap()
        XCTAssertTrue(app.staticTexts["Vang.today"].waitForExistence(timeout: 5))
        app.tabBars.buttons["GWeather"].tap()
        XCTAssertTrue(app.buttons["gggReorder"].waitForExistence(timeout: 5))
        // SwiftUI Form creates rows lazily. Reveal each row in order on smaller phones.
        func reveal(_ row: XCUIElement) {
            for _ in 0..<10 {
                if row.exists && row.isHittable { return }
                let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.72))
                let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.47))
                start.press(forDuration: 0.1, thenDragTo: end, withVelocity: .slow, thenHoldForDuration: 0.15)
            }
            XCTAssertTrue(row.exists && row.isHittable, "Missing settings row: \(row)")
        }
        reveal(app.buttons["Cấu hình TomTom"])
        reveal(app.textFields["ndaEndpoint"])
        reveal(app.textFields["ndaTenant"])
        reveal(app.secureTextFields["ndaKey"])
        let save = app.buttons["Lưu và đồng bộ"]
        if !save.exists { app.swipeUp() }
        XCTAssertTrue(save.waitForExistence(timeout: 5))
        XCTAssertFalse(save.isEnabled)
    }
}
