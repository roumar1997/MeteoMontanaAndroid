import SwiftUI
import Shared

/// Qué parte del diario se mira: el año, un día suelto y unos grados. Valen para todos los apartados de roca. Con un solo año
/// en el diario, el año no se elige. Gemelo de `ProfileStatsFilters.kt`.
struct FilterPills: View {
    let years: [String]
    @Binding var ui: ProfileStatsChoice

    var body: some View {
        let day = ui.filter.day, grades = ui.filter.grades
        if years.count > 1 { FloatingPill(ui.year ?? L("pf_all_years"), trailing: "chevron.down", minHeight: 36) { ui.sheet = .years } }
        // Con un día elegido, tocarla lo quita.
        FloatingPill(day.map { shortDay($0) } ?? L("ps_day"), active: day != nil, trailing: day != nil ? "xmark" : "chevron.down", minHeight: 36) {
            if day != nil { ui.anyDay() } else { ui.sheet = .days }
        }
        FloatingPill(grades.label ?? L("fl_grade"), active: grades.active, trailing: "chevron.down", minHeight: 36) { ui.sheet = .grades }
    }
}

/// Las hojas de los filtros. Van en la página.
@MainActor
struct StatsSheets: ViewModifier {
    let m: ProfilePageData
    @Binding var ui: ProfileStatsChoice
    let go: (ProfileRoute) -> Void

    func body(content: Content) -> some View {
        content.sheet(item: $ui.sheet) { s in
            switch s {
            case .years: years
            case .days:
                RockDaysSheet(own: m.person.own, days: ui.filter.days(entries: m.journal.done), journal: m.journal, onOnly: { day in ui.sheet = nil; ui.chooseDay(day) }) { route in
                    ui.sheet = nil
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { go(route) }
                }
            case .grades: grades
            }
        }
    }

    private var years: some View {
        let all = JournalStatsCalculator.shared.availableYears(entries: m.journal.done)
        return FloatingSheet(title: L("pf_which_year")) {
            ForEach([nil] + all.map { Optional($0) }, id: \.self) { y in
                SheetAction(icon: ui.year == y ? "checkmark.circle" : "circle", label: y ?? L("pf_all_years")) { ui.chooseYear(y); ui.sheet = nil }
            }
        }
    }

    private var grades: some View {
        FloatingSheet(title: L("ps_which_grades")) {
            VStack(spacing: 10) {
                GradeSpanPicker(ladder: ClimbCharts.shared.ladder, span: ui.filter.grades) { ui.tapGrade($0) }
                if ui.filter.grades.active { WideButton(L("ps_clear"), look: .soft) { ui.anyGrade() } }
            }
        }
    }
}

/// Los días que ha escalado en roca; al tocar uno se ve qué hizo y se puede dejar el panel solo con él.
private struct RockDaysSheet: View {
    let own: Bool
    let days: [RockDay]
    let journal: ProfileJournalState
    let onOnly: (RockDay) -> Void
    let go: (ProfileRoute) -> Void
    @State private var open: String?

    var body: some View {
        FloatingSheet(title: L(own ? "pf_days_own" : "pf_days_other")) {
            LazyVStack(spacing: 0) {
                if days.isEmpty { PanelNote(L("pf_nothing_here")) }
                ForEach(days, id: \.day) { d in
                    if d.day != days.first?.day { RowRule() }
                    row(d)
                    if open == d.day { detail(d) }
                }
            }
        }
    }

    private func row(_ d: RockDay) -> some View {
        Button { open = open == d.day ? nil : d.day } label: {
            HStack(spacing: 8) {
                Text(shortDay(d.day)).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
                Text(LP("pf_ascents_count", d.entries.count)).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                Image(systemName: open == d.day ? "chevron.up" : "chevron.down").font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
            }
            .frame(minHeight: 46).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder private func detail(_ d: RockDay) -> some View {
        ForEach(d.entries, id: \.id) { e in
            let info = journal.info[e.id]
            AscentRow(e, info, detail: ascentPlace(e, info, withDate: false), onTap: ProfileRoute.line(e, info).map { route in { go(route) } })
        }
        WideButton(L("ps_only_day"), look: .soft) { onOnly(d) }.padding(.top, 6).padding(.bottom, 10)
    }
}
