import SwiftUI
import Shared

enum StatsTab: Hashable { case grades, months, places, data, boards, colors }

/// Lo que la persona tiene elegido en Estadísticas.
struct ProfileStatsChoice {
    static let boulder = "BOULDER", route = "ROUTE"
    var gym = false
    var rockTab = StatsTab.grades
    var gymTab = StatsTab.grades
    var discipline = boulder
    /// nil = todo el diario.
    var year: String?
    var grade: String?
    var gymGrade: String?
    var month: String?
    var gymMonth: String?

    init(gym: Bool = false) { self.gym = gym }

    /// Lo hecho de la modalidad y el año elegidos.
    func pick(_ done: [JournalSession]) -> [JournalSession] { inYear(done).filter { $0.discipline == discipline } }
    func inYear(_ done: [JournalSession]) -> [JournalSession] { year.map { y in done.filter { $0.date.hasPrefix(y) } } ?? done }
    mutating func choose(_ discipline: String) { self.discipline = discipline; grade = nil; month = nil }
    mutating func chooseYear(_ year: String?) { self.year = year; grade = nil; month = nil }
}

let maxPlaces = 12

extension View {
    /// Un trozo de la tarjeta blanca de Estadísticas. Va por trozos para que las listas largas no se pinten enteras.
    func panelSlice(first: Bool = false, last: Bool = false) -> some View {
        let top: CGFloat = first ? 20 : 0, bottom: CGFloat = last ? 20 : 0
        return frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 11).padding(.top, first ? 9 : 0).padding(.bottom, last ? 16 : 0)
            .background(Cumbre.cardBg, in: UnevenRoundedRectangle(topLeadingRadius: top, bottomLeadingRadius: bottom, bottomTrailingRadius: bottom, topTrailingRadius: top, style: .continuous))
    }
}

/// Todo lo que va dentro de la tarjeta de Estadísticas: roca o rocódromo, y en cada uno sus apartados. Va suelto dentro de
/// una lista perezosa. Gemelo de `ProfileStatsPanel.kt`.
struct ProfileStatsPanel: View {
    let m: ProfilePageData
    @Binding var ui: ProfileStatsChoice
    let go: (ProfileRoute) -> Void

    private var gym: Bool { m.gymsOn && ui.gym }

    var body: some View {
        top.panelSlice(first: true)
        if gym { ProfileGymStats(m: m, ui: $ui, go: go) } else { rock }
        Color.clear.frame(height: 4).panelSlice(last: true)
    }

    private var top: some View {
        VStack(spacing: 0) {
            if m.gymsOn {
                PaperSegmented(options: [(false, L("pf_rock_n", m.stats.map { Int($0.blockCount) } ?? m.journal.done.count)),
                                         (true, L("pf_gym_n", m.gymKnown ? "\(m.gym.summary.ascents)" : "—"))], selected: gym) { ui.gym = $0 }
            }
            HStack(spacing: 0) {
                ForEach(gym ? [StatsTab.grades, .months, .places, .boards, .colors] : [.grades, .months, .places, .data], id: \.self) { iconTab($0) }
            }
            .padding(.top, 6)
            RowRule()
        }
    }

    private func iconTab(_ tab: StatsTab) -> some View {
        let on = tab == (gym ? ui.gymTab : ui.rockTab)
        let (icon, label) = look(tab)
        return Button { if gym { ui.gymTab = tab } else { ui.rockTab = tab } } label: {
            VStack(spacing: 3) {
                Image(systemName: icon).font(.system(size: 17)).frame(height: 20)
                Text(L(label)).font(.system(size: 12, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.65)
                Rectangle().fill(on ? Cumbre.terra : .clear).frame(height: 2.5).padding(.top, 3)
            }
            .foregroundStyle(on ? Cumbre.terra : Cumbre.ink2).padding(.top, 7).frame(maxWidth: .infinity).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
    }

    private func look(_ tab: StatsTab) -> (String, String) {
        switch tab {
        case .grades: return ("chart.bar.fill", "pf_tab_grades")
        case .months: return ("calendar", "pf_tab_months")
        case .places: return ("mountain.2", gym ? "pf_tab_gyms" : "pf_tab_schools")
        case .data: return ("number", "pf_tab_data")
        case .boards: return ("square.grid.2x2", "pf_tab_boards")
        case .colors: return ("paintpalette", "pf_tab_colors")
        }
    }

    // MARK: Roca

    @ViewBuilder private var rock: some View {
        if m.journal.done.isEmpty {
            PanelNote(L(m.journal.loading ? "pf_loading" : (m.journal.failed ? "pf_load_failed" : (m.person.own ? "pf_empty_own" : "pf_empty_other")))).panelSlice()
        } else {
            switch ui.rockTab {
            case .months: months
            case .places: places
            case .data: ProfileRockData(m: m, ui: $ui, go: go).panelSlice()
            default: grades
            }
        }
    }

    private var years: [String] { JournalStatsCalculator.shared.availableYears(entries: m.journal.done) }

    /// Bloques o vías, de qué año, y a la derecha qué se puede tocar.
    private func filters(hint: String?) -> some View {
        let inYear = ui.inYear(m.journal.done)
        let pills = Group {
            ForEach([(ProfileStatsChoice.boulder, "pf_boulders_n"), (ProfileStatsChoice.route, "pf_routes_n")], id: \.0) { d, label in
                ChoicePill(L(label, inYear.filter { $0.discipline == d }.count), ui.discipline == d) { ui.choose(d) }
            }
            YearPill(years: years, ui: $ui)
        }
        // Si la pista no cabe al lado no se corta: baja a su propia línea.
        return ViewThatFits(in: .horizontal) {
            HStack(spacing: 6) {
                pills
                if let hint { HintText(L(hint)) } else { Spacer(minLength: 0) }
            }
            VStack(alignment: .leading, spacing: 6) {
                FlowLayoutView(spacing: 6) { pills }
                if let hint { HintText(L(hint)) }
            }
        }
        .padding(.top, 11)
    }

    @ViewBuilder private var grades: some View {
        let picked = ui.pick(m.journal.done)
        let columns = ClimbCharts.shared.gradeColumns(entries: picked)
        let grade = columns.contains { $0.key == ui.grade } ? ui.grade : columns.last { $0.count > 0 }?.key
        VStack(alignment: .leading, spacing: 0) {
            filters(hint: "pf_touch_grade")
            if columns.isEmpty {
                PanelNote(L("pf_nothing_here"))
            } else {
                ColumnChart(columns: columns.map(ChartColumn.init), selected: grade) { ui.grade = $0 }.padding(.top, 8)
            }
            if let grade, let n = columns.first(where: { $0.key == grade })?.count {
                PanelTitle("\(gradeHeading(grade)) · \(countOf(Int(n)))")
            }
        }
        .panelSlice()
        if let grade { ascents(ClimbCharts.shared.inColumn(entries: picked, key: grade)) }
    }

    private func countOf(_ n: Int) -> String { LP(ui.discipline == ProfileStatsChoice.route ? "pf_routes_count" : "pf_boulders_count", n) }

    /// Las filas de lo hecho; tocar una la abre en su escuela.
    private func ascents(_ list: [JournalSession]) -> some View {
        ForEach(Array(list.enumerated()), id: \.element.id) { i, e in
            let info = m.journal.info[e.id]
            VStack(spacing: 0) {
                if i > 0 { RowRule() }
                AscentRow(e, info, onTap: ProfileRoute.line(e, info).map { route in { go(route) } })
            }
            .panelSlice()
        }
    }

    @ViewBuilder private var months: some View {
        let year = ui.year ?? years.first ?? String(todayIso().prefix(4))
        let entries = m.journal.done.filter { $0.discipline == ui.discipline }
        let counts = ClimbCharts.shared.months(entries: entries, year: year).map { Int(truncating: $0) }
        let best = counts.enumerated().filter { $0.element > 0 }.max { $0.element < $1.element }?.offset
        let month = ui.month?.hasPrefix(year) == true ? ui.month : best.map { MonthChart.key(year, $0) }
        VStack(alignment: .leading, spacing: 0) {
            filters(hint: nil)
            HStack {
                Text(year).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink)
                HintText(L("pf_touch_month"))
            }
            .padding(.top, 10)
            MonthChart(counts: counts, year: year, selected: month) { ui.month = $0 }
            if let month {
                PanelTitle("\(monthName(month, year: year)) · \(countOf(ClimbCharts.shared.inMonth(entries: entries, month: month).count))")
            } else { PanelNote(L("pf_nothing_here")) }
        }
        .panelSlice()
        if let month { ascents(ClimbCharts.shared.inMonth(entries: entries, month: month)) }
    }

    @ViewBuilder private var places: some View {
        let all = JournalStatsCalculator.shared.progression(entries: ui.inYear(m.journal.done), today: todayIso()).perSchool.map(SchoolShare.init)
        HStack { YearPill(years: years, ui: $ui) }.padding(.top, 11).panelSlice()
        ForEach(Array(all.prefix(maxPlaces).enumerated()), id: \.element.name) { i, s in
            VStack(spacing: 0) {
                if i > 0 { RowRule() }
                ProfilePlaceRow(name: s.name, count: s.count, top: all.first?.count ?? 1, maxGrade: s.max) { go(.sectors(school: s.name, uid: m.uid)) }
            }
            .panelSlice()
        }
        WideButton(LP("pf_see_schools", all.count), look: .soft) { go(.schools(uid: m.uid)) }.padding(.top, 8).panelSlice()
    }
}

private struct SchoolShare {
    let name: String
    let count: Int
    let max: String?
    init(_ t: KotlinTriple<NSString, KotlinInt, NSString>) {
        name = (t.first as String?) ?? ""; count = t.second?.intValue ?? 0; max = t.third as String?
    }
}

/// Lo que se lee arriba de las filas: «5+ o menos» para todo lo fácil.
func gradeHeading(_ key: String) -> String { key == ClimbCharts.shared.EASY ? L("pf_easy_or_less") : key.uppercased() }

struct PanelNote: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.system(size: 14)).lineSpacing(3).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.center)
            .frame(maxWidth: .infinity).padding(.vertical, 26).padding(.horizontal, 8)
    }
}

struct PanelTitle: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View { Text(text).font(Cumbre.serif(17, .bold)).foregroundStyle(Cumbre.ink).padding(.top, 10).padding(.bottom, 4) }
}

struct HintText: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.system(size: 12.5)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.trailing)
            .fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .trailing)
    }
}

/// Dos o tres opciones dentro de una tarjeta: la misma cápsula de arriba, sobre papel.
struct PaperSegmented<Key: Hashable>: View {
    let options: [(Key, String)]
    let selected: Key
    let onSelect: (Key) -> Void
    var body: some View {
        HStack(spacing: 0) {
            ForEach(options, id: \.0) { key, label in
                let on = key == selected
                Button { onSelect(key) } label: {
                    Text(label).font(.system(size: 13, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.65).foregroundStyle(on ? .white : Cumbre.ink2)
                        .padding(.horizontal, 6).frame(maxWidth: .infinity, minHeight: 34).background(on ? Cumbre.terraFill : .clear, in: Capsule()).contentShape(Capsule())
                }
                .buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .padding(3).background(Cumbre.paper, in: Capsule())
    }
}

/// De qué año se ven las estadísticas. Con un solo año en el diario no hay nada que elegir.
struct YearPill: View {
    let years: [String]
    @Binding var ui: ProfileStatsChoice
    @State private var open = false
    var body: some View {
        if years.count > 1 {
            FloatingPill(ui.year ?? L("pf_all_years"), trailing: "chevron.down", minHeight: 36) { open = true }
                .sheet(isPresented: $open) {
                    FloatingSheet(title: L("pf_which_year")) {
                        ForEach([nil] + years.map { Optional($0) }, id: \.self) { y in
                            SheetAction(icon: ui.year == y ? "checkmark.circle" : "circle", label: y ?? L("pf_all_years")) { ui.chooseYear(y); open = false }
                        }
                    }
                }
        }
    }
}

/// Una escuela o un rocódromo: nombre, barra según lo que ha hecho allí, cuántos y su máximo.
struct ProfilePlaceRow: View {
    let name: String
    let count: Int
    let top: Int
    let maxGrade: String?
    let onTap: () -> Void
    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 6) {
                    Text(name).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink).multilineTextAlignment(.leading)
                    ShareBar(part: count, top: top, color: Cumbre.terraFill)
                }
                Text("\(count)").font(.system(size: 14, weight: .bold)).foregroundStyle(Cumbre.ink)
                GradePill(grade: maxGrade).frame(minWidth: 46, minHeight: 22, alignment: .trailing)
            }
            .padding(.vertical, 8).frame(minHeight: 46).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
