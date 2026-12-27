import Foundation
import Security

// The only data exchanged between the two independent Sideloadly containers.
struct WidgetWork: Codable {
    let version: Int
    let options: SlideOptions
    let route: RouteState?
    let configured: Bool
    let attendance: Punches?
    let workDay: String?
    let tickets: PendingTasks?
    let saved: [Panel: Date]
    let failures: [Panel: Int]

    init(_ board: Dashboard, options: SlideOptions) {
        version = 1
        self.options = options
        route = board.route
        configured = board.configured
        attendance = board.configured ? board.attendance : nil
        workDay = board.configured ? board.workDay : nil
        tickets = board.configured ? board.summary.tickets : nil
        saved = board.configured ? board.saved.filter { $0.key.personal } : [:]
        failures = board.configured ? board.failures.filter { $0.key.personal } : [:]
    }
}

extension Dashboard {
    func mergingWork(_ work: WidgetWork?) -> Dashboard {
        var result = self
        result.clearWork(configured: false)
        result.route = work?.version == 1 ? work?.route : nil
        guard let work, work.version == 1, work.configured else { return result }
        result.configured = true
        result.attendance = work.attendance
        result.workDay = work.workDay
        result.tickets = work.tickets
        for panel in Panel.allCases where panel.personal {
            result.saved[panel] = work.saved[panel]
            result.failures[panel] = work.failures[panel]
        }
        return result
    }
}

#if GGG_SIDELOAD
enum WorkBridge {
    // Signing may change the App ID prefix. Discover it from a temporary,
    // empty item in this target's private group, never from the NDA account.
    private static let query: [String: Any]? = {
        let probe: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: "ggg.prefix",
            kSecAttrAccount as String: UUID().uuidString,
            kSecValueData as String: Data(),
            kSecReturnAttributes as String: true
        ]
        var result: CFTypeRef?
        guard SecItemAdd(probe as CFDictionary, &result) == errSecSuccess else { return nil }
        defer {
            var key = probe
            key.removeValue(forKey: kSecReturnAttributes as String)
            key.removeValue(forKey: kSecValueData as String)
            SecItemDelete(key as CFDictionary)
        }
        guard let attrs = result as? [String: Any],
              let group = attrs[kSecAttrAccessGroup as String] as? String,
              let prefix = group.split(separator: ".").first else { return nil }
        return [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrAccessGroup as String: String(prefix) + ".com.gggnet.gweather.summary",
            kSecAttrService as String: "ggg.widget",
            kSecAttrAccount as String: "work-v1"
        ]
    }()

    #if GGG_STANDALONE_WIDGET
    static func read() -> WidgetWork? {
        guard var filter = query else { return nil }
        filter[kSecReturnData as String] = true
        var item: CFTypeRef?
        guard SecItemCopyMatching(filter as CFDictionary, &item) == errSecSuccess,
              let data = item as? Data,
              let work = try? JSONDecoder().decode(WidgetWork.self, from: data),
              work.version == 1, !work.options.visible.isEmpty,
              SlideOptions.seconds.contains(work.options.secondsPerPage),
              Set(work.options.order).count == work.options.order.count else { return nil }
        return work
    }
    #else
    static func remove() {
        if let query { SecItemDelete(query as CFDictionary) }
    }

    @discardableResult
    static func publish(_ board: Dashboard, options: SlideOptions) -> Bool {
        guard let query, let data = try? JSONEncoder().encode(WidgetWork(board, options: options)) else {
            remove()
            return false
        }
        let values: [String: Any] = [
            kSecValueData as String: data,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        ]
        var status = SecItemUpdate(query as CFDictionary, values as CFDictionary)
        if status == errSecItemNotFound {
            status = SecItemAdd(query.merging(values) { _, new in new } as CFDictionary, nil)
        }
        if status != errSecSuccess { remove() }
        return status == errSecSuccess
    }
    #endif
}
#endif
