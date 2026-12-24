import SwiftUI
import Shared

/// El objetivo del año: se guarda solo al cambiarlo. Gemelo de `YearGoalViewModel` (Android).
@MainActor
final class YearGoalModel: ObservableObject {
    let year: Int
    /// false = aún no se sabe si tiene objetivo.
    @Published private(set) var loaded = false
    @Published private(set) var goal: YearGoal?
    @Published private(set) var progress: GoalProgress?
    /// No se pudo traer o guardar: se dice, no se hace como que ha ido bien.
    @Published private(set) var failed = false

    private let c = AppDependencies.shared.container
    private var journal: [JournalSession] = []
    private var saving: Task<Void, Never>?
    /// Lo último que está de verdad en el servidor: a lo que se vuelve si no se puede guardar.
    private var stored: YearGoal?
    private var pending: YearGoal?

    init(year: Int = Int(todayIso().prefix(4)) ?? 2026) { self.year = year }

    func load() async {
        guard pending == nil else { return }
        do {
            let goal = try await c.getYearGoal.invoke(year: Int32(year))
            journal = try await c.getMyJournal.invoke()
            guard pending == nil else { return }
            stored = goal
            show(goal)
        } catch { if !(error is CancellationError) { failed = true } }
    }

    /// Se ve ya y se guarda al dejar de tocar los botones. Sin ninguna meta puesta no hay objetivo que guardar.
    func change(_ next: YearGoal) {
        if next.grade == nil && next.ascents == nil && next.days == nil { return remove() }
        show(next)
        pending = next
        send(after: 600) { [c] in try await c.saveYearGoal.invoke(goal: next) }
    }

    func remove() {
        show(nil)
        pending = nil
        let y = Int32(year)
        send(after: 0) { [c] in try await c.deleteYearGoal.invoke(year: y); return nil }
    }

    /// Salir justo después de tocar un botón no pierde el cambio: se guarda igual.
    func leave() {
        guard let goal = pending else { return }
        saving?.cancel()
        pending = nil
        Task { [c] in _ = try? await c.saveYearGoal.invoke(goal: goal) }
    }

    private func send(after ms: Int, _ block: @escaping () async throws -> YearGoal?) {
        saving?.cancel()
        saving = Task {
            try? await Task.sleep(for: .milliseconds(ms))
            guard !Task.isCancelled else { return }
            do {
                let saved = try await block()
                guard !Task.isCancelled else { return }
                stored = saved
                pending = nil
                failed = false
            } catch {
                guard !Task.isCancelled else { return }
                pending = nil
                show(stored)
                failed = true
            }
        }
    }

    private func show(_ g: YearGoal?) {
        loaded = true
        goal = g
        progress = g.map { GoalCalculator.shared.progress(goal: $0, all: journal) }
        failed = false
    }
}

/// Grado, ascensiones y días de roca que se quiere hacer este año. Todo opcional.
struct YearGoalPage: View {
    private static let grades = ["5", "6", "7", "8"].flatMap { n in ["a", "a+", "b", "b+", "c", "c+"].map { n + $0 } }
    /// «7a»: por donde se abre la fila de grados cuando aún no hay ninguno elegido.
    private static let start = "7a"
    @StateObject private var vm = YearGoalModel()
    @Environment(\.dismiss) private var dismiss

    private var goal: YearGoal { vm.goal ?? YearGoal(year: Int32(vm.year), discipline: nil, grade: nil, ascents: nil, days: nil) }

    var body: some View {
        FullPage(title: L("pf_goal_title", vm.year), onClose: { dismiss() }, actions: { EmptyView() }, content: {
            if !vm.loaded {
                PageNote(L(vm.failed ? "pf_action_failed" : "pf_loading"))
                if vm.failed { WideButton(L("pf_retry"), look: .soft) { Task { await vm.load() } } }
            } else {
                if let p = vm.progress { PageCard(L("pf_goal_so_far")) { GoalLines(p: p) } }
                gradeCard
                PageCard {
                    stepper(L("goal_ascents"), goal.ascents?.intValue, step: 10, max: 10_000) { vm.change(with(ascents: $0)) }
                    RowRule()
                    stepper(L("goal_days"), goal.days?.intValue, step: 5, max: 366) { vm.change(with(days: $0)) }
                }
                PageNote(L(vm.failed ? "pf_action_failed" : "pf_saves_itself"))
                if vm.goal != nil { WideButton(L("pf_goal_remove"), look: .danger) { vm.remove() } }
            }
        }, footer: { EmptyView() })
        .toolbar(.hidden, for: .navigationBar).hidesFloatingChrome()
        .task { await vm.load() }
        .onDisappear { vm.leave() }
    }

    private func with(ascents: Int?) -> YearGoal {
        YearGoal(year: goal.year, discipline: goal.discipline, grade: goal.grade, ascents: ascents.map { KotlinInt(int: Int32($0)) }, days: goal.days)
    }
    private func with(days: Int?) -> YearGoal {
        YearGoal(year: goal.year, discipline: goal.discipline, grade: goal.grade, ascents: goal.ascents, days: days.map { KotlinInt(int: Int32($0)) })
    }
    private func with(grade: String?, _ discipline: String?) -> YearGoal {
        YearGoal(year: goal.year, discipline: discipline, grade: grade, ascents: goal.ascents, days: goal.days)
    }

    private var gradeCard: some View {
        let discipline = goal.discipline ?? ProfileStatsChoice.boulder
        return PageCard(L("pf_goal_grade")) {
            HStack(spacing: 6) {
                ForEach([(ProfileStatsChoice.boulder, "pf_boulders"), (ProfileStatsChoice.route, "pf_routes")], id: \.0) { d, label in
                    ChoicePill(L(label), discipline == d) { vm.change(with(grade: goal.grade ?? Self.start, d)) }
                }
            }
            ScrollViewReader { row in
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 4) {
                        ForEach(Self.grades, id: \.self) { g in
                            let on = goal.grade == g
                            Button { vm.change(on ? with(grade: nil, nil) : with(grade: g, discipline)) } label: {
                                GradePill(grade: g, large: true).padding(6)
                                    .overlay(Capsule().strokeBorder(on ? Cumbre.terraFill : .clear, lineWidth: 2)).contentShape(Capsule())
                            }
                            .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : []).id(g)
                        }
                    }
                    .padding(.vertical, 4)
                }
                .onAppear { row.scrollTo(goal.grade ?? Self.start, anchor: .center) }
            }
        }
    }

    private func stepper(_ label: String, _ value: Int?, step: Int, max: Int, _ change: @escaping (Int?) -> Void) -> some View {
        HStack(spacing: 6) {
            Text(label).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
            stepButton("minus", L("pf_less", label), value != nil) { let n = (value ?? 0) - step; change(n > 0 ? n : nil) }
            Text(value.map { "\($0)" } ?? "—").font(.system(size: 16, weight: .bold)).foregroundStyle(Cumbre.ink).frame(minWidth: 40)
            stepButton("plus", L("pf_more", label), true) { change(min(max, (value ?? 0) + step)) }
        }
        .frame(minHeight: 50)
    }

    private func stepButton(_ icon: String, _ label: String, _ enabled: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 15, weight: .semibold)).foregroundStyle(Cumbre.onSoftTerra).frame(width: 36, height: 36)
                .background(Cumbre.softTerra, in: Circle()).frame(width: 44, height: 44).opacity(enabled ? 1 : 0.4).contentShape(Rectangle())
        }
        .buttonStyle(.plain).disabled(!enabled).accessibilityLabel(label)
    }
}

/// Cómo va: el grado y cada meta con su barra.
struct GoalLines: View {
    let p: GoalProgress
    var body: some View {
        VStack(spacing: 9) {
            if let target = p.goal.grade {
                HStack(spacing: 8) {
                    Text(L(p.goal.discipline == ProfileStatsChoice.route ? "goal_grade_route" : "goal_grade_boulder")).foregroundStyle(Cumbre.ink2)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    GradePill(grade: target)
                    Text(p.gradeReached ? L("pf_goal_done") : (p.maxGradeThisYear.map { L("goal_now", $0.uppercased()) } ?? "—"))
                        .foregroundStyle(p.gradeReached ? Cumbre.ok : Cumbre.ink2)
                }
            }
            if let n = p.goal.ascents?.intValue { bar(L("goal_ascents"), Int(p.ascentsDone), n) }
            if let n = p.goal.days?.intValue { bar(L("goal_days"), Int(p.daysDone), n) }
        }
        .font(.system(size: 13))
    }

    private func bar(_ label: String, _ done: Int, _ target: Int) -> some View {
        VStack(spacing: 5) {
            HStack {
                Text(label).foregroundStyle(Cumbre.ink2).frame(maxWidth: .infinity, alignment: .leading)
                Text(L("pf_goal_of", done, target)).fontWeight(.bold).foregroundStyle(done >= target ? Cumbre.ok : Cumbre.ink2)
            }
            ShareBar(part: done, top: target, color: done >= target ? Cumbre.ok : Cumbre.terraFill).overlay(Capsule().strokeBorder(Cumbre.rule, lineWidth: 1))
        }
    }
}

/// El objetivo dentro de «Datos»: cómo va, o ponerse uno.
struct YearGoalTile: View {
    let onTap: () -> Void
    @StateObject private var vm = YearGoalModel()
    var body: some View {
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 9) {
                HStack(spacing: 8) {
                    Image(systemName: "flag").font(.system(size: 15)).foregroundStyle(Cumbre.terra)
                    Text(L("pf_goal_title", vm.year)).font(.system(size: 14.5, weight: .bold)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
                    if vm.loaded { Text(L(vm.goal == nil ? "pf_goal_set" : "pf_edit")).font(.system(size: 13, weight: .semibold)).foregroundStyle(Cumbre.terra) }
                }
                if let p = vm.progress { GoalLines(p: p) }
            }
            .multilineTextAlignment(.leading).padding(11).background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 15)).contentShape(Rectangle())
        }
        .buttonStyle(.plain).onAppear { Task { await vm.load() } }
    }
}

/// Una línea gris centrada debajo de las tarjetas.
struct PageNote: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(.horizontal, 8).padding(.vertical, 4)
    }
}
