import SwiftUI
import Shared

/// Lo que una persona ha hecho en un rocódromo: su máximo, el reparto con la escala de esa sala y sus días. Gemela de
/// `GymVisitScreen.kt`.
struct GymVisitView: View {
    let uid: String?
    let gymId: Int64
    @StateObject private var diary = ProfileClimbModel()
    @StateObject private var home = HomeGymModel()
    @State private var logging: LogDay?
    @State private var nav: ProfileRoute?

    private struct LogDay: Identifiable { let day: Date; var id: String { IsoDay.text(day) } }
    private struct Share { let key: String; let count: Int; let isColor: Bool }
    private var own: Bool { uid == nil }

    var body: some View {
        let gym = diary.gym(gymId)
        let visit = diary.summary.byGym.first { $0.gymId == gymId }.map { GymBreakdown.shared.visitWithoutBoards(g: $0) }
        FullListPage(title: visit?.name ?? gym?.name ?? L("pf_gym_unknown"), onRefresh: { await load() }) {
            VStack(spacing: 10) {
                summary(visit)
                actions(gym)
                if home.failed { SheetNote(L("pf_home_gym_pending")) }
                MenuCard { MenuRow(icon: "house", label: L("gv_open")) { nav = .gym(gymId) } }
            }
            .padding(.bottom, 10)
            if let visit { details(visit, canEdit: own && gym != nil) }
        }
        .profileRoutes($nav)
        .task { await load() }
        .sheet(item: $logging) { d in
            if let gym { WorkoutPage(gym: gym, day: d.day) { Task { await diary.load(uid: uid) } }.risen() }
        }
    }

    private func load() async {
        if own { await home.load() }
        await diary.load(uid: uid)
    }

    @ViewBuilder private func summary(_ visit: GymSummaryGym?) -> some View {
        if let v = visit {
            MenuCard {
                VStack(spacing: 10) {
                    HStack(spacing: 12) {
                        GradePill(grade: v.maxGrade)
                        TwoLines([LP("gv_ascents", Int(v.ascents)), gymProjects(v.items), LP("gv_sessions", Int(v.sessions))].compactMap { $0 }.joined(separator: " · "),
                                 v.maxGrade.map { L(own ? "gv_max_here" : "gv_max_here_other", $0.uppercased()) } ?? L("gv_no_max"))
                    }
                    ShareStrip(items: v.items, colorOf: color)
                }
                .padding(.vertical, 8)
            }
        } else if !diary.loaded {
            ProgressView().tint(Cumbre.terra).padding(.vertical, 30)
        } else {
            MenuCard { SheetNote(L(diary.summaryKnown ? "gv_empty" : "gp_load_failed")).padding(.vertical, 8) }
        }
    }

    private func color(_ key: String) -> Color? { diary.colorHexFor(gymId: gymId, key: key).flatMap { colorFromHex($0) } }

    private func actions(_ gym: Gym?) -> some View {
        let mine = home.current?.id == gymId
        return VStack(spacing: 8) {
            if own && gym != nil { WideButton(L("gv_log"), icon: "plus") { logging = LogDay(day: Date()) } }
            WeightedRow(spacing: 8) {
                if own, let gym { WideButton(L(mine ? "gv_mine" : "gv_make_mine"), look: .soft, enabled: !mine, icon: mine ? "checkmark" : "house") { home.set(gym) }.rowWeight(1) }
                WideButton(L("gv_directions"), look: .soft, enabled: gym != nil, icon: "arrow.triangle.turn.up.right.diamond") {
                    if let gym { openDirections(lat: gym.lat, lon: gym.lon) }
                }
                .rowWeight(1)
            }
        }
    }

    @ViewBuilder private func details(_ v: GymSummaryGym, canEdit: Bool) -> some View {
        let shares = GymBreakdown.shared.byColor(items: v.items).map { Share(key: $0.key, count: Int($0.count), isColor: true) }
            + GymBreakdown.shared.byGrade(items: v.items).reversed().map { Share(key: ($0.first as String?) ?? "", count: $0.second?.intValue ?? 0, isColor: false) }
        let top = shares.map { $0.count }.max() ?? 1
        ListCard(rows: shares, id: { $0.key }, header: { GroupTitle(title: L("gv_grades"), count: shares.reduce(0) { $0 + $1.count }) }, row: { shareRow($0, top) })
        ListCard(rows: v.days, id: { $0.date }, header: { GroupTitle(title: L("gv_days"), count: Int(v.sessions)) }, row: { d in
            Button { if let day = IsoDay.date(d.date) { logging = LogDay(day: day) } } label: { dayRow(d, canEdit) }.buttonStyle(.plain).disabled(!canEdit)
        })
    }

    private func shareRow(_ s: Share, _ top: Int) -> some View {
        WeightedRow(spacing: 10) {
            Text(s.isColor ? holdColorLabel(s.key) : s.key.uppercased()).font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink)
                .frame(maxWidth: .infinity, alignment: .leading).rowWeight(0.5)
            HStack(spacing: 10) {
                ShareBar(part: s.count, top: top, color: s.isColor ? color(s.key) ?? Cumbre.ink2 : gradeBarColor(s.key), edge: s.isColor)
                Text("\(s.count)").font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.ink)
            }
            .rowWeight(1)
        }
        .frame(minHeight: 42)
    }

    /// Un día de entreno; en el mío, tocarlo lo abre para corregirlo.
    private func dayRow(_ d: GymSummaryDay, _ canEdit: Bool) -> some View {
        let onBoards = Int(GymBreakdown.shared.boardCount(items: d.items)), rest = Int(d.ascents) - onBoards
        let detail = [rest > 0 ? LP("gv_ascents", rest) : nil, onBoards > 0 ? L("gv_on_boards", onBoards) : nil, gymProjects(d.items)].compactMap { $0 }.joined(separator: " · ")
        return HStack(spacing: 10) {
            TwoLines(fullDay(d.date), detail.isEmpty ? L("gv_none_that_day") : detail)
            GradePill(grade: GymBreakdown.shared.maxGrade(items: GymBreakdown.shared.withoutBoards(items: d.items)))
            if canEdit { Image(systemName: "pencil").font(.system(size: 15)).foregroundStyle(Cumbre.ink2).accessibilityHidden(true) }
        }
        .padding(.vertical, 6).frame(minHeight: 52).contentShape(Rectangle())
    }
}
