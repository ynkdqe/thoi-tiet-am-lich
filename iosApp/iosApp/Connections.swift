import Foundation
import Security

struct Account: Codable {
    enum Environment: String, Codable, CaseIterable {
        case production = "Production"
        case dev = "Dev"

        var server: String { self == .production ? "https://api.gggnda.tech/" : "https://api-dev.anhnd.me/" }
    }

    let environment: Environment
    let tenant: String
    let username: String
    let key: String
    // Older Keychain profiles store only the environment.
    var endpoint: String? = nil
    var baseURL: String? {
        let normalized = Self.normalizeEndpoint(endpoint ?? environment.server)
        if environment == .production && normalized == "https://admin.gggnda.tech/" {
            return environment.server
        }
        return normalized
    }

    static func normalizeEndpoint(_ input: String) -> String? {
        let text = input.trimmingCharacters(in: .whitespacesAndNewlines)
        let address = text.lowercased().hasPrefix("https://") ? String(text.dropFirst(8)) : text
        let pattern = #"^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}(?::[0-9]{1,5})?(?:/[a-z0-9_-][a-z0-9._~-]*)*/?$"#
        guard address.range(of: pattern, options: [.regularExpression, .caseInsensitive]) != nil,
              var url = URLComponents(string: "https://" + address), let host = url.host,
              (1...65535).contains(url.port ?? 443) else { return nil }
        url.host = host.lowercased()
        if url.port == 443 { url.port = nil }
        if !url.path.hasSuffix("/") { url.path += "/" }
        return url.string
    }

    var valid: Bool {
        baseURL != nil && !tenant.isEmpty && !username.isEmpty && (32...512).contains(key.utf8.count)
            && key.utf8.allSatisfy { (32...126).contains($0) }
            && key == key.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    func request(_ panel: Panel, day: String) throws -> URLRequest {
        guard valid, panel.personal, let baseURL, var url = URLComponents(string: baseURL)
        else { throw URLError(.badURL) }
        url.path += panel == .attendance ? "api/widgets/attendance" : "api/widgets/tickets/pending"
        var items = [URLQueryItem(name: "tenant", value: tenant), URLQueryItem(name: "username", value: username)]
        if panel == .attendance {
            items.append(URLQueryItem(name: "date", value: day))
        } else {
            items += [URLQueryItem(name: "skipCount", value: "0"), URLQueryItem(name: "maxResultCount", value: "20")]
        }
        url.queryItems = items
        url.percentEncodedQuery = url.percentEncodedQuery?.replacingOccurrences(of: "+", with: "%2B")
        guard let endpoint = url.url else { throw URLError(.badURL) }
        var request = URLRequest(url: endpoint)
        request.setValue(key, forHTTPHeaderField: "X-Api-Key")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        return request
    }
}

enum AccountStore {
    static func read() throws -> Account? { try PrivateProfile<Account>(suffix: ".nda").read() }
    static func save(_ account: Account?) throws {
        if let account, !account.valid { throw URLError(.badURL) }
        try PrivateProfile<Account>(suffix: ".nda").save(account)
    }
}

struct PrivateProfile<Value: Codable> {
    let suffix: String
    private var query: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: Bundle.main.bundleIdentifier! + suffix,
         kSecAttrAccount as String: "ggg"]
    }

    func read() throws -> Value? {
        var filter = query
        filter[kSecReturnData as String] = true
        var item: CFTypeRef?
        let status = SecItemCopyMatching(filter as CFDictionary, &item)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = item as? Data else { throw CocoaError(.fileReadNoPermission) }
        return try JSONDecoder().decode(Value.self, from: data)
    }

    func save(_ account: Value?) throws {
        let status: OSStatus
        if let account {
            let fields: [String: Any] = [
                kSecValueData as String: try JSONEncoder().encode(account),
                kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
            ]
            let result = SecItemUpdate(query as CFDictionary, fields as CFDictionary)
            status = result == errSecItemNotFound
                ? SecItemAdd(query.merging(fields) { _, new in new } as CFDictionary, nil) : result
        } else {
            status = SecItemDelete(query as CFDictionary)
            if status == errSecItemNotFound { return }
        }
        guard status == errSecSuccess else { throw CocoaError(.fileWriteNoPermission) }
    }
}

final class NoRedirect: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse, newRequest request: URLRequest,
                    completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}
