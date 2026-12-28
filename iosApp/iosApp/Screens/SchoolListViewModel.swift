import SwiftUI
import Shared
import CoreLocation
import UIKit

// Estado de la lista de Escuelas: catálogo, filtros, notas, favoritas, comparar. La pestaña «Vías/Bloques» vive en
// ExploreLinesViewModel (separados el 2026-11-05).

@MainActor
final class SchoolListViewModel: ObservableObject {
    @Published var schools: [School] = [] { didSet { revision += 1 } }
    @Published var scores: [String: SchoolScore] = [:] { didSet { revision += 1 } }
    /// Sube con cada cambio de los datos: contar cuántos hay no ve que las notas son otras.
    private var revision = 0
    @Published var loading = true
    @Published var errorText: String?

    enum SortMode: CaseIterable {
        case score, distance
        var label: String { L(self == .score ? "fl_sort_score" : "fl_sort_near") }
    }
    /// Qué escuelas se ven: todas, solo favoritas o solo las guardadas sin conexión.
    enum ShowMode { case all, favorites, saved }
    static let defaultDistanceKm = 50.0

    @Published var query = "" { didSet { if query != oldValue { searchLines() } } }
    @Published var style: String?
    /// Tipos de roca elegidos (vacío = cualquiera).
    @Published var rocks: [String] = []
    @Published var maxDistanceKm: Double? = SchoolListViewModel.defaultDistanceKm
    @Published var showMode: ShowMode = .all
    @Published var savedIds: Set<String> = []    // escuelas guardadas offline (observeSaved)
    @Published var savedSchoolsList: [SavedSchool] = [] { didSet { revision += 1 } }  // datos de las guardadas (para verlas sin red)
    @Published var sortBy: SortMode = .score
    @Published var favoriteIds: Set<String> = [] { didSet { revision += 1 } }
    /// Falta el PERMISO de ubicación (se sabe al instante, sin esperar al GPS).
    /// El aviso de Filtros y el botón del mapa usan esto y no `userLat == nil`,
    /// que durante unos instantes tras abrir la app es nil aunque haya permiso.
    @Published var needsLocationPermission: Bool = !AppDependencies.shared.locationBridge.hasPermission()
    @Published var userLat: Double?
    @Published var userLon: Double?
    @Published var compareSelection: Set<String> = []  // long-press para comparar (máx 3)
    @Published var unreadNotifications: Int = 0
    @Published var unreadChats: Int = 0          // badge en el icono de mensajes
    private var chatTask: Task<Void, Never>?
    /// Lo que ACABAS de tocar en la ficha de una escuela manda sobre lo que
    /// trajo el catálogo — sin esto la lista seguiría sin marcar hasta la
    /// próxima recarga completa (Álvaro, 2026-09-05: "que no haga falta
    /// estar recargando").
    @Published var processionaryOverrides: [String: Bool] = [:]
    private var processionaryTask: Task<Void, Never>?

    func startObservingProcessionaryOverrides() {
        guard processionaryTask == nil else { return }
        processionaryTask = Task { [weak self] in
            for await map in ProcessionaryOverrideStore.shared.observe() {
                self?.processionaryOverrides = map.mapValues { $0.boolValue }
            }
        }
    }

    func processionaryAlertActive(for school: School) -> Bool {
        processionaryOverrides[school.id] ?? school.processionaryAlertActive
    }

    // ── Selector de días (tramo) ──
    // Fechas ISO (yyyy-MM-dd) elegidas, máx 5. Vacío = modo "hoy".
    @Published var selectedDates: Set<String> = []
    /// Vías y bloques sueltos que encuentra el buscador de Escuelas (a partir de dos letras).
    @Published private(set) var lineHits: [LineSearchHit] = []
    private var lineSearch: Task<Void, Never>?
    @Published var rangeScores: [String: RangeScore] = [:] { didSet { revision += 1 } }
    private var rangeTask: Task<Void, Never>?
    var rangeMode: Bool { !selectedDates.isEmpty }

    private let getSchools: GetSchoolsUseCase
    private let getTodayScores: GetTodayScoresUseCase
    private let getRangeScores: GetRangeScoresUseCase
    private let getMyFavorites: GetMyFavoritesUseCase
    private let addFavorite: AddFavoriteUseCase
    private let removeFavorite: RemoveFavoriteUseCase
    private let locationBridge = AppDependencies.shared.locationBridge
    private let locationProvider = AppDependencies.shared.container.locationProvider
    private let cachedSchools = AppDependencies.shared.container.cachedSchools
    private let savedSchools = AppDependencies.shared.container.savedSchools
    private var savedTask: Task<Void, Never>?

    init(
        getSchools: GetSchoolsUseCase = AppDependencies.shared.container.getSchools,
        getTodayScores: GetTodayScoresUseCase = AppDependencies.shared.container.getTodayScores,
        getRangeScores: GetRangeScoresUseCase = AppDependencies.shared.container.getRangeScores,
        getMyFavorites: GetMyFavoritesUseCase = AppDependencies.shared.container.getMyFavorites,
        addFavorite: AddFavoriteUseCase = AppDependencies.shared.container.addFavorite,
        removeFavorite: RemoveFavoriteUseCase = AppDependencies.shared.container.removeFavorite
    ) {
        self.getSchools = getSchools
        self.getTodayScores = getTodayScores
        self.getRangeScores = getRangeScores
        self.getMyFavorites = getMyFavorites
        self.addFavorite = addFavorite
        self.removeFavorite = removeFavorite
    }

    /// Marca/desmarca una fecha (ISO yyyy-MM-dd), máximo 5. Recalcula el tramo.
    func toggleDate(_ iso: String) {
        selectedDates = PickedDays.shared.toggle(picked: selectedDates, day: iso, today: todayIso())
        rangeTask?.cancel()
        rangeScores = [:]
        rangeTask = Task { await loadRangeScores() }
    }

    /// Carga los scores del tramo por lotes (≤60 ids/call), para TODAS las
    /// escuelas (así cambiar filtros no deja huecos). El backend cachea.
    private func loadRangeScores() async {
        guard !selectedDates.isEmpty else { return }
        let dates = selectedDates.sorted()
        let ids = schools.map { $0.id }
        for chunk in stride(from: 0, to: ids.count, by: 60) {
            let slice = Array(ids[chunk..<min(chunk + 60, ids.count)])
            guard let batch = try? await getRangeScores.invoke(ids: slice, dates: dates) else { continue }
            // Una respuesta de los días de antes no se mezcla con los de ahora.
            guard !Task.isCancelled, dates == selectedDates.sorted() else { return }
            // La que no viene se queda sin nota: no tiene previsión de esos días.
            var known = rangeScores
            for id in slice { known[id] = nil }
            for s in batch { known[s.id] = s }
            rangeScores = known
        }
    }

    /// Al cambiar cualquier filtro la lista vuelve a la primera tanda.
    var pageKey: String { "\(query)|\(style ?? "")|\(rocks.joined(separator: ","))|\(maxDistanceKm ?? -1)|\(showMode)|\(sortBy)" }

    /// Todo como de base: 50 km, cualquier estilo y roca, todas las escuelas.
    /// «Quitar todo» en una hoja de filtros: los de siempre, con sus 50 km. Conserva lo escrito en el buscador. Como en Android.
    func resetFilters() { style = nil; rocks = []; maxDistanceKm = Self.defaultDistanceKm; showMode = .all }

    /// Sin ningún resultado, quitarlos es verlo todo: también sin límite de distancia, como en Android.
    func clearFilters() { style = nil; rocks = []; query = ""; maxDistanceKm = nil; showMode = .all }

    func toggleRock(_ rock: String) { if rocks.contains(rock) { rocks.removeAll { $0 == rock } } else { rocks.append(rock) } }

    /// El límite de distancia que de verdad se aplica desde un punto: ninguno si dentro no hay escuelas. Se guarda porque «Vías y
    /// bloques» lo mira en cada pasada y recorre el catálogo entero.
    func reachKm(lat: Double, lon: Double) -> Double? {
        guard let km = maxDistanceKm else { return nil }
        let sig = "\(revision)|\(km)|\(lat)|\(lon)"
        if let c = reachCache, c.sig == sig { return c.km }
        let reach = SchoolFilterEngine.shared.effectiveMaxDistanceKm(
            schools: schools, userLat: lat, userLon: lon, maxDistanceKm: KotlinDouble(value: km))?.doubleValue
        reachCache = (sig, reach)
        return reach
    }
    private var reachCache: (sig: String, km: Double?)?

    /// Nota de hoy o del tramo de días elegido.
    func score(_ id: String) -> Int? {
        rangeMode ? rangeScores[id].map { Int($0.combinedScore) } : scores[id].map { Int($0.todayScore) }
    }

    /// Busca vías y bloques por nombre en el servidor, 350 ms después de la última letra.
    private func searchLines() {
        lineSearch?.cancel()
        let text = query.trimmingCharacters(in: .whitespaces)
        guard text.count >= 2 else { lineHits = []; return }
        lineSearch = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 350_000_000)
            guard !Task.isCancelled else { return }
            let hits = (try? await AppDependencies.shared.container.searchLines.invoke(query: text)) ?? []
            if !Task.isCancelled { self?.lineHits = hits }
        }
    }

    /// Vuelve a "HOY": quita los días elegidos.
    func clearDates() {
        rangeTask?.cancel()
        selectedDates = []
        rangeScores = [:]
    }

    func toggleCompare(_ id: String) {
        if compareSelection.contains(id) { compareSelection.remove(id) }
        else if compareSelection.count < 3 { compareSelection.insert(id) }
    }
    func clearCompare() { compareSelection.removeAll() }

    // MEMOIZADO: es propiedad calculada y SwiftUI la evalúa en cada pasada de
    // layout (prefetch de la lazy list incluido) — cada pasada recorría las
    // 191 escuelas KOTLIN (puentes ObjC + GC). Con la firma de entradas solo
    // se recalcula cuando cambia algo de verdad.
    private var filteredCache: (sig: String, list: [School])? = nil
    var filtered: [School] {
        // En pasos: 14 elementos en una expresión saturan el type-checker.
        var parts: [String] = []
        parts.append(query)
        parts.append(style ?? "")
        parts.append(rocks.joined(separator: ","))
        parts.append(String(maxDistanceKm ?? -1))
        parts.append(String(describing: showMode))
        parts.append(String(describing: sortBy))
        parts.append(String(rangeMode))
        parts.append(String(revision))
        parts.append(String(userLat ?? 0))
        parts.append(String(userLon ?? 0))
        let sig = parts.joined(separator: "|")
        if let c = filteredCache, c.sig == sig { return c.list }
        let list = computeFiltered()
        filteredCache = (sig, list)
        return list
    }

    /// Filtro y orden: los de shared, los mismos que en Android.
    private func computeFiltered() -> [School] {
        let engine = SchoolFilterEngine.shared
        // Sin conexión y sin catálogo, las guardadas salen de su propia copia.
        let base = showMode == .saved
            ? savedSchoolsList.map { sv in schools.first { $0.id == sv.id } ?? Self.school(from: sv) }
            : schools
        let here = userLat.flatMap { la in userLon.map { (la, $0) } }
        // Las guardadas se ven todas, aunque estén lejos; sin ubicación no hay distancia que medir.
        let radius = here.flatMap { p in
            showMode == .saved ? nil : engine.effectiveMaxDistanceKm(
                schools: schools, userLat: p.0, userLon: p.1, maxDistanceKm: maxDistanceKm.map { KotlinDouble(value: $0) })
        }
        let list = engine.filter(
            schools: base, query: query, styleApiValue: style, rockTypes: rocks, maxDistanceKm: radius,
            onlyFavorites: showMode == .favorites, favoriteIds: favoriteIds, userLat: here?.0 ?? 0, userLon: here?.1 ?? 0)
        if sortBy == .distance, let here { return engine.sortByDistance(schools: list, userLat: here.0, userLon: here.1) }
        return engine.sortByScore(
            schools: list, userLat: here.map { KotlinDouble(value: $0.0) }, userLon: here.map { KotlinDouble(value: $0.1) }
        ) { [self] id in KotlinInt(value: Int32(score(id) ?? -1)) }
    }

    static func school(from sv: SavedSchool) -> School {
        School(id: sv.id, name: sv.name, location: nil, region: sv.region, style: nil, rockType: sv.rockType, lat: sv.lat, lon: sv.lon,
               source: nil, country: "ES", hasKnownProcessionary: false, processionaryAlertActive: false, processionaryActiveNowSet: false)
    }

    /// Observa mis conversaciones para el badge de chats sin leer (suma de unread).
    func startObservingChats() {
        guard chatTask == nil, let chat = AppDependencies.shared.container.chatInbox else { return }
        chatTask = Task { [weak self] in
            for await convs in chat.conversations() {
                guard let self else { return }
                self.unreadChats = convs
                    .filter { !ChatRows.shared.isHidden(c: $0) && !MutedChats.contains($0.id) }
                    .reduce(0) { $0 + Int(truncatingIfNeeded: $1.unreadCount) }
                self.warmChatProfiles(convs)
            }
        }
    }

    /// uids cuyo perfil ya cacheé esta sesión (no repetir la llamada).
    private var warmedProfileUids = Set<String>()

    /// Pre-cachea (en disco) los perfiles de todos los participantes de mis
    /// conversaciones con solo tener la app abierta online — sin entrar a Chats.
    /// Así offline el chat ya muestra nombres/avatares (estilo Instagram).
    /// getPublicProfile escribe el caché; AvatarCircle persiste el avatar en disco.
    private func warmChatProfiles(_ convs: [ChatServiceConversation]) {
        let uids = Set(convs.flatMap { $0.participants.compactMap { $0 as? String } })
            .subtracting(warmedProfileUids)
        guard !uids.isEmpty else { return }
        let getProfile = AppDependencies.shared.container.getPublicProfile
        for uid in uids {
            Task { [weak self] in
                // Cachea el perfil (nombre/usuario) y PRE-DESCARGA el avatar a
                // disco, para que el chat se vea offline sin haber abierto Chats.
                // Solo marcamos el uid como cacheado si la llamada tuvo éxito; si
                // falla (token aún no listo al arrancar) se reintenta en la
                // siguiente emisión del observador.
                guard let p = try? await getProfile.invoke(uid: uid) else { return }
                self?.warmedProfileUids.insert(uid)
                if let photo = p.photoUrl, !photo.isEmpty {
                    await ImageCache.prefetch([photo])
                }
            }
        }
    }

    func load() async {
        errorText = nil
        startObservingSaved()
        startObservingChats()
        startObservingProcessionaryOverrides()
        // 1. Pinta desde la caché local al instante (si la hay).
        if let cached = try? await cachedSchools?.load(), !cached.isEmpty {
            schools = cached
            loading = false
        } else {
            loading = true
        }
        // 2. Revalida desde red y actualiza la caché.
        do {
            let fresh = try await getSchools.invoke(
                region: nil, style: nil, rockType: nil, lat: nil, lon: nil, radioKm: nil
            )
            schools = fresh
            try? await cachedSchools?.replaceAll(schools: fresh)
        } catch {
            // Sin red: si no había caché, error; si había, seguimos offline.
            if schools.isEmpty { errorText = ErrorPresenter.friendly(error, fallback: L("No se pudieron cargar las escuelas")) }
        }
        loading = false
        await loadLocation()
        await loadFavorites()
        await loadUnread()
        await loadScores(force: forceScoresNext)
        forceScoresNext = false
    }

    /// Pull-to-refresh: también descarta las notas guardadas (30 min) y las pide de nuevo.
    private var forceScoresNext = false
    func refresh() async { forceScoresNext = true; await load() }

    /// Observa las escuelas guardadas offline (Flow de SQLDelight) para el filtro
    /// GUARDADOS. Idempotente: solo arranca un task.
    func startObservingSaved() {
        guard savedTask == nil, let savedSchools else { return }
        savedTask = Task { [weak self] in
            for await list in savedSchools.observeSaved() {
                guard let self else { return }
                self.savedIds = Set(list.map { $0.id })
                self.savedSchoolsList = list
            }
        }
    }

    private func loadUnread() async {
        if let inbox = try? await AppDependencies.shared.container.getMyNotifications.invoke(limit: 50) {
            unreadNotifications = Int(inbox.unreadCount)
        }
    }

    /// Recarga el contador de no leídas (al cerrar la bandeja de notificaciones).
    func refreshUnread() async { await loadUnread() }

    /// Reintenta cargar la ubicación si aún no la tenemos (p. ej. al primer
    /// arranque, cuando el permiso se concede DESPUÉS de cargar la lista → sin
    /// esto salían todas las escuelas ignorando el filtro de 50 km hasta
    /// reabrir la app; espeja el onLocationGranted() de Android).
    func refreshLocationIfNeeded() async {
        needsLocationPermission = !locationBridge.hasPermission()
        if userLat == nil { await loadLocation() }
    }

    private func loadLocation() async {
        needsLocationPermission = !locationBridge.hasPermission()
        guard locationBridge.hasPermission() else { return }
        if let loc = try? await locationProvider?.current() {
            userLat = loc.lat; userLon = loc.lon
        }
    }

    /// "Activar ubicación" del aviso en DISTANCIA (Álvaro, 2026-10-01): a
    /// diferencia de Tiempo, este mapa no ofrecía ninguna forma de arreglarlo
    /// si el permiso quedó denegado — solo mostraba el punto azul en silencio
    /// si ya estaba concedido, sin más. Denegado → Ajustes (reabrir el diálogo
    /// del sistema no hace nada ahí); sin decidir todavía → pide permiso.
    func requestLocation() {
        if locationBridge.isDeniedOrRestricted() {
            if let url = URL(string: UIApplication.openSettingsURLString) {
                UIApplication.shared.open(url)
            }
        } else {
            locationBridge.requestPermission()
        }
    }

    /// Distancia en km del usuario a la escuela (Haversine compartido). nil si
    /// no hay ubicación.
    func distanceKm(_ school: School) -> Int? {
        guard let la = userLat, let lo = userLon else { return nil }
        let km = Geo.shared.haversineKm(lat1: la, lon1: lo, lat2: school.lat, lon2: school.lon)
        return Int(km.rounded())
    }

    /// Al volver a la app: los días elegidos que ya pasaron se quitan, las notas de hace rato no valen y las barras empiezan en la
    /// hora de ahora. No vacía la lista.
    func refreshStaleScores() async {
        let upcoming = PickedDays.shared.upcoming(picked: selectedDates, today: todayIso())
        if upcoming != selectedDates {
            rangeTask?.cancel()
            selectedDates = upcoming
            rangeScores = [:]
        }
        guard !schools.isEmpty, !scores.isEmpty else { return }
        await loadScores(all: true)
        if rangeMode { await loadRangeScores() }
    }

    /// Al volver a la lista: la estrella puede haber cambiado en una ficha.
    func refreshFavorites() async { await loadFavorites() }

    private func loadFavorites() async {
        // Requiere sesión (el login es obligatorio al arrancar). Si falla (offline),
        // partimos de lo que ya hay en pantalla para no perder el estado.
        let container = AppDependencies.shared.container
        let server = try? await getMyFavorites.invoke()
        var base = server.map { Set($0.map { $0.id }) } ?? favoriteIds
        // Reconciliar con la cola offline: suma marcadas y resta desmarcadas.
        if let add = try? await container.pendingFavoriteIds() { base.formUnion(add) }
        if let del = try? await container.pendingFavoriteDeleteIds() { base.subtract(del) }
        favoriteIds = base
    }

    /// Toggle optimista: actualiza la estrella al instante. Si la red falla
    /// (offline), NO revierte: encola la acción para sincronizarla al reconectar
    /// (mismo comportamiento que SchoolListViewModel.kt de Android).
    func toggleFavorite(_ schoolId: String) {
        let wasFavorite = favoriteIds.contains(schoolId)
        let nowFavorite = !wasFavorite
        if wasFavorite { favoriteIds.remove(schoolId) } else { favoriteIds.insert(schoolId) }
        Task {
            do {
                if wasFavorite { try await removeFavorite.invoke(schoolId: schoolId) }
                else { try await addFavorite.invoke(schoolId: schoolId) }
            } catch {
                // Sin red: mantener el estado optimista y encolar para más tarde.
                try? await AppDependencies.shared.container.enqueueFavorite(schoolId: schoolId, favorite: nowFavorite)
            }
        }
    }

    /// `all`: también las que ya se tienen (las de hace poco salen de la caché).
    private func loadScores(force: Bool = false, all: Bool = false) async {
        let ids = schools.map { $0.id }
        if force { getTodayScores.invalidate() }
        // Solo pide lo que falta (el resto sale de la caché de 30 min del repositorio) y publica UNA vez
        // al final: cada escritura de un @Published reordena y re-difea la lista ENTERA y repinta el mapa
        // (~200 seguidas atascaban el hilo principal >5s → watchdog 0x8BADF00D, cierres de jul-2026).
        var acc = scores
        let missing = force || all ? ids : ids.filter { acc[$0] == nil }
        for chunk in stride(from: 0, to: missing.count, by: 50) {
            let slice = Array(missing[chunk..<min(chunk + 50, missing.count)])
            guard let batch = try? await getTodayScores.invoke(ids: slice) else { continue }
            for s in batch { acc[s.id] = s }
        }
        // Offline (o ids que la red no devolvió): rellenar con el forecast
        // cacheado de cada escuela guardada/visitada, para que la lista pinte el
        // score guardado en vez de "—". El detalle ya lo mostraba (imagen 2).
        let container = AppDependencies.shared.container
        for id in ids where acc[id] == nil {
            if let s = try? await container.cachedTodayScore(schoolId: id) { acc[id] = s }
        }
        if force || all || acc.count != scores.count { scores = acc }
    }
}
