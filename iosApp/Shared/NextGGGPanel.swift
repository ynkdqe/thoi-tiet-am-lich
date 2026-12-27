#if !GGG_SIDELOAD || GGG_STANDALONE_WIDGET
import Foundation
import WidgetKit
import AppIntents

@available(iOS 17.0, *)
struct NextGGGPanel: AppIntent {
    static var title: LocalizedStringResource = "Chuyển thẻ GWeather"
    static var isDiscoverable: Bool = false

    func perform() async throws -> some IntentResult {
        let now = Date()
        let options = BoardStorage.settings
        let pages = options.pages(BoardStorage.widgetBoard())
        let next = BoardStorage.rotation.page(at: now, pages: pages, interval: options.widgetInterval, advance: 1)
        BoardStorage.select(next, at: now)
        WidgetCenter.shared.reloadTimelines(ofKind: "GWeather")
        return .result()
    }
}

@available(iOS 17.0, *)
struct NextSmallPage: AppIntent {
    static var title: LocalizedStringResource = "Chuyển trang GWeather 2"
    static var isDiscoverable: Bool = false

    func perform() async throws -> some IntentResult {
        let now = Date()
        let page = BoardStorage.smallRotation.current(at: now, interval: BoardStorage.settings.widgetInterval, advance: 1, hasRoute: BoardStorage.widgetBoard().route != nil)
        BoardStorage.smallRotation = SmallRotation(page: page, start: now)
        WidgetCenter.shared.reloadTimelines(ofKind: "GWeather2")
        return .result()
    }
}
#endif
