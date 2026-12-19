struct LocationRequest {
    enum Permission { case notDetermined, denied, granted }
    enum Action { case ask, fail, locate, none }

    private enum Phase { case idle, waiting, locating }
    private var phase = Phase.idle

    mutating func start(_ permission: Permission) -> Action {
        phase = .waiting
        return permission == .notDetermined ? .ask : authorizationChanged(permission)
    }

    mutating func authorizationChanged(_ permission: Permission) -> Action {
        guard phase != .idle else { return .none }
        switch permission {
        case .granted where phase == .waiting:
            phase = .locating
            return .locate
        case .denied:
            phase = .idle
            return .fail
        default:
            return .none
        }
    }
}
