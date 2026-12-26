import Foundation
import Security

struct Account: Codable {
    enum Environment: String, Codable, CaseIterable {
        case production = "Production"
        case dev = "Dev"

        var server: String { self == .production ? "https://admin.gggnda.tech/" : "https://api-dev.anhnd.me/" }
    }

    let environment: Environment
    let tenant: String
    let username: String
    let key: String
    // Older Keychain profiles store only the environment.
    var endpoint: String? = nil
    var baseURL: String? { Self.normalizeEndpoint(endpoint ?? environment.server) }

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
    private static var query: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: Bundle.main.bundleIdentifier! + ".nda",
         kSecAttrAccount as String: "ggg"]
    }

    static func read() throws -> Account? {
        var filter = query
        filter[kSecReturnData as String] = true
        var item: CFTypeRef?
        let status = SecItemCopyMatching(filter as CFDictionary, &item)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = item as? Data else { throw CocoaError(.fileReadNoPermission) }
        return try JSONDecoder().decode(Account.self, from: data)
    }

    static func save(_ account: Account?) throws {
        let status: OSStatus
        if let account {
            guard account.valid else { throw URLError(.badURL) }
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

final class RateParser: NSObject, XMLParserDelegate {
    private var stamp = ""
    private var readingDate = false
    private var rows: [MarketRow] = []
    private var root: String?

    static func parse(_ data: Data) -> MarketTable? {
        guard let text = String(data: data, encoding: .utf8),
              !text.localizedCaseInsensitiveContains("<!DOCTYPE") else { return nil }
        let reader = RateParser()
        let parser = XMLParser(data: data)
        parser.shouldResolveExternalEntities = false
        parser.delegate = reader
        let date = DateFormatter()
        date.locale = Locale(identifier: "en_US_POSIX")
        date.timeZone = BoardDay.vietnam
        date.dateFormat = "M/d/yyyy h:mm:ss a"
        guard parser.parse(), reader.root == "ExrateList", !reader.rows.isEmpty,
              let updated = date.date(from: reader.stamp.trimmingCharacters(in: .whitespacesAndNewlines)) else { return nil }
        return MarketTable(updated: BoardDay.key(updated, zone: BoardDay.vietnam, pattern: "HH:mm · dd/MM/yyyy"),
                           quotes: reader.rows.sorted { $0.name == "USD" && $1.name != "USD" })
    }

    func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?,
                qualifiedName qName: String?, attributes fields: [String: String]) {
        if root == nil { root = elementName }
        readingDate = elementName == "DateTime"
        guard elementName == "Exrate", let code = fields["CurrencyCode"],
              code.range(of: "^[A-Z]{3}$", options: .regularExpression) != nil,
              !rows.contains(where: { $0.name == code }) else { return }
        func rate(_ key: String) -> Double? {
            guard let raw = fields[key], let value = Double(raw.replacingOccurrences(of: ",", with: "")),
                  value.isFinite, value > 0 else { return nil }
            return value
        }
        let row = MarketRow(name: code, buy: rate("Buy"), sell: rate("Sell"), transfer: rate("Transfer"))
        if row.buy != nil || row.transfer != nil || row.sell != nil { rows.append(row) }
    }

    func parser(_ parser: XMLParser, foundCharacters string: String) {
        if readingDate { stamp += string }
    }

    func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
        readingDate = false
    }
}
