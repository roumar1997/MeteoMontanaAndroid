import SwiftUI
import Shared

/// Los logros de una persona (`uid` nil = los míos), por apartados y con lo difícil que es cada uno. Gemela de
/// `AchievementsScreen.kt`.
struct AchievementsPage: View {
    let uid: String?
    @StateObject private var vm = ProfileJournalModel()
    @State private var tier: AchievementTier?
    @State private var onlyGot = false
    @Environment(\.dismiss) private var dismiss
    private let groups: [AchievementGroup] = [.grades, .inADay, .totals, .volume, .style, .explore, .consistency, .projects]

    var body: some View {
        let all = vm.state.achievements
        FullPage(L("pf_achievements"), onClose: { dismiss() }) {
            if vm.state.loading { PageNote(L("pf_loading")) } else if vm.state.failed {
                PageNote(L("pf_action_failed"))
                WideButton(L("pf_retry"), look: .soft) { Task { await vm.load(uid: uid) } }
            } else {
                PageCard { progress(all) }
                tierChips(all)
                HStack {
                    Text(L("ach_filter_only_got")).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(Cumbre.ink).frame(maxWidth: .infinity, alignment: .leading)
                    CumbreSwitch(on: $onlyGot).accessibilityLabel(L("ach_filter_only_got"))
                }
                .padding(.horizontal, 4)
                let shown = all.filter { (tier == nil || $0.tier == tier) && (!onlyGot || $0.unlocked) }
                if shown.isEmpty { PageNote(L("pf_achievements_none")) }
                ForEach(groups, id: \.self) { g in group(g, shown.filter { $0.group == g }) }
            }
        }
        .toolbar(.hidden, for: .navigationBar).hidesFloatingChrome()
        .task { await vm.loadIfNeeded(uid: uid) }
    }

    @ViewBuilder private func progress(_ all: [Achievement]) -> some View {
        let got = all.filter { $0.unlocked }.count
        HStack(alignment: .firstTextBaseline, spacing: 8) {
            Text("\(got)").font(Cumbre.serif(28, .bold)).foregroundStyle(Cumbre.ink)
            Text(L("pf_of_total", all.count)).font(.system(size: 14)).foregroundStyle(Cumbre.ink2)
        }
        ShareBar(part: got, top: all.count, color: Cumbre.terraFill)
        HStack(alignment: .top, spacing: 4) {
            ForEach(AchievementTier.allCases, id: \.self) { t in
                let items = all.filter { $0.tier == t }
                VStack(spacing: 0) {
                    (Text("\(items.filter { $0.unlocked }.count)").font(Cumbre.serif(18, .bold)) + Text("/\(items.count)").font(.system(size: 12))).foregroundStyle(tierColor(t))
                    Text(tierName(t)).font(.system(size: 11)).foregroundStyle(Cumbre.ink2).lineLimit(1).minimumScaleFactor(0.7)
                }
                .frame(maxWidth: .infinity)
            }
        }
        .padding(.top, 4)
    }

    private func tierChips(_ all: [Achievement]) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ChoicePill(L("pf_all_tiers"), tier == nil) { tier = nil }
                ForEach(AchievementTier.allCases.filter { t in all.contains { $0.tier == t } }, id: \.self) { t in
                    ChoicePill(tierName(t), tier == t) { tier = tier == t ? nil : t }
                }
            }
        }
    }

    @ViewBuilder private func group(_ g: AchievementGroup, _ items: [Achievement]) -> some View {
        if !items.isEmpty {
            let sorted = items.sorted { $0.unlocked != $1.unlocked ? $0.unlocked : tierRank($0.tier) < tierRank($1.tier) }
            PageCard("\(groupName(g)) · \(items.filter { $0.unlocked }.count)/\(items.count)") {
                ForEach(Array(sorted.enumerated()), id: \.element.id) { i, a in
                    if i > 0 { RowRule() }
                    row(a)
                }
            }
        }
    }

    private func row(_ a: Achievement) -> some View {
        HStack(spacing: 12) {
            Image(systemName: a.unlocked ? "trophy" : "lock").font(.system(size: 16)).foregroundStyle(tierColor(a.tier)).frame(width: 38, height: 38)
                .background(tierColor(a.tier).opacity(0.16), in: Circle())
            TwoLines(achievementText(a), rarityLine(a, vm.state.rarity))
            if a.unlocked, let day = a.unlockedOn { Text(shortDay(day)).font(.system(size: 12)).foregroundStyle(Cumbre.ink2) }
        }
        .frame(minHeight: 44).opacity(a.unlocked ? 1 : 0.55)
    }

    private func groupName(_ g: AchievementGroup) -> String {
        switch g {
        case .grades: return L("Primer grado")
        case .inADay: return L("En un día")
        case .totals: return L("En total")
        case .volume: return L("Volumen")
        case .style: return L("Estilo")
        case .explore: return L("Explorar")
        case .consistency: return L("Constancia")
        default: return L("Proyectos")
        }
    }
}

/// «Raro · 12 % de escaladores». Con muy poca gente el porcentaje no dice nada: solo la dificultad.
func rarityLine(_ a: Achievement, _ rarity: AchievementRarity?) -> String {
    guard let rarity, rarity.totalUsers >= 5 else { return tierName(a.tier) }
    let pct = rarity.percentById[a.id]?.intValue ?? 0
    return "\(tierName(a.tier)) · " + (pct < 1 ? L("menos del 1% de escaladores") : L("%@% de escaladores", pct))
}
