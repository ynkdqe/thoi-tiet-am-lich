import Foundation

extension Panel {
    func publicURL(location: String?) -> URL? {
        switch self {
        case .air:
            guard let parts = location?.split(separator: ","), parts.count == 2 else { return nil }
            return URL(string: "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=\(parts[0])&longitude=\(parts[1])&current=us_aqi,pm2_5")
        case .fuel: return URL(string: "https://vietfuel-api.tranqui.workers.dev/api/fuel-prices")
        case .rates: return URL(string: "https://portal.vietcombank.com.vn/Usercontrols/TVPortal.TyGia/pXML.aspx?b=68")
        case .gold: return URL(string: "https://www.vang.today/api/prices")
        case .attendance, .tickets, .commute: return nil
        }
    }
}
