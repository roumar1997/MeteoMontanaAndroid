import SwiftUI
import Shared

/// Cómo te ven: si escalas vías o bloque, tu título y el logro que enseñas. Se guarda al tocarlo. Gemela de
/// `ProfileTitleScreen.kt`.
struct ProfileTitlePage: View {
    @StateObject private var vm = RewardsModel()
    @StateObject private var journal = ProfileJournalModel()
    @State private var picking = false
    @Environment(\.dismiss) private var dismiss
    private let levels = UserRewards.companion.LEVELS.map { $0.intValue }

    var body: some View {
        FullPage(L("pf_title_page"), onClose: { dismiss() }) {
            if vm.failed { PageNote(L("pf_action_failed")) }
            if let r = vm.rewards {
                PageCard(L("pf_how_they_see_you")) { RewardTags(rewards: r) }
                MenuTitle(L("pf_choose_type"))
                FlowLayoutView(spacing: 6) {
                    ForEach(UserRewards.companion.CLIMBER_TYPES, id: \.self) { t in ChoicePill(climberLabel(t), r.climberType == t) { save(type: t) } }
                    ChoicePill(L("pf_rather_not"), r.climberType == nil) { save(type: "") }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                MenuTitle(L("pf_your_title"), note: progress(r))
                MenuCard { titles(r) }
                featured(r)
            } else if vm.failed {
                WideButton(L("pf_retry"), look: .soft) { Task { await vm.load(uid: nil) } }
            } else { PageNote(L("pf_loading")) }
        }
        .toolbar(.hidden, for: .navigationBar).hidesFloatingChrome()
        .task {
            await vm.load(uid: nil)
            await journal.loadIfNeeded(uid: nil)
        }
        .sheet(isPresented: $picking) { if let r = vm.rewards { featuredSheet(r) } }
    }

    private func save(type: String? = nil, level: Int? = nil, featured: String? = nil, hidden: Bool? = nil) {
        Task { await vm.update(climberType: type, titleLevel: level, featured: featured, titleHidden: hidden) }
    }

    private func progress(_ r: UserRewards) -> String {
        let unlocked = LP("pf_titles_unlocked", Int(r.approved), r.unlockedLevels.count, levels.count, Int(r.approved))
        guard let next = r.nextLevel?.intValue else { return unlocked }
        return unlocked + "\n" + L("pf_next_title", rewardTitle(next), next - Int(r.approved))
    }

    @ViewBuilder private func titles(_ r: UserRewards) -> some View {
        MenuRow(icon: "eye.slash", label: L("pf_no_title"), tint: Cumbre.ink2, labelColor: Cumbre.ink2, on: r.titleHidden) { save(hidden: true) }
        if let special = r.specialTitle?.nilIfBlank {
            // El que ha puesto un admin manda sobre los de nivel: elegir otro no se vería.
            let color = colorFromHex(r.specialColor) ?? Color(hex: 0xB8860B)
            RowRule()
            MenuRow(icon: "trophy", label: special, detail: L("pf_special_title"), tint: color, labelColor: color, on: !r.titleHidden) { save(hidden: false) }
        } else {
            ForEach(Array(levels.reversed()), id: \.self) { level in
                let open = level <= Int(r.level), style = rewardStyle(level), color = open ? style.color : Cumbre.ink2
                RowRule()
                MenuRow(icon: open ? style.symbol : "lock", label: rewardTitle(level), detail: level > 0 ? L("pf_title_from", level) : nil, tint: color,
                        labelColor: color, on: !r.titleHidden && Int(r.titleLevel) == level) { if open { save(level: level, hidden: false) } }
            }
        }
    }

    private func featured(_ r: UserRewards) -> some View {
        let current = r.featuredAchievement.flatMap { AchievementsCalculator.shared.byId(id: $0) }
        return MenuCard { MenuRow(icon: "trophy", label: L("pf_featured"), detail: current.map { achievementText($0) } ?? L("pf_featured_none")) { picking = true } }
    }

    /// Uno de los conseguidos, o ninguno.
    private func featuredSheet(_ r: UserRewards) -> some View {
        let mine = journal.state.achievements.filter { $0.unlocked }.sorted { tierRank($0.tier) > tierRank($1.tier) }
        let pick: (String) -> Void = { picking = false; save(featured: $0) }
        return FloatingSheet(title: L("pf_featured")) {
            LazyVStack(alignment: .leading, spacing: 0) {
                MenuRow(icon: "eye.slash", label: L("pf_featured_none"), tint: Cumbre.ink2, labelColor: Cumbre.ink2, on: r.featuredAchievement?.nilIfBlank == nil) { pick("") }
                if mine.isEmpty { SheetNote(L(journal.state.loading ? "pf_loading" : "pf_achievements_none")) }
                ForEach(mine, id: \.id) { a in
                    RowRule()
                    MenuRow(icon: "trophy", label: achievementText(a), detail: rarityLine(a, journal.state.rarity), tint: tierColor(a.tier), labelColor: tierColor(a.tier),
                            on: a.id == r.featuredAchievement) { pick(a.id) }
                }
            }
        }
    }
}
