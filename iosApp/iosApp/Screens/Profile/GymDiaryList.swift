import SwiftUI
import Shared

/// Lo de rocódromo dentro del diario: todo, bloques, vías o boards; con un grado elegido, cada ascensión suelta de ese
/// grado. Gemelo de `GymDiary.kt`.
struct GymDiaryList: View {
    @ObservedObject var vm: ProfileClimbModel
    let uid: String?
    let go: (ProfileRoute) -> Void
    @State private var filter = AscentFilter.all
    @State private var grades = Set<String>()
    @State private var sorting = false

    private var s: GymSummary { vm.summary }
    private var own: Bool { uid == nil }
    private var order: [AscentFilter] { AscentTabOrder.shared.parse(saved: vm.ascentOrder) }
    private var items: [GymAscent] {
        filter == .all ? GymBreakdown.shared.withoutBoards(items: s.items) : GymBreakdown.shared.filter(items: s.items, filter: filter)
    }

    var body: some View {
        if s.ascents == 0 && GymBreakdown.shared.projectCount(items: s.items) == 0 {
            if vm.loaded {
                EmptyNotice(icon: "house", title: L(vm.summaryKnown ? "dy_gym_empty" : "dy_failed"), note: own && vm.summaryKnown ? L("dy_gym_empty_own") : nil)
                if !vm.summaryKnown { WideButton(L("dy_retry"), look: .soft) { Task { await vm.load(uid: uid) } }.frame(maxWidth: 240) }
            } else { ProgressView().tint(Cumbre.terra).padding(.top, 60) }
        } else {
            filters
            if !grades.isEmpty { loose } else if filter == .boards {
                MenuCard { BoardKindRows(ascents: s.items) { go(.board($0, uid: uid)) } }
            } else { gyms }
        }
    }

    private var filters: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 6) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(AscentTabOrder.shared.tabs(order: order), id: \.self) { f in ChoicePill(ascentFilterLabel(f), filter == f) { filter = f; grades = [] } }
                    }
                }
                if own { FloatingPill(L("dy_order"), leading: "arrow.up.arrow.down", minHeight: 36) { sorting = true } }
            }
            let found = Array(AscentEntries.shared.grades(items: items).reversed())
            if !found.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ChoicePill(L("bd_grade_all"), grades.isEmpty) { grades = [] }
                        ForEach(found, id: \.self) { g in GradeFilterPill(grade: g, label: g.uppercased(), selected: grades.contains(g)) { grades.formSymmetricDifference([g]) } }
                    }
                }
            }
        }
        .padding(.bottom, 10)
        .sheet(isPresented: $sorting) { GymSortSheet(vm: vm) }
    }

    private var loose: some View {
        ListCard(rows: AscentEntries.shared.entries(summary: s, filter: filter, grades: grades, includeBoards: false), id: { "\($0.gymId)\($0.date ?? "")\($0.key)" }) { r in
            GymAscentRow(r: r) { go(r.gymId > 0 ? .gymVisit(r.gymId, uid: uid) : .boards(uid: uid)) }
        }
    }

    @ViewBuilder private var gyms: some View {
        let gyms = GymBreakdown.shared.gymsFilteredWithoutBoards(summary: s, filter: filter)
        let boards = Int(GymBreakdown.shared.boardCount(items: s.items))
        ListCard(rows: gyms, id: { "\($0.gymId)" }) { g in
            GymDiaryRow(gym: g, name: g.name ?? vm.gym(g.gymId)?.name ?? L("pf_gym_unknown"), colorOf: { vm.colorHexFor(gymId: g.gymId, key: $0).flatMap { colorFromHex($0) } }) {
                go(g.gymId > 0 ? .gymVisit(g.gymId, uid: uid) : .boards(uid: uid))
            }
        }
        if filter == .all && boards > 0 {
            MenuCard { MenuRow(icon: "square.grid.2x2", label: L("dy_gym_boards"), detail: "\(boards)") { go(.boards(uid: uid)) } }
        }
        if gyms.isEmpty && !(filter == .all && boards > 0) { EmptyNotice(icon: "house", title: L("dy_gym_nothing_here")) }
    }
}

/// Un rocódromo: cuánto se ha hecho allí, su máximo y el reparto con la escala de esa sala.
private struct GymDiaryRow: View {
    let gym: GymSummaryGym
    let name: String
    let colorOf: (String) -> Color?
    let onTap: () -> Void
    var body: some View {
        Button(action: onTap) {
            VStack(spacing: 8) {
                HStack(spacing: 12) {
                    Image(systemName: "house").font(.system(size: 17)).foregroundStyle(Cumbre.ink2).frame(width: 42, height: 42)
                        .background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 11))
                    TwoLines(name, [LP("gv_ascents", Int(gym.ascents)), gymProjects(gym.items)].compactMap { $0 }.joined(separator: " · "))
                    GradePill(grade: gym.maxGrade)
                    MenuChevron()
                }
                ShareStrip(items: gym.items, colorOf: colorOf)
            }
            .padding(.vertical, 10).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// «2 proyectos»: lo que se está probando se dice aparte, porque no suma en las ascensiones. nil si no hay.
func gymProjects(_ items: [GymAscent]) -> String? {
    let n = Int(GymBreakdown.shared.projectCount(items: items))
    return n > 0 ? LP("gv_projects", n) : nil
}

/// De qué está hecho un total: un tramo por color o grado, de fácil a difícil.
struct ShareStrip: View {
    let items: [GymAscent]
    let colorOf: (String) -> Color?
    var body: some View {
        let parts = GymBreakdown.shared.byColor(items: items).map { (color: colorOf($0.key) ?? Cumbre.rule, n: Int($0.count)) }
            + GymBreakdown.shared.byGrade(items: items).map { (color: gradeBarColor($0.first as String?), n: $0.second?.intValue ?? 0) }
        if !parts.isEmpty {
            WeightedRow(spacing: 2) {
                ForEach(Array(parts.enumerated()), id: \.offset) { _, p in
                    Rectangle().fill(p.color).frame(height: 9).rowWeight(CGFloat(max(1, p.n)))
                }
            }
            .frame(height: 9).clipShape(Capsule()).overlay(Capsule().strokeBorder(Cumbre.ink2.opacity(0.25), lineWidth: 1)).accessibilityHidden(true)
        }
    }
}

/// Nombre de cada clase de ascensión de rocódromo.
func ascentFilterLabel(_ f: AscentFilter) -> String {
    switch f {
    case .blocks: return L("gym_asc_tab_blocks")
    case .routes: return L("gym_asc_tab_routes")
    case .boards: return L("gym_asc_tab_boards")
    default: return L("gym_asc_tab_all")
    }
}

/// Qué clase va primero y en qué orden salen los rocódromos; cada cambio se guarda al momento.
private struct GymSortSheet: View {
    @ObservedObject var vm: ProfileClimbModel
    var body: some View {
        let order = AscentTabOrder.shared.parse(saved: vm.ascentOrder)
        FloatingSheet(title: L("dy_order_title")) {
            VStack(alignment: .leading, spacing: 4) {
                MenuTitle(L("dy_order_cats"), note: L("dy_order_cats_note"))
                ForEach(Array(order.enumerated()), id: \.element) { i, f in
                    row(i, ascentFilterLabel(f), order.count) { by in
                        vm.setAscentOrder(AscentTabOrder.shared.serialize(order: AscentTabOrder.shared.move(order: order, index: Int32(i), delta: Int32(by))))
                    }
                }
                if vm.byGym.count > 1 {
                    MenuTitle(L("dy_order_gyms"), note: L("dy_order_gyms_note"))
                    ForEach(Array(vm.byGym.enumerated()), id: \.element.gymId) { i, g in
                        row(i, g.name ?? L("pf_gym_unknown"), vm.byGym.count) { by in
                            var ids = vm.byGym.map { $0.gymId }
                            ids.swapAt(i, i + by)
                            vm.setGymOrder(ids)
                        }
                    }
                }
            }
        }
    }

    private func row(_ i: Int, _ label: String, _ count: Int, _ move: @escaping (Int) -> Void) -> some View {
        VStack(spacing: 0) {
            if i > 0 { RowRule() }
            HStack(spacing: 0) {
                Text(label).font(.system(size: 15, weight: .medium)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
                arrow("chevron.up", L("dy_move_up", label), i > 0) { move(-1) }
                arrow("chevron.down", L("dy_move_down", label), i < count - 1) { move(1) }
            }
            .frame(minHeight: 48)
        }
    }

    private func arrow(_ icon: String, _ label: String, _ enabled: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 15, weight: .semibold)).foregroundStyle(enabled ? Cumbre.terra : Cumbre.rule).frame(width: 44, height: 44).contentShape(Rectangle())
        }
        .buttonStyle(.plain).disabled(!enabled).accessibilityLabel(label)
    }
}
