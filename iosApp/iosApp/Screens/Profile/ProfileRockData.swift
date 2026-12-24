import SwiftUI
import Shared

/// «Datos» en roca: los números grandes y, debajo, cómo va el año. Gemelo de `ProfileRockData.kt`.
struct ProfileRockData: View {
    let m: ProfilePageData
    @Binding var ui: ProfileStatsChoice
    let go: (ProfileRoute) -> Void
    @State private var days = false

    var body: some View {
        let done = ui.inYear(m.journal.done)
        let facts = ClimbCharts.shared.facts(entries: done)
        VStack(alignment: .leading, spacing: 8) {
            YearPill(years: JournalStatsCalculator.shared.availableYears(entries: m.journal.done), ui: $ui)
            if m.person.own { YearGoalTile { go(.goal) } }
            pair(DataTile("checkmark.circle", "\(facts.ascents)", L("pf_ascents_rock")) { go(.diary(filter: nil, uid: m.uid)) },
                 DataTile("calendar", "\(facts.days)", L("pf_days_rock")) { days = true })
            pair(DataTile("gauge", DecimalsKt.oneDecimal(value: facts.perDay, lang: LanguageManager.shared.effectiveCode), L("pf_per_day")),
                 DataTile("mountain.2", "\(facts.schools)", L("pf_schools")) { go(.schools(uid: m.uid)) })
            pair(DataTile("medal", facts.maxGrade?.uppercased() ?? "—", L(m.person.own ? "pf_your_max" : "pf_their_max")) { go(.diary(filter: DiaryKey.hardest, uid: m.uid)) },
                 DataTile("flag", "\(m.journal.projects.count)", L("pf_projects")) { go(.projects(uid: m.uid)) })
            pair(DataTile("bolt", "\(facts.flashPercent) %", L("pf_flash")), DataTile("eye", "\(facts.onsightPercent) %", L("pf_onsight")))
            if !done.isEmpty { season(done) }
            if m.person.own { ShareStatsButton(m: m, ui: ui, done: done) }
        }
        .padding(.top, 11)
        .sheet(isPresented: $days) {
            RockDaysSheet(own: m.person.own, done: done, journal: m.journal) { route in
                days = false
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { go(route) }
            }
        }
    }

    private func pair(_ a: DataTile, _ b: DataTile) -> some View { HStack(spacing: 8) { a; b }.fixedSize(horizontal: false, vertical: true) }

    /// Rachas, trimestres, el mejor mes y el año frente al anterior.
    @ViewBuilder private func season(_ done: [JournalSession]) -> some View {
        let summary = JournalStatsCalculator.shared.summary(entries: done, allEntries: m.journal.entries, today: todayIso())
        let progress = JournalStatsCalculator.shared.progression(entries: done, today: todayIso())
        let quarters = progress.maxGradePerQuarter.suffix(5).map { (q: ($0.first as String?) ?? "", g: ($0.second as String?) ?? "") }
        if !quarters.isEmpty {
            PanelTitle(L("pf_quarters"))
            HStack(spacing: 6) {
                ForEach(quarters, id: \.q) { q in
                    VStack(spacing: 5) {
                        GradePill(grade: q.g)
                        Text(L("pf_quarter", q.q.components(separatedBy: "-Q").last ?? "", String(q.q.prefix(4).suffix(2)))).font(Cumbre.mono(10, .medium))
                            .foregroundStyle(Cumbre.ink2).lineLimit(1).minimumScaleFactor(0.6)
                    }
                    .padding(.vertical, 9).padding(.horizontal, 2).frame(maxWidth: .infinity).background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 12))
                }
            }
        }
        let weeks = progress.weeksOut.map { $0.boolValue }
        PanelTitle(L("pf_weeks"))
        HStack(spacing: 4) {
            ForEach(Array(weeks.enumerated()), id: \.offset) { _, out in RoundedRectangle(cornerRadius: 5).fill(out ? Cumbre.ok : Cumbre.paper).frame(height: 18) }
        }
        PanelLine(L(m.person.own ? "pf_weeks_own" : "pf_weeks_other", weeks.filter { $0 }.count, weeks.count))
        if summary.currentStreakWeeks > 0 { PanelLine(LP("pf_streak", Int(summary.currentStreakWeeks))) }
        if let best = summary.bestMonth {
            Button { ui.chooseYear(String(best.prefix(4))); ui.month = best; ui.rockTab = .months } label: {
                PanelLine(L("pf_best_month", monthName(best), Int(summary.bestMonthCount))).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
        if summary.projectsFallen > 0 { PanelLine(LP("pf_projects_fallen", Int(summary.projectsFallen))) }
        if let year = ui.year { versus(year) }
    }

    @ViewBuilder private func versus(_ year: String) -> some View {
        if let n = Int(year) {
            let c = GoalCalculator.shared.compareYears(entries: m.journal.done, year: year)
            if c.previousAscents > 0 {
                PanelTitle(L("pf_versus", year, "\(n - 1)"))
                versusRow(L("goal_ascents"), "\(c.ascents)", "\(c.previousAscents)")
                versusRow(L("goal_days"), "\(c.days)", "\(c.previousDays)")
                versusRow(L("pf_max"), c.maxGrade?.uppercased() ?? "—", c.previousMaxGrade?.uppercased() ?? "—")
            }
        }
    }

    private func versusRow(_ label: String, _ now: String, _ before: String) -> some View {
        HStack(spacing: 0) {
            Text(label).foregroundStyle(Cumbre.ink2).frame(maxWidth: .infinity, alignment: .leading)
            Text(now).fontWeight(.bold).foregroundStyle(Cumbre.ink)
            Text("  ·  \(before)").foregroundStyle(Cumbre.ink2)
        }
        .font(.system(size: 13)).padding(.vertical, 2)
    }
}

private struct PanelLine: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View { Text(text).font(.system(size: 13)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading) }
}

struct DataTile: View {
    let icon: String
    let value: String
    let label: String
    let onTap: (() -> Void)?
    init(_ icon: String, _ value: String, _ label: String, onTap: (() -> Void)? = nil) { self.icon = icon; self.value = value; self.label = label; self.onTap = onTap }
    var body: some View {
        Button { onTap?() } label: {
            HStack(spacing: 10) {
                Image(systemName: icon).font(.system(size: 16)).foregroundStyle(Cumbre.terra).frame(width: 20)
                VStack(alignment: .leading, spacing: 1) {
                    Text(value).font(Cumbre.serif(18, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.5)
                    Text(label).font(.system(size: 12)).foregroundStyle(Cumbre.ink2).multilineTextAlignment(.leading)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(.horizontal, 11).padding(.vertical, 7).frame(maxWidth: .infinity, minHeight: 52, maxHeight: .infinity)
            .background(Cumbre.paper, in: RoundedRectangle(cornerRadius: 15)).contentShape(Rectangle())
        }
        .buttonStyle(.plain).allowsHitTesting(onTap != nil)
    }
}

/// Todos los días que ha escalado en roca; al tocar uno se ve qué hizo.
private struct RockDaysSheet: View {
    let own: Bool
    let done: [JournalSession]
    let journal: ProfileJournalState
    let go: (ProfileRoute) -> Void
    @State private var open: String?

    var body: some View {
        let days = Dictionary(grouping: done, by: \.date).sorted { $0.key > $1.key }
        FloatingSheet(title: L(own ? "pf_days_own" : "pf_days_other")) {
            LazyVStack(spacing: 0) {
                ForEach(days, id: \.key) { day, list in
                    if day != days.first?.key { RowRule() }
                    Button { open = open == day ? nil : day } label: {
                        HStack(spacing: 8) {
                            Text(shortDay(day)).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
                            Text(LP("pf_ascents_count", list.count)).font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                            Image(systemName: open == day ? "chevron.up" : "chevron.down").font(.system(size: 13)).foregroundStyle(Cumbre.ink2)
                        }
                        .frame(minHeight: 46).contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    if open == day {
                        ForEach(list, id: \.id) { e in
                            let info = journal.info[e.id]
                            AscentRow(e, info, detail: ascentPlace(e, info, withDate: false), onTap: ProfileRoute.line(e, info).map { route in { go(route) } })
                        }
                    }
                }
            }
        }
    }
}

/// Mis números en una imagen, de la modalidad elegida.
private struct ShareStatsButton: View {
    let m: ProfilePageData
    let ui: ProfileStatsChoice
    let done: [JournalSession]
    @State private var working = false

    var body: some View {
        WideButton(L("pf_share_stats"), look: .soft, enabled: !working, icon: "square.and.arrow.up") {
            working = true
            Task {
                let route = ui.discipline == ProfileStatsChoice.route
                let chosen = done.filter { Diary.shared.isRoute(e: $0) == route }
                let s = JournalStatsCalculator.shared.summary(entries: chosen, allEntries: m.journal.logged, today: todayIso())
                await ShareStatsImage.share(periodLabel: ui.year.map { L("MI %@ EN ROCA", $0) } ?? L("MI DIARIO EN ROCA"),
                                            disciplineLabel: L(route ? "VÍA" : "BLOQUE"), summary: s, maxGrade: s.pyramid.first?.first as String?,
                                            progression: JournalStatsCalculator.shared.progression(entries: chosen, today: todayIso()))
                working = false
            }
        }
        .padding(.top, 6)
    }
}
