import SwiftUI

@MainActor
final class UpdateCheck: ObservableObject {
    @Published var available: String?
    @Published private(set) var checking = false
    @Published private(set) var message = ""
    private var checked = false
    private let repo = "ynkdqe/thoi-tiet-am-lich"
    var releases: URL { URL(string: "https://github.com/\(repo)/releases/latest")! }

    func check(manual: Bool = false) async {
        guard !checking, manual || !checked else { return }
        checking = true
        defer { checking = false }
        message = ""
        let url = URL(string: "https://api.github.com/repos/\(repo)/releases/latest")!
        do {
            var request = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 15)
            request.setValue("GWeather-iOS", forHTTPHeaderField: "User-Agent")
            let (data, response) = try await URLSession.shared.data(for: request)
            guard (response as? HTTPURLResponse)?.statusCode == 200,
                  let version = try JSONDecoder().decode(PublishedVersion.self, from: data).ios,
                  let installed = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String
            else { throw URLError(.badServerResponse) }
            checked = true
            if PublishedVersion.newer(version, than: installed) {
                available = version
            } else if manual {
                message = "Bạn đang dùng bản mới nhất (\(installed))."
            }
        } catch {
            if manual { message = "Không kiểm tra được phiên bản. Vui lòng thử lại." }
        }
    }
}
