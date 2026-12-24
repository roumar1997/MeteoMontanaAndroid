import SwiftUI
import Shared

/// Quién es: foto con su aureola, nombre, a quién sigue y quién le sigue, y su título. Gemela de `ProfileIdentityCard.kt`.
struct ProfileIdentityCard: View {
    let person: ProfilePerson
    let rewards: UserRewards?
    let go: (ProfileRoute) -> Void
    let onPhotoChanged: () -> Void
    @ObservedObject private var badges = UserBadgeStore.shared
    @ObservedObject private var effects = TitleEffectsModel.shared

    /// Las figuras del efecto dan vueltas por fuera del círculo: la foto se encoge un poco y la tarjeta les deja sitio.
    private var effect: Bool {
        guard let b = badges.badges[person.uid], !b.titleHidden else { return false }
        return effects.find(b.titleEffect) != nil
    }

    var body: some View {
        HStack(spacing: 0) {
            ProfilePhoto(person: person, size: effect ? 50 : 58, animated: effect, onChanged: onPhotoChanged)
                .frame(width: effect ? 118 : 100).frame(minHeight: effect ? 122 : 104)
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 5) {
                    Text(person.name).font(Cumbre.serif(22, .bold)).foregroundStyle(Cumbre.ink).lineLimit(1).minimumScaleFactor(0.5)
                    VerifiedCheck(uid: person.uid, size: 18)
                }
                Text("@\(person.handle)").font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2).lineLimit(1)
                FlowLayoutView(spacing: 14) {
                    count(person.following, L("pf_following"), .following)
                    count(person.followers, LP("pf_followers", Int(person.followers ?? 0)), .followers)
                }
                .guideTarget("profile.follows")
                ProfileTags(person: person, rewards: rewards) { go(.title) }
            }
            .frame(maxWidth: .infinity, alignment: .leading).padding(.trailing, 10).padding(.vertical, 8)
        }
        .background(RoundedRectangle(cornerRadius: 24, style: .continuous).fill(Cumbre.bg).shadow(color: .black.opacity(0.2), radius: 4, y: 2))
    }

    private func count(_ n: Int64?, _ label: String, _ mode: FollowListMode) -> some View {
        Button { go(.follows(uid: person.uid, mode: mode)) } label: {
            (Text(n.map { "\($0)" } ?? "—").fontWeight(.bold).foregroundColor(Cumbre.ink) + Text(" \(label)"))
                .font(.system(size: 13.5)).foregroundStyle(Cumbre.ink2).lineLimit(1).padding(.vertical, 6).contentShape(Rectangle())
        }
        .buttonStyle(.plain).disabled(person.locked)
    }
}

/// Título, si escala vías o bloque, y lo que se ha ganado. En lo mío se toca para elegirlo; en lo de otros, cuenta qué es.
struct ProfileTags: View {
    let person: ProfilePerson
    let rewards: UserRewards?
    let onTitle: () -> Void
    @State private var info: TagInfo?

    private struct TagInfo: Identifiable { let text: String; var id: String { text } }

    var body: some View {
        let own: (() -> Void)? = person.own ? onTitle : nil
        FlowLayoutView(spacing: 4) {
            if let r = rewards {
                if !r.titleHidden { TitleTag(rewards: r) { if person.own { onTitle() } else { info = TagInfo(text: titleInfoText(r)) } } }
                if let type = r.climberType { SmallTag(climberLabel(type), Cumbre.onSoftTerra, Cumbre.softTerra, own) }
                else if person.own { SmallTag(L("pf_choose_type"), Cumbre.onSoftTerra, Cumbre.softTerra, onTitle) }
                if let a = r.featuredAchievement.flatMap({ AchievementsCalculator.shared.byId(id: $0) }) {
                    SmallTag("★ \(achievementText(a))", tierColor(a.tier), tierColor(a.tier).opacity(0.14), own)
                }
                if r.badges.contains("TRUSTED") {
                    SmallTag(L("badge_trusted"), Cumbre.ok, Cumbre.ok.opacity(0.18)) { info = TagInfo(text: L("badge_trusted_info")) }
                }
            }
            if person.premium { SmallTag(L("pf_premium"), Cumbre.onSoftTerra, Cumbre.softTerra, nil) }
            if person.followsMe { SmallTag(L("public_profile_screen_v2_te_sigue"), Cumbre.ink2, Cumbre.paper, nil) }
        }
        .padding(.top, 2)
        .sheet(item: $info) { i in FloatingSheet(title: L("pf_title_info")) { SheetNote(i.text) } footer: { EmptyView() } }
    }
}

/// Lo mismo que se ve bajo el nombre, para enseñar cómo queda al elegirlo.
struct RewardTags: View {
    let rewards: UserRewards
    var body: some View {
        FlowLayoutView(spacing: 5) {
            if rewards.titleHidden { SmallTag(L("pf_no_title"), Cumbre.ink2, .clear, nil) } else { TitleTag(rewards: rewards) {} }
            if let type = rewards.climberType { SmallTag(climberLabel(type), Cumbre.onSoftTerra, Cumbre.softTerra, nil) }
            if let a = rewards.featuredAchievement.flatMap({ AchievementsCalculator.shared.byId(id: $0) }) {
                SmallTag("★ \(achievementText(a))", tierColor(a.tier), tierColor(a.tier).opacity(0.14), nil)
            }
        }
    }
}

struct TitleTag: View {
    let rewards: UserRewards
    let onTap: () -> Void
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let special = rewards.specialTitle?.nilIfBlank
        let level = Int(rewards.titleLevel)
        let text = special ?? rewardTitle(level)
        let shines = special != nil || level >= 50
        let gold = Color(hex: scheme == .dark ? 0xF1C644 : 0x8F6A00)
        let ink = special.flatMap { _ in colorFromHex(rewards.specialColor) } ?? (level >= 50 ? gold : rewardStyle(level).color)
        Button(action: onTap) {
            TagText(text: shines ? "✦ \(text) ✦" : text, color: ink)
                .overlay(Capsule().strokeBorder(special == nil && shines ? Color(hex: 0xC79A1B) : ink, lineWidth: 1)).contentShape(Capsule())
        }
        .buttonStyle(.plain)
    }
}

struct SmallTag: View {
    let text: String
    let color: Color
    let fill: Color
    let onTap: (() -> Void)?
    init(_ text: String, _ color: Color, _ fill: Color, _ onTap: (() -> Void)?) {
        self.text = text; self.color = color; self.fill = fill; self.onTap = onTap
    }
    var body: some View {
        let label = TagText(text: text, color: color).background(fill, in: Capsule())
        if let onTap { Button(action: onTap) { label.contentShape(Capsule()) }.buttonStyle(.plain) } else { label }
    }
}

private struct TagText: View {
    let text: String
    let color: Color
    var body: some View {
        Text(text).font(.system(size: 10.5, weight: .semibold)).foregroundStyle(color).lineLimit(1).minimumScaleFactor(0.7)
            .padding(.horizontal, 8).padding(.vertical, 3.5)
    }
}

func climberLabel(_ type: String?) -> String {
    switch type {
    case "ROUTES": return L("climber_routes")
    case "BOULDER": return L("climber_boulder")
    case "BOTH": return L("climber_both")
    default: return L("climber_none")
    }
}

/// Qué es su título y cómo se consigue.
@MainActor
func titleInfoText(_ r: UserRewards) -> String {
    if let special = r.specialTitle?.nilIfBlank {
        let base = L("title_info_special", special)
        guard let effect = TitleEffectsModel.shared.find(r.titleEffect) else { return base }
        switch effect.key {
        case "FAIRIES": return base + " " + L("title_info_fairies")
        case "DRAGONS": return base + " " + L("title_info_dragons")
        default: return base + " " + L("title_info_effect", effect.name)
        }
    }
    let level = Int(r.titleLevel)
    return level <= 0 ? L("title_info_starter", rewardTitle(0)) : L("title_info_level", rewardTitle(level), level, Int(r.approved))
}
