import SwiftUI
import Shared

/// Dónde se ha entrenado: sin elegir todavía, en un rocódromo o en un board de casa.
private enum WorkoutPlace {
    case unknown, solo
    case at(Gym)
}

private enum WorkoutTab: Hashable { case blocks, routes, boards }

/// Apuntar un entreno: qué día, dónde y qué se ha hecho. Sin `gym` sale puesto mi rocódromo, si tengo. Guardar apunta
/// también la vía o el bloque de board que haya a medio poner. Gemela de `WorkoutPage.kt`. Se abre con `fullScreenCover`.
struct WorkoutPage: View {
    var onSaved: () -> Void = {}
    @StateObject private var vm = WorkoutModel()
    @StateObject private var home = HomeGymModel()
    @State private var chosen: WorkoutPlace
    @State private var day: Date
    @State private var picking = false
    @State private var tab = WorkoutTab.blocks
    @State private var route = RouteDraft()
    @State private var board = BoardDraft(.kilter)
    @Environment(\.dismiss) private var dismiss

    init(gym: Gym? = nil, day: Date = Date(), onSaved: @escaping () -> Void = {}) {
        self.onSaved = onSaved
        _chosen = State(initialValue: gym.map(WorkoutPlace.at) ?? .unknown)
        _day = State(initialValue: day)
    }

    private var place: WorkoutPlace {
        if case .unknown = chosen, let mine = home.current { return .at(mine) }
        return chosen
    }
    private var gymId: Int64? {
        switch place {
        case .at(let g): return g.id
        case .solo: return WorkoutModel.noGym
        case .unknown: return nil
        }
    }
    private var ascents: [GymAscent] { vm.log.ascents }
    private var onBoards: [GymAscent] { GymBreakdown.shared.filter(items: ascents, filter: .boards) }

    var body: some View {
        let total = vm.total + (route.key == nil ? 0 : 1) + (board.input?.reps ?? 0)
        FullPage(title: L("gv_log"), onClose: { dismiss() }, actions: { EmptyView() }, content: {
            AscentWhen(day: $day).frame(maxWidth: .infinity, alignment: .leading)
            placeRow
            what
            LoadNote(load: vm.load)
            if let failure = vm.failure { SheetNote(L("dy_save_failed", failure)) }
        }, footer: {
            WideButton(total == 0 && vm.hadAscents ? L("wk_remove_all") : (total > 0 ? L("wk_save_n", total) : L("dy_save")),
                       enabled: gymId != nil && !vm.saving && (total > 0 || vm.hadAscents)) {
                vm.save(route: route.key, board: board.input) { board.next(); onSaved(); dismiss() }
            }
        })
        .task { await home.load() }
        .onChange(of: opened, initial: true) { _, _ in if let gymId { vm.open(gymId: gymId, day: day) } }
        .interactiveDismissDisabled(vm.saving || route.key != nil || board.input != nil)
        .sheet(isPresented: $picking) {
            GymPickerPage(onPick: { chosen = .at($0) }, onSoloBoard: { chosen = .solo }).risen()
        }
    }

    /// Cambia al elegir otro sitio u otro día.
    private var opened: String { "\(gymId.map(String.init) ?? "")|\(IsoDay.text(day))" }

    private var placeRow: some View {
        MenuCard {
            switch place {
            case .at(let g): MenuRow(icon: "house", label: g.name, detail: g.city.nilIfBlank) { picking = true }
            case .solo: MenuRow(icon: "square.grid.2x2", label: L("wk_solo"), detail: L("wk_solo_detail")) { picking = true }
            case .unknown: MenuRow(icon: "house", label: L("wk_pick"), detail: L("wk_pick_detail")) { picking = true }
            }
        }
    }

    @ViewBuilder private var what: some View {
        switch place {
        case .at(let gym):
            FloatingSegmented(segments: [
                FloatingSegment(.blocks, label("pf_boulders", GymAscentKeys.shared.blocks(list: ascents))),
                FloatingSegment(.routes, label("pf_routes", GymAscentKeys.shared.routes(list: ascents))),
                FloatingSegment(.boards, label("pf_boards", onBoards))
            ], selected: tab) { tab = $0 }
            switch tab {
            case .blocks: BlockFields(gym: gym, ascents: ascents, adjust: vm.adjust)
            case .routes:
                RouteFields(d: $route)
                addMore(route.key != nil) {
                    if let key = route.key { vm.adjust(key, 1) }
                    route.grades = []
                }
                AddedCard(items: GymAscentKeys.shared.routes(list: ascents), log: vm.log, adjust: vm.adjust)
            case .boards: boards
            }
        case .solo: boards
        case .unknown: EmptyNotice(icon: "house", title: L("wk_where"), note: L("wk_where_note"))
        }
    }

    @ViewBuilder private var boards: some View {
        BoardFields(d: $board, vm: vm)
        addMore(board.input != nil) {
            if let input = board.input { vm.addBoard(input) }
            board.next()
        }
        AddedCard(items: onBoards, log: vm.log, adjust: vm.adjust)
    }

    private func addMore(_ enabled: Bool, _ action: @escaping () -> Void) -> some View {
        WideButton(L("wk_add_more"), look: .soft, enabled: enabled, icon: "plus", action: action).padding(.top, 4)
    }

    private func label(_ key: String, _ items: [GymAscent]) -> String {
        let n = items.reduce(0) { $0 + Int($1.count) }
        return n > 0 ? L("dy_count", L(key), n) : L(key)
    }
}

/// Mientras llega lo que ya había ese día, o si no se ha podido traer.
private struct LoadNote: View {
    let load: DayLoad
    var body: some View {
        switch load {
        case .loading: SheetNote(L("pf_loading"))
        case .missing: SheetNote(L("wk_day_missing"))
        case .ready: EmptyView()
        }
    }
}

/// Un solo bloque de un tablero, sin rocódromo; o, con `entry`, el de un día que se corrige.
struct BoardBlockPage: View {
    let kind: BoardKind
    let entry: BoardEntry?
    let onSaved: () -> Void
    @StateObject private var vm = WorkoutModel()
    @State private var day: Date
    @State private var draft: BoardDraft
    @Environment(\.dismiss) private var dismiss

    init(kind: BoardKind, entry: BoardEntry?, onSaved: @escaping () -> Void) {
        self.kind = kind
        self.entry = entry
        self.onSaved = onSaved
        _day = State(initialValue: entry.flatMap { IsoDay.date($0.date) } ?? Date())
        _draft = State(initialValue: BoardDraft(kind))
    }

    var body: some View {
        FullPage(title: L(entry == nil ? "bd_add_in" : "bd_edit_in", BoardStyle.name(kind)), onClose: { dismiss() }, actions: { EmptyView() }, content: {
            if entry == nil { SheetNote(L("wk_solo_lead")) }
            AscentWhen(day: $day).frame(maxWidth: .infinity, alignment: .leading)
            BoardFields(d: $draft, vm: vm, fixed: true)
            LoadNote(load: vm.load)
            if let failure = vm.failure { SheetNote(L("dy_save_failed", failure)) }
        }, footer: {
            WideButton(L(vm.saving ? "dy_saving" : "dy_save"), enabled: draft.input != nil && !vm.saving && (entry == nil || vm.editing != nil)) { save() }
        })
        .interactiveDismissDisabled(vm.saving || (entry == nil && draft.input != nil))
        .task {
            guard let entry, vm.editing == nil else { return }
            await vm.openEntry(entry)
            if let found = vm.editing { draft.fill(found) } else { draft.fill(entry) }
        }
        .onChange(of: IsoDay.text(day), initial: true) { _, _ in if entry == nil { vm.open(gymId: WorkoutModel.noGym, day: day) } }
    }

    private func save() {
        guard let input = draft.input else { return }
        if entry == nil {
            vm.save(route: nil, board: input) { draft.next(); onSaved(); dismiss() }
        } else if let editing = vm.editing {
            vm.saveEntry(editing, day: day, input) { onSaved(); dismiss() }
        }
    }
}

/// «+ Entreno» del perfil.
struct LogWorkoutPill: View {
    var onSaved: () -> Void = {}
    @State private var open = false
    var body: some View {
        FloatingAction(label: L("pf_workout"), icon: "plus") { open = true }
            .sheet(isPresented: $open) { WorkoutPage(onSaved: onSaved).risen() }
    }
}
