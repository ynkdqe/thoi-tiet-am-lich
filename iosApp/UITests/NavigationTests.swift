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
        if !app.secureTextFields["ndaKey"].isHittable { app.swipeUp() }
        XCTAssertTrue(app.textFields["ndaEndpoint"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.textFields["ndaTenant"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.secureTextFields["ndaKey"].exists)
        XCTAssertFalse(app.buttons["Lưu và đồng bộ"].isEnabled)
    }
}
