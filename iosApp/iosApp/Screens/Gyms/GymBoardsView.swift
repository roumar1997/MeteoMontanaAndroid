import SwiftUI
import Shared

extension BoardKind: Identifiable { public var id: String { wire } }

/// Los tableros de una persona. Un bloque de Kilter es el mismo en cualquier sala: por eso van todos juntos, sin
/// rocódromo. Gemela de `BoardsScreen.kt`.
struct GymBoardsView: View {
    let uid: String?
    @StateObject private var gym = ProfileClimbModel()
    @State private var adding: BoardKind?
    @State private var nav: ProfileRoute?

    var body: some View {
        let items = GymBreakdown.shared.filter(items: gym.summary.items, filter: .boards)
        let count = Int(GymBreakdown.shared.boardCount(items: items))
        FullListPage(title: L("pf_boards"), onRefresh: { await gym.load(uid: uid) }) {
            if !gym.loaded && count == 0 { ProgressView().tint(Cumbre.terra).padding(.top, 60) } else if count == 0 && !gym.summaryKnown {
                LoadNotice(loading: false, error: L("gp_load_failed")) { await gym.load(uid: uid) }
            } else if uid != nil && count == 0 {
                EmptyNotice(icon: "square.grid.2x2", title: L("bd_empty"), note: L("bd_empty_other"))
            } else {
                SheetNote(count == 1 ? L("bd_lead_one") : L("bd_lead_other", count)).frame(maxWidth: .infinity, alignment: .leading).padding(4)
                ForEach(BoardStyle.all) { kind in
                    let mine = GymAscentKeys.shared.boards(list: items, board: kind)
                    if uid == nil || !mine.isEmpty { BoardCard(kind: kind, items: mine, onAdd: uid == nil ? { adding = kind } : nil) { nav = .board(kind, uid: uid) } }
                }
            }
        }
        .profileRoutes($nav)
        .task { await gym.load(uid: uid) }
        .sheet(item: $adding) { kind in BoardBlockPage(kind: kind, entry: nil) { Task { await gym.load(uid: uid) } }.risen() }
    }
}

/// Un tablero: su cara arriba con el «+» y, debajo, cuánto se ha hecho y de qué grados.
private struct BoardCard: View {
    let kind: BoardKind
    let items: [GymAscent]
    let onAdd: (() -> Void)?
    let onOpen: () -> Void

    var body: some View {
        let count = items.reduce(0) { $0 + Int($1.count) }
        Button(action: onOpen) {
            VStack(spacing: 0) {
                BoardFace(board: kind).frame(height: 104)
                VStack(spacing: 9) {
                    HStack(spacing: 10) {
                        Text(BoardStyle.name(kind)).font(Cumbre.serif(20, .bold)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
                        Text(count == 0 ? L("bd_empty") : LP("pf_boulders_count", count)).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                        GradePill(grade: GymBreakdown.shared.maxGrade(items: items))
                    }
                    ShareStrip(items: items) { _ in nil }
                }
                .padding(.horizontal, 14).padding(.vertical, 12)
            }
            .clipShape(RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous)).floatingCard().contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .overlay(alignment: .topTrailing) {
            if let onAdd {
                Button(action: onAdd) {
                    Image(systemName: "plus").font(.system(size: 19, weight: .semibold)).foregroundStyle(Color(hex: 0x1C1C1A)).frame(width: 44, height: 44).background(.white, in: Circle())
                }
                .buttonStyle(.plain).padding(8).accessibilityLabel(L("bd_add_in", BoardStyle.name(kind)))
            }
        }
        .padding(.bottom, 10)
    }
}

/// El formulario abierto: para uno nuevo (`entry` nil) o para corregir uno.
private struct BoardForm: Identifiable {
    let entry: BoardEntry?
    let id = UUID()
}

private struct OpenBlock: Identifiable {
    let row: BoardBlockRow
    var id: String { "\(row.grade)|\(row.name ?? "")" }
}

/// Un tablero por dentro: sus números, los filtros y cada bloque.
struct GymBoardView: View {
    let kind: BoardKind
    let uid: String?
    @StateObject private var gym = ProfileClimbModel()
    @State private var angle: Int?
    @State private var grade: String?
    @State private var query = ""
    @State private var open: OpenBlock?
    @State private var form: BoardForm?

    private var own: Bool { uid == nil }

    var body: some View {
        let s = gym.summary
        let items = GymAscentKeys.shared.boards(list: s.items, board: kind)
        FullListPage(title: BoardStyle.name(kind), onRefresh: { await gym.load(uid: uid) }) {
            BoardHero(kind: kind, summary: s, items: items)
            if items.isEmpty {
                if !gym.loaded { ProgressView().tint(Cumbre.terra).padding(.top, 40) } else if !gym.summaryKnown {
                    LoadNotice(loading: false, error: L("gp_load_failed")) { await gym.load(uid: uid) }
                } else { EmptyNotice(icon: "square.grid.2x2", title: L("bd_empty"), note: L(own ? "bd_empty_note" : "bd_empty_other")) }
            } else {
                BoardFilters(kind: kind, items: items, angle: $angle, grade: $grade, query: $query)
                blocks(s)
            }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if own {
                WideButton(L("bd_add"), icon: "plus") { form = BoardForm(entry: nil) }
                    .padding(.horizontal, Floating.side).padding(.vertical, 10).background(Cumbre.bg.ignoresSafeArea())
                    .overlay(alignment: .top) { Rectangle().fill(Cumbre.rule).frame(height: 1) }
            }
        }
        .assistantRoom(hidden: own)
        .task { await gym.load(uid: uid) }
        .sheet(item: $open) { o in
            BlockSheet(row: o.row, summary: s, own: own, angle: angle, onEdit: { entry in
                open = nil
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { form = BoardForm(entry: entry) }
            }, onDeleted: { Task { await gym.load(uid: uid) } })
        }
        .sheet(item: $form) { f in BoardBlockPage(kind: kind, entry: f.entry) { Task { await gym.load(uid: uid) } }.risen() }
    }

    @ViewBuilder private func blocks(_ s: GymSummary) -> some View {
        let found = BoardBlocks.shared.rows(summary: s, board: kind, angle: AttemptsBridge.kotlin(angle), query: query.trimmingCharacters(in: .whitespaces))
        let rows = BoardGrades.shared.filter(rows: found, grade: grade)
        if rows.isEmpty { EmptyNotice(icon: "magnifyingglass", title: L("dy_nothing_match")) }
        ListCard(rows: rows, id: { "\($0.grade)|\($0.name ?? "")" }, header: { FieldTitle(LP("pf_boulders_count", Int(BoardBlocks.shared.total(rows: rows)))) }, row: { r in
            BlockLine(r: r) { open = OpenBlock(row: r) }
        })
    }
}

private struct BoardHero: View {
    let kind: BoardKind
    let summary: GymSummary
    let items: [GymAscent]

    var body: some View {
        let flash = BoardBlocks.shared.rows(summary: summary, board: kind, angle: nil, query: "").flatMap { $0.days }
            .filter { AttemptsBridge.isFlash($0.attempts?.intValue) }.reduce(0) { $0 + Int($1.reps) }
        VStack(spacing: 0) {
            BoardFace(board: kind).frame(height: 150)
                // Se oscurece por abajo para que el nombre se lea sobre cualquier pared.
                .overlay { LinearGradient(stops: [.init(color: .clear, location: 0.35), .init(color: .black.opacity(0.72), location: 1)], startPoint: .top, endPoint: .bottom) }
                .overlay(alignment: .bottomLeading) { Text(BoardStyle.name(kind)).font(Cumbre.serif(26, .bold)).foregroundStyle(.white).padding(14) }
            HStack(spacing: 0) {
                stat("\(items.reduce(0) { $0 + Int($1.count) })", L("bd_blocks"))
                stat(GymBreakdown.shared.maxGrade(items: items)?.uppercased() ?? "—", L("bd_max"))
                stat("\(flash)", L("bd_flash"))
            }
            .padding(.vertical, 12)
        }
        .clipShape(RoundedRectangle(cornerRadius: Floating.cardRadius, style: .continuous)).floatingCard().padding(.bottom, 10)
    }

    private func stat(_ value: String, _ label: String) -> some View {
        VStack(spacing: 2) {
            Text(value).font(Cumbre.serif(22, .bold)).foregroundStyle(Cumbre.ink)
            Text(label).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2)
        }
        .lineLimit(1).minimumScaleFactor(0.7).frame(maxWidth: .infinity).accessibilityElement(children: .combine)
    }
}

private struct BoardFilters: View {
    let kind: BoardKind
    let items: [GymAscent]
    @Binding var angle: Int?
    @Binding var grade: String?
    @Binding var query: String

    var body: some View {
        let angles = BoardAngles.shared.counts(items: items, board: kind).map { (angle: $0.first?.intValue ?? 0, n: $0.second?.intValue ?? 0) }
        let grades = Array(BoardGrades.shared.slices(items: BoardAngles.shared.filter(items: items, board: kind, angle: AttemptsBridge.kotlin(angle))).map { $0.grade }.reversed())
        VStack(alignment: .leading, spacing: 8) {
            if !angles.isEmpty {
                FieldTitle(L("bd_angle"))
                strip {
                    ChoicePill(L("dy_count", L("bd_angle_all"), items.reduce(0) { $0 + Int($1.count) }), angle == nil) { pick(nil) }
                    ForEach(angles, id: \.angle) { a in ChoicePill(L("dy_count", "\(a.angle)°", a.n), angle == a.angle) { pick(angle == a.angle ? nil : a.angle) } }
                }
            }
            FieldTitle(L("bd_grade"))
            strip {
                ChoicePill(L("bd_grade_all"), grade == nil) { grade = nil }
                ForEach(grades, id: \.self) { g in
                    GradeFilterPill(grade: g, label: g.uppercased(), selected: BoardGrades.shared.isSelected(selected: grade, grade: g)) { grade = BoardGrades.shared.toggle(selected: grade, tapped: g) }
                }
            }
            GymSearchInput(hint: L("bd_search", BoardStyle.name(kind)), text: $query)
        }
        .padding(.bottom, 10)
    }

    /// Cada inclinación tiene sus grados: al cambiarla se quita el elegido.
    private func pick(_ a: Int?) { angle = a; grade = nil }

    private func strip<C: View>(@ViewBuilder _ content: () -> C) -> some View {
        ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: 6) { content() } }
    }
}

/// Un bloque (o los sin nombre de un grado): cuántos días, el último y si salió al flash.
private struct BlockLine: View {
    let r: BoardBlockRow
    let onTap: () -> Void
    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 12) {
                GradePill(grade: r.grade)
                TwoLines(r.name ?? L("bd_unnamed"), [r.dates.count > 1 ? LP("bd_days", r.dates.count) : nil, shortDay(r.lastDate)].compactMap { $0 }.joined(separator: " · "))
                TriesNote(attempts: r.bestAttempts?.intValue)
                if r.reps > 1 { Text("×\(r.reps)").font(.system(size: 14, weight: .bold)).foregroundStyle(Cumbre.ink) }
                MenuChevron()
            }
            .padding(.vertical, 6).frame(minHeight: 54).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private struct TriesNote: View {
    let attempts: Int?
    var body: some View {
        if AttemptsBridge.isFlash(attempts) { FlashBadge() } else if let attempts { Text(attemptsText(attempts)).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2) }
    }
}

/// Cada día que se hizo un bloque; en el mío, cada uno se corrige o se borra.
private struct BlockSheet: View {
    let row: BoardBlockRow
    let summary: GymSummary
    let own: Bool
    let angle: Int?
    let onEdit: (BoardEntry) -> Void
    let onDeleted: () -> Void
    @StateObject private var vm = WorkoutModel()
    @State private var picked: Int?
    @State private var deleting: DayPick?
    @Environment(\.dismiss) private var dismiss

    private struct DayPick: Identifiable { let id: Int }

    var body: some View {
        FloatingSheet(title: row.name ?? L("bd_unnamed"), subtitle: subtitle) {
            VStack(spacing: 0) {
                ForEach(Array(row.days.enumerated()), id: \.offset) { i, d in
                    if i > 0 { RowRule() }
                    line(i, d)
                    if picked == i {
                        VStack(spacing: 0) {
                            MenuRow(icon: "pencil", label: L("bd_edit")) { onEdit(entry(d)) }
                            MenuRow(icon: "trash", label: L("bd_delete"), tint: Cumbre.bad, labelColor: Cumbre.bad, action: { deleting = DayPick(id: i) }, trailing: { EmptyView() })
                        }
                        .padding(.leading, 10)
                    }
                }
                if let failure = vm.failure { SheetNote(failure) }
            }
        }
        .sheet(item: $deleting) { p in
            ConfirmSheet(title: L("bd_delete"), text: L("bd_delete_note"), confirm: L("dy_delete_yes")) {
                vm.deleteEntry(entry(row.days[p.id])) { onDeleted(); dismiss() }
            }
        }
    }

    private func entry(_ d: BoardBlockDay) -> BoardEntry { BoardEditing.shared.entry(row: row, day: d, angleFilter: AttemptsBridge.kotlin(angle)) }

    private var subtitle: String {
        let best = row.bestAttempts.map { AttemptsBridge.isFlash($0.intValue) ? L("bd_at_flash") : L("bd_best", attemptsText($0.intValue)) }
        return [BoardStyle.name(row.board), row.grade.uppercased(), LP("bd_times", Int(row.reps)), best].compactMap { $0 }.joined(separator: " · ")
    }

    private func line(_ i: Int, _ d: BoardBlockDay) -> some View {
        let place = d.gymId == WorkoutModel.noGym ? L("bd_no_gym") : summary.byGym.first { $0.gymId == d.gymId }?.name ?? ""
        return Button { picked = picked == i ? nil : i } label: {
            HStack(spacing: 10) {
                TwoLines(fullDay(d.date), place)
                TriesNote(attempts: d.attempts?.intValue)
                if d.reps > 1 { Text("×\(d.reps)").font(.system(size: 14, weight: .bold)).foregroundStyle(Cumbre.ink) }
                if own { Image(systemName: "ellipsis").font(.system(size: 16)).foregroundStyle(Cumbre.ink2).accessibilityLabel(L("dy_more", fullDay(d.date))) }
            }
            .padding(.vertical, 6).frame(minHeight: 52).contentShape(Rectangle())
        }
        .buttonStyle(.plain).disabled(!own)
    }
}
