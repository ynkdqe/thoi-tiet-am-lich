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
}
