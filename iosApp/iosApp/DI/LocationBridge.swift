import CoreLocation
import Foundation
import Shared

/// Implementación Swift del bridge `IosLocationBridge` (definido en Kotlin
/// `iosMain`). Usa CLLocationManager. El lado Kotlin (`IosLocationProvider`)
/// envuelve estos callbacks en una función `suspend`, de modo que los use
/// cases compartidos ven un `LocationProvider` normal.
///
/// Es el equivalente iOS del FusedLocation de Android.
final class LocationBridge: NSObject, IosLocationBridge, CLLocationManagerDelegate {

    private let manager = CLLocationManager()
    /// Callback pendiente mientras esperamos un `requestLocation()` asíncrono.
    private var pending: ((UserLocation?) -> Void)?

    override init() {
        super.init()
        manager.delegate = self
        // NearestTenMeters (antes Kilometer → el punto azul caía a 500 m-1 km
        // en el monte; mismo bug que Android con BALANCED_POWER).
        manager.desiredAccuracy = kCLLocationAccuracyNearestTenMeters
    }

    func hasPermission() -> Bool {
        switch manager.authorizationStatus {
        case .authorizedWhenInUse, .authorizedAlways: return true
        default: return false
        }
    }

    /// true si el usuario ya dijo que NO (o un perfil se lo bloqueó): volver a
    /// llamar `requestWhenInUseAuthorization()` aquí NO hace nada — iOS solo
    /// muestra el diálogo del sistema la PRIMERA vez (`.notDetermined`). Solo
    /// queda mandarle a Ajustes. Álvaro, 2026-10-01: "un usuario de iOS me
    /// dice que no le sale su ubicación" — el mapa de Escuelas no ofrecía
    /// ninguna forma de arreglarlo si quedó denegado desde el principio.
    func isDeniedOrRestricted() -> Bool {
        switch manager.authorizationStatus {
        case .denied, .restricted: return true
        default: return false
        }
    }

    func current(callback: @escaping (UserLocation?) -> Void) {
        guard hasPermission() else { callback(nil); return }
        // Última ubicación cacheada, solo si es reciente y precisa (si no,
        // puede ser una posición vieja a cientos de metros).
        if let loc = manager.location,
           loc.timestamp.timeIntervalSinceNow > -60,
           loc.horizontalAccuracy >= 0, loc.horizontalAccuracy <= 100 {
            callback(UserLocation(lat: loc.coordinate.latitude, lon: loc.coordinate.longitude))
            return
        }
        // Si no, pedimos una nueva (resuelve en el delegate).
        // Dos peticiones a la vez: la segunda no puede dejar a la primera esperando para siempre.
        let waiting = pending
        pending = { waiting?($0); callback($0) }
        // OJO: con un seguimiento en marcha NO se pide requestLocation() a la vez sobre el mismo manager: Apple no soporta bien
        // mezclarlos y la petición se quedaba sin resolver NUNCA (foto «sin ubicación» solo DENTRO de una escuela, 2026-08-22).
        // Se reinicia el seguimiento, que entrega una posición nada más empezar y resuelve `pending`.
        if followers.isEmpty {
            asking = true
            manager.requestLocation()
        } else { restart() }
    }

    /// La pide la pantalla de Tiempo cuando aún no hay permiso.
    func requestPermission() {
        manager.requestWhenInUseAuthorization()
    }

    // ── Seguimiento CONTINUO (mapa de escuela abierto) ──────────────────
    // requestLocation() cada 5 s daba fixes pobres en montaña (el GPS se
    // enfría entre peticiones). startUpdatingLocation mantiene el chip
    // caliente y afina en segundos, como las apps de mapas.
    /// Quién está siguiendo la posición. Son varios a la vez: al cambiar de pantalla, la nueva empieza antes de que la vieja se vaya,
    /// y con uno solo la que se iba dejaba a la otra sin punto azul ni «mi ubicación».
    private var followers: [UUID: (UserLocation) -> Void] = [:]
    /// Hay un `requestLocation()` sin contestar. Al acabar, bien o mal, iOS para también el seguimiento.
    private var asking = false

    /// Devuelve la llave para `stopStream`.
    func startStream(callback: @escaping (UserLocation) -> Void) -> UUID {
        let key = UUID()
        followers[key] = callback
        restart()
        return key
    }

    func stopStream(_ key: UUID?) {
        guard let key, followers.removeValue(forKey: key) != nil, followers.isEmpty else { return }
        manager.stopUpdatingLocation()
    }

    /// Parar y empezar: iOS solo entrega la primera posición al empezar, y con el móvil quieto puede no haber otra.
    private func restart() {
        manager.stopUpdatingLocation()
        manager.startUpdatingLocation()
    }

    /// La petición suelta se ha llevado por delante el seguimiento: se retoma.
    private func asked() {
        guard asking else { return }
        asking = false
        if !followers.isEmpty, hasPermission() { restart() }
    }

    // MARK: - CLLocationManagerDelegate

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let loc = locations.last else { resolvePending(nil); return }
        let u = UserLocation(lat: loc.coordinate.latitude, lon: loc.coordinate.longitude)
        followers.values.forEach { $0(u) }
        resolvePending(u)
        asked()
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        resolvePending(nil)
        asked()
    }

    private func resolvePending(_ location: UserLocation?) {
        let cb = pending
        pending = nil
        cb?(location)
    }
}

/// Rumbo del móvil (brújula), para el cono de dirección del punto azul y para
/// la brújula de elegir la orientación de una pared.
///
/// Cuantizado a `stepDegrees` para no re-pintar a 50 Hz: 15º basta para el cono,
/// pero la brújula de la orientación pide un paso fino (2º) porque ahí se lee el
/// número de grados. Espejo de `rememberDeviceHeading` en Android.
final class HeadingProvider: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published var heading: Int? = nil
    private let manager = CLLocationManager()
    private let stepDegrees: Double

    init(stepDegrees: Double = 15) {
        self.stepDegrees = stepDegrees
        super.init()
        manager.delegate = self
    }

    func start() { manager.startUpdatingHeading() }
    func stop() { manager.stopUpdatingHeading() }

    func locationManager(_ manager: CLLocationManager, didUpdateHeading newHeading: CLHeading) {
        let deg = newHeading.trueHeading >= 0 ? newHeading.trueHeading : newHeading.magneticHeading
        guard deg >= 0 else { return }
        let q = Int((deg / stepDegrees).rounded() * stepDegrees) % 360
        if q != heading { DispatchQueue.main.async { self.heading = q } }
    }
}
