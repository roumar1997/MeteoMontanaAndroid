import SwiftUI
import Shared

// Los DATOS del mapa de una escuela: sus piedras, sectores y parkings, hacia dónde miran y si se puede administrar.
@MainActor
final class SchoolMapViewModel: ObservableObject {
    private let container: IosDependencyContainer
    init(container: IosDependencyContainer = AppDependencies.shared.container) {
        self.container = container
    }

    @Published var blocks: [Block] = []
    @Published var isAdmin = false
    /// Hacia dónde mira cada piedra, según quien ha votado.
    @Published private(set) var orientations: [String: String] = [:]
    @Published var aspect: String?

    /// Cuántas piedras miran a cada lado.
    var aspectCounts: [String: Int] { Dictionary(orientations.values.map { ($0, 1) }, uniquingKeysWith: +) }

    /// Las que pasan los filtros. Los sectores y parkings no miran a ningún lado: se quedan.
    func shown(_ filter: StoneFilter) -> [Block] {
        blocks.filter { b in filter.shows(block: b) && (aspect == nil || !b.isStone || orientations[b.id] == aspect) }
    }

    func loadOrientations(schoolId: String) async {
        // Es un añadido: sin él no sale el filtro, y ya está.
        guard let found = try? await container.getSchoolOrientations.invoke(schoolId: schoolId) else { return }
        orientations = (found as NSDictionary as? [String: String]) ?? [:]
    }

    /// Lo que trae un enlace, el diario o la guía: el id o el nombre de una línea, o los de una piedra.
    func resolve(_ via: String) -> (stone: Block, line: String?)? {
        let stones = blocks.filter(\.isStone)
        if let b = stones.first(where: { $0.lines.contains { $0.id == via } }) { return (b, via) }
        if let b = blocks.first(where: { $0.id == via }) { return (b, nil) }
        for b in stones { if let l = b.lines.first(where: { $0.name.caseInsensitiveCompare(via) == .orderedSame }) { return (b, l.id) } }
        return blocks.first { $0.name.caseInsensitiveCompare(via) == .orderedSame }.map { ($0, nil) }
    }

    func loadAdminFlag() async {
        var profile = try? await container.getMyProfile.invoke()
        if profile == nil {
            try? await Task.sleep(nanoseconds: 400_000_000)
            profile = try? await container.getMyProfile.invoke()
        }
        isAdmin = profile?.isAdmin ?? false
    }

    /// Recarga y devuelve el bloque fresco de [selectedId] si sigue existiendo
    /// (para refrescar la ficha abierta, p.ej. nueva foto).
    func reloadBlocks(school: School, selectedId: String?) async -> Block? {
        // Primero lo guardado en el móvil (al momento) y luego lo de la red (Álvaro, 2026-11-13:
        // los bloques tardaban ~15 s en salir la primera vez). Mismo patrón que la ficha en Android.
        if blocks.isEmpty, let cached = container.getBlocks.cached(schoolId: school.id), !cached.isEmpty {
            blocks = cached
        }
        // Si la red falla y no hay copia guardada llega [] : no se borran las piedras que ya se veían.
        let loaded = await loadBlocksOnlineOrOffline(school: school)
        if !loaded.isEmpty || blocks.isEmpty { blocks = loaded }
        guard let selectedId else { return nil }
        return blocks.first(where: { $0.id == selectedId })
    }

    /// Carga los bloques (piedras/parkings/zonas) por red; si la red falla o no
    /// devuelve nada (offline), cae al snapshot guardado `loadOffline` para que
    /// el mapa, las piedras y sus vías salgan igual sin internet. Las fotos las
    /// resuelve `TopoPhotoView` desde `ImageCache`.
    private func loadBlocksOnlineOrOffline(school: School) async -> [Block] {
        // Un reintento corto ante un fallo puntual de red. La CAUSA de "salía
        // sin bloques la 1ª vez y bien al reentrar" (2026-08-13) era que el
        // cliente HTTP esperaba SIN LÍMITE a que Firebase diera el token,
        // incluso en rutas públicas que no lo necesitan; está arreglada en la
        // capa compartida (TOKEN_WAIT_MS en ApiHttpClient), así que esto ya
        // solo cubre un fallo de red de verdad.
        var fetched = try? await container.getBlocks.invoke(schoolId: school.id)
        if fetched == nil || fetched!.isEmpty {
            try? await Task.sleep(nanoseconds: 400_000_000)
            fetched = try? await container.getBlocks.invoke(schoolId: school.id)
        }
        if let online = fetched, !online.isEmpty {
            // Si el sitio está guardado offline, refresca su snapshot con lo recién
            // bajado (bloques + fotos) para que SIN conexión no se vea lo viejo tras
            // una modificación. Forecast nil = no se toca el ya cacheado.
            if let repo = container.savedSchools,
               (try? await repo.loadOffline(id: school.id)) != nil {
                try? await repo.saveOffline(school: school, blocks: online, forecast: nil)
                // Fotos en SEGUNDO PLANO: antes se esperaba a bajarlas todas antes de pintar los bloques.
                let urls = FotosDeEscuela.shared.urlsParaGuardar(blocks: online)
                Task.detached(priority: .utility) { await ImageCache.prefetch(urls) }
            }
            return online
        }
        // Sin red (o sin bloques en la respuesta): tira del snapshot offline.
        if let repo = container.savedSchools,
           let snap = try? await repo.loadOffline(id: school.id) {
            return snap.blocks.map { repo.toBlock(entity: $0, lines: snap.lines, faces: snap.faces) }
        }
        return []
    }
}
