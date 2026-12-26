import SwiftUI
import Shared

/// «Todo»: roca y rocódromo juntos. Cada número abre su lado. Gemelo de `ProfileAllStats.kt`.
struct ProfileAllStats: View {
    let m: ProfilePageData
    @Binding var ui: ProfileStatsChoice

    var body: some View {
        let gym = m.gym.summary, known = m.gymKnown
        let everything = RockFilter(year: nil, day: nil, grades: GradeSpan(from: nil, to: nil))
        let facts = m.journal.rock.facts(filter: everything), lines = m.journal.rock.lines(filter: everything)
        let columns = ClimbCharts.shared.allGradeColumns(entries: lines, items: gym.items)
        VStack(alignment: .leading, spacing: 0) {
            // Un día en cada sitio cuenta aparte, como siempre.
            if known { PanelTitle(LP("ps_days", Int(facts.days) + Int(gym.sessions))) }
            VStack(spacing: 8) {
                pair(tile("mountain.2", "\(facts.days)", "pf_days_rock", .rock), tile("calendar", known ? "\(gym.sessions)" : "—", "ps_sessions", .gym))
                pair(tile("checkmark.circle", "\(facts.ascents)", "pf_ascents_rock", .rock), tile("checkmark.circle", known ? "\(gym.ascents)" : "—", "ps_gym_ascents", .gym))
                pair(tile("medal", facts.maxGrade?.uppercased() ?? "—", "ps_rock_max", .rock), tile("medal", known ? gym.maxGrade?.uppercased() ?? "—" : "—", "ps_gym_max", .gym))
            }
            .padding(.top, 5)
            if !columns.isEmpty { grades(columns, lines) }
        }
    }

    private func tile(_ icon: String, _ value: String, _ label: String, _ scope: StatsScope) -> DataTile { DataTile(icon, value, L(label)) { ui.scope = scope } }

    private func pair(_ a: DataTile, _ b: DataTile) -> some View { HStack(spacing: 8) { a; b }.fixedSize(horizontal: false, vertical: true) }

    @ViewBuilder private func grades(_ columns: [GradeColumn], _ lines: [JournalSession]) -> some View {
        let picked = columns.first { $0.key == ui.allGrade } ?? columns.last
        PanelTitle(L(m.person.own ? "ps_grades_own" : "ps_grades_other"))
        HintText(L("pf_touch_grade"))
        ColumnChart(columns: columns.map(ChartColumn.init), selected: picked?.key) { ui.allGrade = $0 }
        if let picked {
            let total = Int(picked.count), onRock = ClimbCharts.shared.inColumn(entries: lines, key: picked.key).count
            PanelTitle("\(gradeHeading(picked.key)) · \(LP("pf_ascents_count", total))")
            PanelLine(L("ps_split", onRock, total - onRock))
        }
    }
}
