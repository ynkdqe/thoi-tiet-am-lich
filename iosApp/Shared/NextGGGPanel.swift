import Foundation
import WidgetKit
import AppIntents

@available(iOS 17.0, *)
struct NextGGGPanel: AppIntent {
    static var title: LocalizedStringResource = "Chuyển thẻ GGG"
    static var isDiscoverable: Bool = false

    func perform() async throws -> some IntentResult {
        let now = Date()
        BoardStorage.select(BoardStorage.rotation.page(at: now).next, at: now)
        WidgetCenter.shared.reloadTimelines(ofKind: "GGG")
        return .result()
    }
}
