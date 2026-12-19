import Foundation
import XCTest

final class LocationTests: XCTestCase {
    func testPermissionChangeAloneCannotStartLocation() {
        var request = LocationRequest()
        XCTAssertEqual(request.authorizationChanged(.granted), .none)
        XCTAssertEqual(request.authorizationChanged(.notDetermined), .none)
    }

    func testDenialEndsRequestAndLaterTapCanRetry() {
        var request = LocationRequest()
        XCTAssertEqual(request.start(.notDetermined), .ask)
        XCTAssertEqual(request.authorizationChanged(.notDetermined), .none)
        XCTAssertEqual(request.authorizationChanged(.denied), .fail)
        XCTAssertEqual(request.authorizationChanged(.granted), .none)
        XCTAssertEqual(request.start(.denied), .fail)
        XCTAssertEqual(request.start(.granted), .locate)
        XCTAssertEqual(request.authorizationChanged(.granted), .none)
    }

    func testAuthorizationRunsOnceAndRevocationStopsPendingRequest() {
        var request = LocationRequest()
        XCTAssertEqual(request.start(.notDetermined), .ask)
        XCTAssertEqual(request.authorizationChanged(.granted), .locate)
        XCTAssertEqual(request.authorizationChanged(.granted), .none)
        XCTAssertEqual(request.authorizationChanged(.denied), .fail)
    }
}
