import SwiftUI
import Shared

/// El rocódromo dentro de Estadísticas: por grado, por mes, por sala, por board y por color. Gemelo de `ProfileGymStats.kt`.
struct ProfileGymStats: View {
    let m: ProfilePageData
    @Binding var ui: ProfileStatsChoice
    let go: (ProfileRoute) -> Void

    private var s: GymSummary { m.gym.summary }

    var body: some View {
        if s.ascents == 0 {
            PanelNote(L(!m.gym.loaded ? "pf_loading" : (!m.gym.summaryKnown ? "pf_load_failed" : (m.person.own ? "pf_gym_empty_own" : "pf_gym_empty_other")))).panelSlice()
        } else {
            switch ui.gymTab {
            case .months: GymMonthsPanel(months: s.byMonth, ui: $ui).panelSlice()
            case .places: places
            case .boards: boards.panelSlice()
            case .colors: colors
            default: grades
            }
        }
    }

    // MARK: Grados

    @ViewBuilder private var grades: some View {
        let columns = ClimbCharts.shared.gymGradeColumns(items: s.items)
        let byColor = GymBreakdown.shared.byColor(items: s.items).reduce(0) { $0 + Int($1.count) }
        let grade = columns.contains { $0.key == ui.gymGrade } ? ui.gymGrade : columns.last { $0.count > 0 }?.key
        VStack(alignment: .leading, spacing: 0) {
            HintText(L("pf_touch_grade")).padding(.top, 11)
            if columns.isEmpty { PanelNote(L("pf_gym_only_colors")) } else {
                ColumnChart(columns: columns.map(ChartColumn.init), selected: grade) { ui.gymGrade = $0 }
            }
            if let grade, let n = columns.first(where: { $0.key == grade })?.count { PanelTitle("\(gradeHeading(grade)) · \(LP("pf_ascents_count", Int(n)))") }
        }
        .panelSlice()
        if let grade {
            ForEach(Array(entries(grade).enumerated()), id: \.offset) { i, r in
                VStack(spacing: 0) {
                    if i > 0 { RowRule() }
                    GymAscentRow(r: r) { go(r.gymId > 0 ? .gymVisit(r.gymId, uid: m.uid) : .boards(uid: m.uid)) }
                }
                .panelSlice()
            }
        }
        if byColor > 0 { colorsLink(byColor).panelSlice() }
    }

    private func entries(_ column: String) -> [AscentEntry] {
        let keys = GymBreakdown.shared.byGrade(items: s.items).compactMap { $0.first as? String }.filter { ClimbCharts.shared.columnOf(grade: $0) == column }
        return AscentEntries.shared.entries(summary: s, filter: .all, grades: Set(keys), includeBoards: true)
    }

    private func colorsLink(_ n: Int) -> some View {
        Button { ui.gymTab = .colors } label: {
            VStack(spacing: 0) {
                RowRule()
                HStack(spacing: 10) {
                    Image(systemName: "paintpalette").font(.system(size: 16)).foregroundStyle(Cumbre.ink2).frame(width: 20)
                    TwoLines(L("pf_by_color", n), L("pf_by_color_note"))
                    Image(systemName: "chevron.right").font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                }
                .padding(.vertical, 11).contentShape(Rectangle())
            }
        }
        .buttonStyle(.plain)
    }

    // MARK: Salas

    @ViewBuilder private var places: some View {
        let gyms = s.byGym.filter { $0.ascents > 0 || $0.sessions > 0 }
        let top = gyms.map { Int($0.ascents) }.max() ?? 1
        ForEach(Array(gyms.prefix(maxPlaces).enumerated()), id: \.element.gymId) { i, g in
            VStack(spacing: 0) {
                if i > 0 { RowRule() }
                ProfilePlaceRow(name: g.name ?? m.gym.gym(g.gymId)?.name ?? L("pf_gym_unknown"), count: Int(g.ascents), top: top, maxGrade: g.maxGrade) { go(.gymVisit(g.gymId, uid: m.uid)) }
            }
            .panelSlice()
        }
        VStack(spacing: 8) {
            WideButton(L("pf_gym_all"), look: .soft) { go(.gymAscents(uid: m.uid)) }
            if let home = m.gym.homeGym {
                WideButton(L(m.person.own ? "pf_home_gym_own" : "pf_home_gym_other", home.name), look: .soft) { go(.gym(home.id)) }
            }
        }
        .padding(.top, 8).panelSlice()
    }

    // MARK: Boards

    private var boards: some View {
        VStack(spacing: 0) {
            BoardKindRows(ascents: s.items) { go(.board($0, uid: m.uid)) }
            WideButton(L("pf_boards_all"), look: .soft) { go(.boards(uid: m.uid)) }.padding(.top, 8)
        }
    }

    // MARK: Colores

    @ViewBuilder private var colors: some View {
        let colors = GymBreakdown.shared.byColor(items: s.items)
        let top = colors.map { Int($0.count) }.max() ?? 1
        if colors.isEmpty { PanelNote(L("pf_colors_empty")).panelSlice() }
        ForEach(Array(colors.enumerated()), id: \.element.key) { i, c in
            let color = m.gym.colorHexFor(gymId: 0, key: c.key).flatMap { colorFromHex($0) } ?? Cumbre.ink2
            VStack(spacing: 0) {
                if i > 0 { RowRule() }
                WeightedRow(spacing: 10) {
                    HStack(spacing: 10) {
                        Circle().fill(color).overlay(Circle().strokeBorder(Cumbre.rule, lineWidth: 1)).frame(width: 18, height: 18)
                        Text(holdColorLabel(c.key)).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink).lineLimit(2)
                        Spacer(minLength: 0)
                    }
                    .rowWeight(0.8)
                    HStack(spacing: 10) {
                        ShareBar(part: Int(c.count), top: top, color: color, edge: true)
                        Text("\(c.count)").font(.system(size: 14, weight: .bold)).foregroundStyle(Cumbre.ink)
                    }
                    .rowWeight(1)
                }
                .frame(minHeight: 42)
            }
            .panelSlice()
        }
    }
}

/// Una ascensión de rocódromo: qué era, dónde y cuándo, y cuántas veces.
struct GymAscentRow: View {
    let r: AscentEntry
    let onTap: () -> Void

    var body: some View {
        let key = GymAscentKeys.shared.parse(key: r.key)
        let board = key as? AscentKeyBoard
        Button(action: onTap) {
            HStack(spacing: 10) {
                GradePill(grade: GymAscentKeys.shared.gradeOfKey(key: r.key))
                TwoLines(what(key), detail(board))
                Text("×\(r.count)").font(.system(size: 14, weight: .bold)).foregroundStyle(Cumbre.terra)
            }
            .padding(.vertical, 9).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func what(_ key: Any?) -> String {
        if let b = key as? AscentKeyBoard { return r.names.isEmpty ? BoardStyle.name(b.board) : r.names.joined(separator: ", ") }
        return L(key is AscentKeyRoute ? "pf_gym_route" : "pf_gym_block")
    }

    private func detail(_ board: AscentKeyBoard?) -> String {
        var parts = [r.date.map { shortDay($0) } ?? L("pf_before")]
        if let board, !r.names.isEmpty { parts.append(BoardStyle.name(board.board)) }
        if let angle = board?.angle { parts.append("\(angle)°") }
        if let name = r.gymName { parts.append(name) }
        return parts.joined(separator: " · ")
    }
}

/// Cada tablero con lo hecho en él; tocarlo lo abre.
struct BoardKindRows: View {
    let ascents: [GymAscent]
    let onOpen: (BoardKind) -> Void

    var body: some View {
        let used = GymBreakdown.shared.boardsByKind(items: ascents)
        ForEach(Array(BoardStyle.all.enumerated()), id: \.offset) { i, kind in
            let items = (used.first { ($0.first as? BoardKind) == kind }?.second as? [GymAscent]) ?? []
            let count = items.reduce(0) { $0 + Int($1.count) }
            if i > 0 { RowRule() }
            Button { onOpen(kind) } label: {
                HStack(spacing: 12) {
                    BoardLogo(board: kind)
                    TwoLines(BoardStyle.name(kind), count == 0 ? L("pf_board_empty") : LP("pf_boulders_count", count))
                    GradePill(grade: GymBreakdown.shared.maxGrade(items: items))
                }
                .padding(.vertical, 8).frame(minHeight: 52).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
    }
}

private struct GymMonthsPanel: View {
    let months: [GymSummaryMonth]
    @Binding var ui: ProfileStatsChoice

    var body: some View {
        if months.isEmpty { PanelNote(L("pf_nothing_here")) } else {
            let at = months.firstIndex { $0.month == ui.gymMonth } ?? months.lastIndex { $0.ascents > 0 } ?? 0
            let now = months[at]
            HintText(L("pf_touch_month")).padding(.top, 11)
            ColumnChart(columns: months.map { ChartColumn(key: $0.month, label: MonthChart.initial((Int($0.month.suffix(2)) ?? 1) - 1), count: Int($0.ascents), color: Cumbre.terra) },
                        selected: now.month, fade: true) { ui.gymMonth = $0 }
            VStack(spacing: 3) {
                Text("\(now.ascents)").font(Cumbre.serif(34, .bold)).foregroundStyle(Cumbre.ink)
                Text(LP("pf_gym_month", Int(now.ascents), inPhrase(now.month))).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
                if at > 0 {
                    let delta = Int(now.ascents) - Int(months[at - 1].ascents)
                    Text(L(delta > 0 ? "pf_more_than" : (delta < 0 ? "pf_less_than" : "pf_same_as"), abs(delta), inPhrase(months[at - 1].month)))
                        .font(.system(size: 13, weight: .semibold)).foregroundStyle(delta > 0 ? Cumbre.ok : Cumbre.ink2)
                }
            }
            .multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(.vertical, 12)
        }
    }

    /// Dentro de una frase, en español el mes va en minúscula; en inglés, no.
    private func inPhrase(_ month: String) -> String {
        LanguageManager.shared.effectiveCode == "es" ? monthName(month).lowercased() : monthName(month)
    }
}
