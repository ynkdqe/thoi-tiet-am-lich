import Foundation

struct PublishedVersion: Decodable {
    struct Asset: Decodable { let name: String }
    let assets: [Asset]
    let draft: Bool
    let prerelease: Bool

    // Android-only releases retain both IPAs. The release tag may refer to Android.
    var ios: String? {
        guard !draft, !prerelease else { return nil }
        let names = Set(assets.map(\.name))
        let versions = names.compactMap { name -> String? in
            guard name.hasPrefix("GWeather_V"), name.hasSuffix(".ipa") else { return nil }
            let version = String(name.dropFirst("GWeather_V".count).dropLast(4))
            guard Self.components(version) != nil, names.contains("GWeather_V\(version)-Lite.ipa") else { return nil }
            return version
        }
        return versions.count == 1 ? versions.first : nil
    }

    private static func components(_ text: String) -> [Int]? {
        guard text.range(of: #"^[0-9]+\.[0-9]+(?:\.[0-9]+)?$"#, options: .regularExpression) != nil else { return nil }
        let parts = text.split(separator: ".")
        let numbers = parts.compactMap { Int($0) }
        guard numbers.count == parts.count else { return nil }
        return numbers.count == 2 ? numbers + [0] : numbers
    }

    static func newer(_ remote: String, than installed: String) -> Bool {
        guard let lhs = components(remote), let rhs = components(installed) else { return false }
        return rhs.lexicographicallyPrecedes(lhs)
    }
}
