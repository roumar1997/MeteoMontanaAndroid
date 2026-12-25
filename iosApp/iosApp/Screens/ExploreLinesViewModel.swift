import Foundation
import Shared

/// Lo que la pestaña «Vías/Bloques» toma de la lista de Escuelas: filtros comunes (estilo, roca, distancia), dónde
/// estás y la nota de cada escuela (para «Mejores condiciones»). Lo pasa la vista: ningún ViewModel depende del otro.
struct ExploreContext: Equatable {
    var style: String? = nil
    var rocks: [String] = []
    var maxDistanceKm: Double? = nil
    var lat: Double? = nil
    var lon: Double? = nil
    /// Nota de HOY o del tramo de días elegido, por escuela.
    var scoreBySchool: [String: Int] = [:]

    /// Lo que se manda al servidor (sin las notas, que solo reordenan).
    fileprivate var request: ExploreContext { var c = self; c.scoreBySchool = [:]; return c }
}

/// Pestaña «Vías/Bloques» de Escuelas (docs/BLOCK_SEARCH_DESIGN.md §4/§8): grado, orientación, ALTURA y QUÉ BUSCAS, orden,
/// resultados agrupados por escuela o en lista. Separado de `SchoolListViewModel` (lista de escuelas) el 2026-11-05:
/// cada uno con una sola razón para cambiar. Mismo nombre y reparto en Android.
@MainActor
final class ExploreLinesViewModel: ObservableObject {
    enum Tab: String { case schools, blocks }
    enum Sort: CaseIterable {
        case distance, bestConditions, mostRepeated
        var label: String {
            switch self {
            case .distance: return L("fl_sort_near")
            case .bestConditions: return L("fl_sort_score")
            case .mostRepeated: return L("fl_sort_repeated")
            }
        }
    }

    private let exploreLines: ExploreLinesUseCase
    init(container: IosDependencyContainer = AppDependencies.shared.container) {
        exploreLines = container.exploreLines
    }

    @Published var tab: Tab = .schools { didSet { search() } }
    /// Se recuerda el último grado usado (Álvaro: «que se te queden guardados los últimos que has utilizado»).
    @Published var grades = GradeSpan(from: UserDefaults.standard.string(forKey: ExploreLinesViewModel.gradeMinKey),
                                      to: UserDefaults.standard.string(forKey: ExploreLinesViewModel.gradeMaxKey)).on(ladder: EXPLORE_GRADE_LADDER) {
        didSet {
            UserDefaults.standard.set(grades.from, forKey: Self.gradeMinKey)
            UserDefaults.standard.set(grades.to, forKey: Self.gradeMaxKey)
            search()
        }
    }
    private static let gradeMinKey = "explore_grade_min"
    private static let gradeMaxKey = "explore_grade_max"
    @Published var orientations: Set<String> = [] { didSet { search() } }
    @Published var sortBy: Sort = .distance { didSet { search() } }
    /// ALTURA: nil = da igual; "TALL" / "SHORT" = las que van bien a gente de esa altura (`BetaQuery`).
    @Published var height: String? = nil { didSet { search() } }
    /// Solo las que tienen vídeo, sea cual sea la altura elegida.
    @Published var withVideo = false { didSet { search() } }
    /// Con altura y sin pedir vídeo: contar solo los encadenes.
    @Published var sendsOnly = false { didSet { search() } }
    @Published var grouped = true
    /// Texto del buscador de la pestaña: filtra lo ya traído, sin volver al servidor.
    @Published var query = "" { didSet { if query != oldValue { arrange() } } }
    private var fetched: [LineSearchHit] = [] { didSet { arrange() } }
    /// Lo que se enseña: lo del servidor que además casa con el texto.
    @Published private(set) var hits: [LineSearchHit] = []
    /// Agrupado por escuela, y la lista seguida, en el orden elegido.
    @Published private(set) var groups: [ExploreGroup] = []
    @Published private(set) var sortedHits: [LineSearchHit] = []
    /// La última búsqueda no llegó: no es lo mismo que «no hay ninguna».
    @Published private(set) var failed = false
    /// Los filtros de lo que hay en pantalla.
    private var shown: LineExploreCriteria?
    @Published private(set) var loading = false
    @Published private(set) var context = ExploreContext()
    var active: Bool { tab == .blocks }

    /// Cambian los filtros comunes, la ubicación o las notas. Solo se pide otra vez si cambia lo que va al servidor.
    func setContext(_ c: ExploreContext) {
        let changed = c.request != context.request
        context = c
        if changed { search() } else { arrange() }
    }

    func retry() { search() }

    func toggleOrientation(_ o: String) { if orientations.contains(o) { orientations.remove(o) } else { orientations.insert(o) } }

    func tapGrade(_ grade: String) { grades = grades.tap(grade: grade, ladder: EXPLORE_GRADE_LADDER) }

    /// Las notas solo cuentan con «Mejor nota»; si no, manda el orden del servidor.
    private func arrange() {
        let scores = sortBy == .bestConditions ? context.scoreBySchool.mapValues { KotlinInt(value: Int32($0)) } : nil
        let matching = LineResults.shared.matching(hits: fetched, query: query)
        hits = matching
        groups = LineRows.shared.bySchool(hits: matching, scores: scores)
        sortedHits = LineRows.shared.sorted(hits: matching, scores: scores)
    }

    /// Quita grado y orientación (sin salir de la pestaña): lo usa el «sin resultados» para empezar de cero.
    func clearCriteria() { grades = GradeSpan(from: nil, to: nil); orientations = [] }

    /// Botón BORRAR de la fila de filtros: además, altura, vídeo y orden por defecto.
    func clearAll() { clearCriteria(); height = nil; withVideo = false; sendsOnly = false; sortBy = .distance }

    private var task: Task<Void, Never>?

    /// Resultado en vivo, sin botón «ver N vías»: espera ~300 ms al último cambio.
    private func search() {
        task?.cancel()
        guard active else { fetched = []; loading = false; return }
        loading = true
        task = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 300_000_000)
            guard let self, !Task.isCancelled else { return }
            let c = self.context
            let criteria = LineExploreCriteria(
                gradeMin: self.grades.from, gradeMax: self.grades.to,
                discipline: c.style.map { $0 == "Bloque" ? "BOULDER" : "ROUTE" },
                rockTypes: c.rocks.isEmpty ? nil : c.rocks,
                schoolIds: nil,
                orientations: self.orientations.isEmpty ? nil : Array(self.orientations),
                lat: c.lat.map { KotlinDouble(double: $0) },
                lon: c.lon.map { KotlinDouble(double: $0) },
                maxDistanceKm: c.maxDistanceKm.map { KotlinDouble(double: $0) },
                // «Mejores condiciones» no lo sabe el servidor (la nota del tiempo vive en la app): se pide por distancia
                // y se reordena en groups/sortedHits. «Más repetidos» SÍ lo ordena el servidor (cuenta los diarios).
                sort: self.sortBy == .mostRepeated ? "MOST_REPEATED" : "DISTANCE",
                offset: 0, withRatings: false, beta: BetaQuery.shared.code(height: self.height, withVideo: self.withVideo, sendsOnly: self.sendsOnly),
                startType: nil, withTopo: false,
                // Siempre: cada resultado enseña quién la ha hecho (por altura) y sus vídeos de beta.
                withRepetitions: true)
            // Una búsqueda cancelada por otra más nueva no escribe nada.
            do {
                let result = try await self.exploreLines.invoke(criteria: criteria)
                guard !Task.isCancelled else { return }
                self.failed = false
                self.shown = criteria
                self.fetched = result
            } catch {
                guard !Task.isCancelled else { return }
                // Lo de unos filtros anteriores no se deja puesto: parecería el resultado de los nuevos.
                self.failed = true
                if self.shown != criteria { self.fetched = [] }
            }
            self.loading = false
        }
    }
}
