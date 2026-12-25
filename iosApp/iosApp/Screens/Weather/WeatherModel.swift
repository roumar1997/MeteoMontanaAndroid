import SwiftUI
import Shared

/// Una escuela elegida en Tiempo. Sin ninguna elegida se mira el tiempo de donde está la persona.
struct WeatherPlace: Equatable, Hashable { let id: String; let name: String }

/// Por qué no hay previsión que enseñar.
enum WeatherProblem: Equatable { case noPermission, noFix, failed(String) }

/// Las escuelas con su nota de hoy: primero las guardadas en el móvil, luego las del servidor y al final las notas; cada paso se
/// enseña en cuanto está. Sin red no hay puntos nuevos, y ya está: el mapa sigue sirviendo.
enum ScoredSchoolsSource {
    /// Es lo que admite el servidor en cada petición.
    private static let batch = 50

    @MainActor static func load(onEach: (ScoredSchools) -> Void) async {
        let c = AppDependencies.shared.container
        var schools = (try? await c.cachedSchools?.load()) ?? []
        if !schools.isEmpty { onEach(ScoredSchools(schools: schools, scores: [:])) }
        if let fresh = try? await c.getSchools.invoke(region: nil, style: nil, rockType: nil, lat: nil, lon: nil, radioKm: nil), !fresh.isEmpty { schools = fresh }
        guard !schools.isEmpty, !Task.isCancelled else { return }
        var scores = [String: SchoolScore]()
        for start in stride(from: 0, to: schools.count, by: batch) {
            let ids = schools[start..<min(start + batch, schools.count)].map(\.id)
            for score in (try? await c.getTodayScores.invoke(ids: ids)) ?? [] { scores[score.id] = score }
        }
        guard !Task.isCancelled else { return }
        onEach(ScoredSchools(schools: schools, scores: scores))
    }
}

extension ScoredSchools {
    /// La copia del móvil viene sin notas: no apaga las que ya se ven.
    func keepingScores(of old: ScoredSchools) -> ScoredSchools { scores.isEmpty ? ScoredSchools(schools: schools, scores: old.scores) : self }

    func scoreOf(_ id: String) -> Int? { scores[id].map { Int($0.todayScore) } }
}

/// La previsión de una escuela; sin red, la guardada si aún le quedan días por delante.
enum PlaceForecast {
    @MainActor static func school(_ id: String) async throws -> Forecast {
        let c = AppDependencies.shared.container
        do { return try await c.getForecast.invoke(schoolId: id) } catch {
            let copy = (try? await c.savedSchools?.loadOffline(id: id)) ?? nil
            guard !Task.isCancelled, let saved = copy?.forecast, let left = saved.startingAt(today: DayHoursKt.nowInSpain()) else { throw error }
            return left
        }
    }
}

/// Pestaña Tiempo: la previsión de un sitio y lo que se pinta en su mapa. Cambiar de sitio anula lo que se estuviera pidiendo, y lo
/// que ya se ha visto se enseña al momento mientras llega lo nuevo. Un fallo nunca borra lo que hay en pantalla.
@MainActor
final class WeatherModel: ObservableObject {
    @Published private(set) var favorites: [FavoriteSchool] = []
    /// nil = «Tu ubicación».
    @Published private(set) var place: WeatherPlace?
    /// Sube con cada elección: tocar otra vez el sitio elegido vuelve a llevar el mapa allí.
    @Published private(set) var picks = 0
    @Published private(set) var me: UserLocation?
    @Published private(set) var forecast: Forecast?
    @Published private(set) var problem: WeatherProblem?
    @Published private(set) var onMap = ScoredSchools(schools: [], scores: [:])
    /// Piedras, parkings y sectores de la escuela elegida.
    @Published private(set) var stones: [Block] = []

    private let c = AppDependencies.shared.container
    private let location = AppDependencies.shared.locationBridge
    /// Lo último visto de cada sitio (clave vacía = donde estás).
    private var seen: [String: Forecast] = [:]
    private var placeTask: Task<Void, Never>?
    private var aroundTask: Task<Void, Never>?

    /// Al entrar en la pestaña, y al volver a ella: el sitio elegido se queda como estaba.
    func refresh() {
        loadPlace()
        aroundTask?.cancel()
        aroundTask = Task { [weak self] in
            if let list = try? await self?.c.getMyFavorites.invoke() {
                var ids = Set<String>()
                self?.favorites = list.filter { ids.insert($0.id).inserted }
            }
            await ScoredSchoolsSource.load { fresh in
                guard let self else { return }
                self.onMap = fresh.keepingScores(of: self.onMap)
            }
        }
    }

    func choose(_ next: WeatherPlace?) {
        picks += 1
        if next?.id == place?.id && forecast != nil { return }
        place = next
        forecast = seen[next?.id ?? ""]
        problem = nil
        stones = next.flatMap { c.getBlocks.cached(schoolId: $0.id) } ?? []
        loadPlace()
    }

    func retry() {
        problem = nil
        loadPlace()
    }

    /// Pide permiso y, en cuanto se contesta, vuelve a mirar. Si ya se negó, solo se puede cambiar en Ajustes.
    func askPermission() {
        if location.isDeniedOrRestricted() {
            if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
        } else { location.requestPermission() }
    }

    private func loadPlace() {
        placeTask?.cancel()
        let place = place
        placeTask = Task { [weak self] in
            guard let self else { return }
            guard let place else { return await self.loadHere() }
            async let blocks = try? self.c.getBlocks.invoke(schoolId: place.id)
            await self.show(place.id) { try await PlaceForecast.school(place.id) }
            if let blocks = await blocks, !Task.isCancelled { self.stones = blocks }
        }
    }

    private func loadHere() async {
        guard location.hasPermission() else {
            me = nil; forecast = nil; problem = .noPermission
            return
        }
        let found = (try? await c.locationProvider?.current()) ?? nil
        guard !Task.isCancelled else { return }
        guard let at = found ?? me else {
            if forecast == nil { problem = .noFix }
            return
        }
        me = at
        await show("") { try await self.c.getForecastByLocation.invoke(lat: at.lat, lon: at.lon, schoolId: nil) }
    }

    private func show(_ key: String, _ load: () async throws -> Forecast) async {
        do {
            let fresh = try await load()
            seen[key] = fresh
            guard !Task.isCancelled else { return }
            forecast = fresh
            problem = nil
        } catch {
            guard !Task.isCancelled else { return }
            problem = forecast == nil ? .failed(ErrorPresenter.friendly(error, fallback: L("error_unknown"))) : nil
        }
    }
}
