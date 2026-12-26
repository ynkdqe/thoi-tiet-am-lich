import Foundation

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
