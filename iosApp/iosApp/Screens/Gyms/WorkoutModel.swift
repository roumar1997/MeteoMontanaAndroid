import SwiftUI
import Shared

/// Lo que ya hubiera ese día: trayéndolo, a mano, o existe y no se ha podido traer (guardar encima lo borraría).
enum DayLoad { case loading, ready, missing }

/// Un bloque de board tal como está en el formulario.
struct BoardInput: Equatable {
    let board: BoardKind
    let grade: String
    let angle: Int?
    let name: String
    let reps: Int
    let attempts: Int?
}

/// Apuntar un entreno: lo hecho un día en un rocódromo (o en boards sin rocódromo). Primero se guarda en el móvil y luego
/// se sube. Gemelo de `WorkoutViewModel.kt`; las cuentas salen de shared.
@MainActor
final class WorkoutModel: ObservableObject {
    /// Lo apuntado: lo que ya había más lo que se va añadiendo.
    @Published private(set) var log = BoardLog(ascents: [], problems: [])
    /// Lo que ya había guardado al abrir ese día.
    @Published private(set) var saved = BoardLog(ascents: [], problems: [])
    @Published private(set) var saving = false
    @Published private(set) var load = DayLoad.ready
    @Published private(set) var failure: String?
    /// Nombres parecidos al que se escribe: los propios y los de todas las personas.
    @Published private(set) var suggestions: [BoardProblemSuggestion] = []
    /// El bloque que se edita; nil si se apunta uno nuevo o si ese día aún no se ha podido traer.
    @Published private(set) var editing: BoardEntry?

    /// Sin rocódromo: tablero de casa o da igual dónde.
    static let noGym = GymSession.companion.NO_GYM

    private struct Place: Equatable { let gymId: Int64; let day: Kotlinx_datetimeLocalDate }
    private var place: Place?
    private var suggesting: Task<Void, Never>?
    private var loading: Task<Void, Never>?
    private let c = AppDependencies.shared.container.gyms

    var total: Int { log.ascents.reduce(0) { $0 + Int($1.count) } }
    /// Ya había algo: dejarlo a cero borra el entreno.
    var hadAscents: Bool { !saved.ascents.isEmpty }

    /// Abre ese día en ese rocódromo. Si había algo escrito, se lleva consigo.
    func open(gymId: Int64, day: Date) {
        let to = GymDates.local(day)
        let from = place
        if let from, from.gymId == gymId, from.day == to { return }
        let opened = Place(gymId: gymId, day: to)
        place = opened
        let there = onPhone(opened)
        log = from.map { WorkoutDraft.shared.carry(current: log, loaded: saved, target: there, keepBlocks: $0.gymId == gymId) } ?? there
        saved = there
        failure = nil
        suggestions = []
        loading?.cancel()
        load = .loading
        loading = Task { await fetch(opened) }
    }

    private func onPhone(_ p: Place) -> BoardLog {
        let session = c.gymTraining.session(gymId: p.gymId, date: p.day)
        return BoardLog(ascents: session?.ascents ?? [], problems: session?.boardProblems ?? [])
    }

    /// Trae lo que ya hubiera ese día y le suma lo que se haya escrito mientras.
    private func fetch(_ p: Place) async {
        load = .loading
        let ready = (try? await c.gymTraining.loadDay(gymId: p.gymId, date: p.day))?.boolValue ?? false
        guard place == p, !Task.isCancelled else { return }
        guard ready else { load = .missing; return }
        let there = onPhone(p)
        log = WorkoutDraft.shared.carry(current: log, loaded: saved, target: there, keepBlocks: true)
        saved = there
        load = .ready
    }

    /// Si ese día no está en este móvil, se trae.
    func openEntry(_ entry: BoardEntry) async {
        editing = c.gymTraining.boardEntry(entry: entry)
        guard editing == nil else { return }
        load = .loading
        editing = try? await c.gymTraining.loadBoardEntry(entry: entry)
        load = editing == nil ? .missing : .ready
    }

    func adjust(_ key: String, _ delta: Int) {
        let next = GymTraining.shared.adjust(ascents: log.ascents, key: key, delta: Int32(delta))
        log = BoardLog(ascents: next, problems: BoardProblems.shared.prune(problems: log.problems, ascents: next))
        failure = nil
    }

    func addBoard(_ b: BoardInput) {
        clearSuggestions()
        log = Self.plus(log, b)
        failure = nil
    }

    private static func plus(_ log: BoardLog, _ b: BoardInput) -> BoardLog {
        BoardLogging.shared.add(log: log, board: b.board, grade: b.grade, angle: AttemptsBridge.kotlin(b.angle), name: b.name, reps: Int32(b.reps),
                                attempts: AttemptsBridge.kotlin(b.attempts))
    }

    /// Al escribir el nombre: al instante lo que ya se usó y, tras una pausa corta, también lo de todas las personas.
    func nameChanged(_ board: BoardKind, _ text: String) {
        suggesting?.cancel()
        guard BoardProblemRepeats.shared.nameKey(name: text).count >= Int(BoardProblemRepeats.shared.SUGGEST_MIN_CHARS) else { suggestions = []; return }
        suggestions = c.searchBoardProblems.local(board: board, query: text)
        suggesting = Task {
            try? await Task.sleep(nanoseconds: 250_000_000)
            guard !Task.isCancelled else { return }
            // Sin red se quedan las propias.
            if let found = try? await c.searchBoardProblems.search(board: board, query: text), !Task.isCancelled { suggestions = found }
        }
    }

    func clearSuggestions() {
        suggesting?.cancel()
        suggestions = []
    }

    /// Guarda lo apuntado y también la vía (`route`, su clave) y el bloque que se estaban poniendo. Si falla, nada cambia.
    func save(route: String?, board: BoardInput?, onDone: @escaping () -> Void) {
        guard let place else { return }
        run(onDone) { [self] in
            // Nunca encima de un día que no se ha podido traer: se espera a que llegue o se intenta otra vez.
            await loading?.value
            if load != .ready { await fetch(place) }
            guard load == .ready, self.place == place else { return false }
            let withRoute = route.map { BoardLog(ascents: GymTraining.shared.adjust(ascents: log.ascents, key: $0, delta: 1), problems: log.problems) } ?? log
            let all = board.map { Self.plus(withRoute, $0) } ?? withRoute
            // Hoy se da de alta también la visita; si no hay red, ya se subirá con el entreno.
            if place.gymId != Self.noGym, !all.ascents.isEmpty, place.day == c.gymTraining.today() {
                _ = try? await c.recordGymSession.execute(gymId: place.gymId, source: .manual)
            }
            if !all.ascents.isEmpty || hadAscents {
                _ = try await c.gymTraining.saveAscents(gymId: place.gymId, date: place.day, ascents: all.ascents, boardProblems: all.problems)
            }
            return true
        }
    }

    func saveEntry(_ entry: BoardEntry, day: Date, _ b: BoardInput, onDone: @escaping () -> Void) {
        run(onDone) { [self] in
            try await c.gymTraining.editBoardEntry(entry: entry, date: GymDates.local(day), grade: b.grade, angle: AttemptsBridge.kotlin(b.angle),
                                                   name: b.name, reps: Int32(b.reps), attempts: AttemptsBridge.kotlin(b.attempts)).boolValue
        }
    }

    func deleteEntry(_ entry: BoardEntry, onDone: @escaping () -> Void) {
        run(onDone) { [self] in try await c.gymTraining.deleteBoardEntry(entry: entry).boolValue }
    }

    func dismissFailure() { failure = nil }

    /// Solo se cierra si se ha guardado; `action` devuelve false si ese día no se ha podido traer.
    private func run(_ onDone: @escaping () -> Void, _ action: @escaping () async throws -> Bool) {
        guard !saving else { return }
        saving = true
        failure = nil
        Task {
            defer { saving = false }
            do {
                if try await action() { onDone() } else { failure = L("wk_not_here") }
            } catch {
                failure = ErrorPresenter.friendly(error, fallback: L("dy_failed"))
            }
        }
    }
}
