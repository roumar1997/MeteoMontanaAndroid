import SwiftUI
import Shared

// ViewModel del mapa de escuela — extraído de SchoolMapSection (894 líneas y
// ~25 @State sueltos, auditoría 2026-07-19): aquí viven los DATOS (bloques,
// flag admin, capas, sectores colapsados, buscador); en la vista queda solo
// cámara/gestos/hojas, que es lo intrínsecamente visual. Los workarounds de
// ciclo de vida de MapLibre NO se tocan (frágiles por naturaleza, no por deuda).
@MainActor
final class SchoolMapViewModel: ObservableObject {
    // Inyección por init con default (regla para VMs NUEVOS, auditoría
    // 2026-07-19): en la app no cambia nada; en un test se le pasa un
    // container con fakes y el VM por fin se puede testear.
    private let container: IosDependencyContainer
    init(container: IosDependencyContainer = AppDependencies.shared.container) {
        self.container = container
    }

    @Published var blocks: [Block] = []
    @Published var isAdmin = false
    /// Capas ocultas por la botonera (BLOCK/PARKING/ZONE).
    @Published var hiddenTypes: Set<String> = []
    /// Zonas (sectores) con sus piedras plegadas.
    @Published var collapsedSectors: Set<String> = []
    @Published var searchQuery = ""
    @Published var searchHighlight: String?

    func loadAdminFlag() async {
        var profile = try? await container.getMyProfile.invoke()
        if profile == nil {
            try? await Task.sleep(nanoseconds: 400_000_000)
            profile = try? await container.getMyProfile.invoke()
        }
        isAdmin = profile?.isAdmin ?? false
    }

    func toggleLayer(_ type: String) {
        if hiddenTypes.contains(type) { hiddenTypes.remove(type) } else { hiddenTypes.insert(type) }
    }

    struct SearchHit {
        let id: String; let label: String; let sub: String; let viaName: String?; let block: Block
        /// Para pintar el grado partido por altura: la vía (nil si el resultado es una piedra), su nombre y su grado.
        var lineId: String? = nil
        var name: String = ""
        var grade: String? = nil
    }
    func searchHits(_ q: String) -> [SearchHit] {
        var out: [SearchHit] = []
        for b in blocks where b.type.uppercased() == "BLOCK" {
            for l in b.lines where l.name.localizedCaseInsensitiveContains(q) {
                let grade = (l.grade?.isEmpty == false) ? " · \(l.grade!)" : ""
                out.append(SearchHit(id: l.id, label: l.name + grade, sub: b.name, viaName: l.name, block: b,
                                     lineId: l.id, name: l.name, grade: l.grade))
            }
            if b.name.localizedCaseInsensitiveContains(q) {
                out.append(SearchHit(id: b.id, label: b.name, sub: lineCount(b.lines.count, b.discipline), viaName: nil, block: b))
            }
        }
        return Array(out.prefix(8))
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
