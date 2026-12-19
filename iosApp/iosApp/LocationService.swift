import CoreLocation

final class LocationService: NSObject, CLLocationManagerDelegate {
    private var state = LocationRequest()
    private var manager: CLLocationManager?
    private var completion: ((CLLocationCoordinate2D?) -> Void)?
    private var timeout: DispatchWorkItem?

    func request(_ callback: @escaping (CLLocationCoordinate2D?) -> Void) {
        guard manager == nil else {
            callback(nil)
            return
        }
        let manager = CLLocationManager()
        self.manager = manager
        completion = callback
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
        manager.delegate = self
        performAction(state.start(permission(manager)))
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        guard manager === self.manager else { return }
        performAction(state.authorizationChanged(permission(manager)))
    }

    private func permission(_ manager: CLLocationManager) -> LocationRequest.Permission {
        switch manager.authorizationStatus {
        case .notDetermined: return .notDetermined
        case .authorizedWhenInUse, .authorizedAlways: return .granted
        default: return .denied
        }
    }

    private func performAction(_ action: LocationRequest.Action) {
        switch action {
        case .ask:
            manager?.requestWhenInUseAuthorization()
        case .locate:
            let work = DispatchWorkItem { [weak self] in self?.finish(nil) }
            timeout = work
            DispatchQueue.main.asyncAfter(deadline: .now() + 20, execute: work)
            manager?.requestLocation()
        case .fail:
            finish(nil)
        case .none:
            break
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard manager === self.manager else { return }
        let fix = locations.last {
            $0.horizontalAccuracy >= 0 && CLLocationCoordinate2DIsValid($0.coordinate)
        }
        finish(fix?.coordinate)
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        guard manager === self.manager else { return }
        finish(nil)
    }

    private func finish(_ coordinate: CLLocationCoordinate2D?) {
        timeout?.cancel()
        timeout = nil
        manager?.delegate = nil
        manager?.stopUpdatingLocation()
        manager = nil
        state = LocationRequest()
        let callback = completion
        completion = nil
        callback?(coordinate)
    }
}
