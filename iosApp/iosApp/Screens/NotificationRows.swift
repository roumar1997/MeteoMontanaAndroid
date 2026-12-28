import SwiftUI
import Shared

// Color del iconito de la esquina según el tipo (mismos valores que NotificationRows.kt).
private let cornerBlue = Color(red: 0x3B / 255, green: 0x7D / 255, blue: 0xD8 / 255)
private let cornerRed = Color(red: 0xD6 / 255, green: 0x45 / 255, blue: 0x45 / 255)
private let cornerGreen = Color(red: 0x4F / 255, green: 0x7A / 255, blue: 0x3A / 255)
private let cornerGold = Color(red: 0xC9 / 255, green: 0xA2 / 255, blue: 0x4A / 255)

private func cornerIcon(_ type: String) -> (symbol: String, color: Color) {
    switch type {
    case "NEW_FOLLOWER", "FOLLOW_REQUEST", "FOLLOW_ACCEPTED": return ("person.fill.badge.plus", cornerBlue)
    case "FEED_LIKE", "FEED_COMMENT_LIKE": return ("heart.fill", cornerRed)
    case "FEED_COMMENT": return ("bubble.left.fill", cornerGreen)
    case "FEED_MENTION": return ("at", cornerGreen)
    case "MEETUP_NEW", "MEETUP_JOINED": return ("person.3.fill", cornerGold)
    default: return ("bell.fill", cornerGold)
    }
}

/// Quién, qué ha hecho y cuándo; con un punto si aún no se ha leído. Gemela de `NotificationRow` (Android).
struct NotificationRowView: View {
    let g: NotificationGroup
    let first: Bool
    @ObservedObject var follow: FollowModel
    let onOpen: () -> Void

    private var n: Shared.Notification { g.lead }

    var body: some View {
        VStack(spacing: 0) {
            if !first { RowRule() }
            HStack(spacing: 12) {
                avatar
                text.font(.system(size: 14.5)).foregroundStyle(Cumbre.ink).lineLimit(5).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
                trailing
                if g.unread { Circle().fill(Cumbre.terra).frame(width: 9, height: 9).accessibilityLabel(L("notif_unread")) }
            }
            .padding(.vertical, 10).frame(minHeight: 64)
        }
        .padding(.horizontal, Floating.side + 14).contentShape(Rectangle()).onTapGesture(perform: onOpen).accessibilityAddTraits(.isButton)
    }

    // «**usuario** acción · hace X». Los avisos antiguos (sin actor) siguen con título y cuerpo.
    private var text: Text {
        let age = Text(" · " + notificationDateLabel(n.createdAt)).foregroundColor(Cumbre.ink2)
        guard !NotificationPhrases.shared.fromTeam(type: n.type), let who = n.actorName else {
            var t = Text(n.title).fontWeight(.bold)
            // Text no admite `+=` (no es FloatingPoint): se suma con `+` y se avisa a SwiftLint.
            // swiftlint:disable:next shorthand_operator
            if let b = n.body, !b.isEmpty { t = t + Text(" · " + b) }
            return t + age
        }
        let many = g.others > 0
        let subject = (n.subject ?? "").isEmpty ? nil : n.subject
        var t = Text(who).fontWeight(.bold)
        if many {
            t = t + Text(" " + L("notif_and") + " ") + Text(L("notif_n_more", Int(g.others))).fontWeight(.bold)
        }
        return t + Text(" " + action(many: many, subject: subject)) + age
    }

    private func action(many: Bool, subject: String?) -> String {
        if let phrased = NotificationPhrases.shared.action(type: n.type, many: many, postPhrase: n.postPhrase,
                                                           lang: LanguageManager.shared.effectiveCode) {
            return phrased
        }
        switch n.type {
        case "NEW_FOLLOWER": return L("notif_act_follow")
        case "FOLLOW_REQUEST": return L("notif_act_request")
        case "FOLLOW_ACCEPTED": return L("notif_act_accepted")
        case "FEED_LIKE":
            if many { return subject != nil ? L("notif_act_like_many_of", subject!) : L("notif_act_like_many") }
            return subject != nil ? L("notif_act_like_of", subject!) : L("notif_act_like")
        case "FEED_COMMENT":
            return subject != nil ? L("notif_act_comment_of", subject!) : L("notif_act_comment")
        case "FEED_COMMENT_LIKE": return many ? L("notif_act_comment_like_many") : L("notif_act_comment_like")
        case "FEED_MENTION": return L("notif_act_mention")
        case "MEETUP_NEW": return subject != nil ? L("notif_act_meetup_of", subject!) : L("notif_act_meetup")
        default: return n.body ?? ""
        }
    }

    // Foto redonda real (con la aureola de su título) o la inicial; iconito del tipo en la esquina.
    private var avatar: some View {
        ZStack(alignment: .bottomTrailing) {
            if NotificationPhrases.shared.fromTeam(type: n.type) {
                Image("logo_cumbre").resizable().scaledToFill()
                    .frame(width: 44, height: 44).clipShape(Circle())
            } else if let url = n.actorPhotoUrl {
                AvatarCircle(url: url, size: 44, uid: n.actorUid)
            } else {
                Text(String((n.actorName ?? n.title).trimmingCharacters(in: .whitespaces).prefix(1)).uppercased())
                    .font(.system(size: 17, weight: .semibold)).foregroundStyle(Cumbre.ink2)
                    .frame(width: 44, height: 44).background(Cumbre.paper2).clipShape(Circle())
            }
            if !NotificationPhrases.shared.fromTeam(type: n.type) {
                let icon = cornerIcon(n.type)
                Image(systemName: icon.symbol).font(.system(size: 10, weight: .bold)).foregroundStyle(.white)
                    .frame(width: 20, height: 20).background(icon.color).clipShape(Circle())
                    .overlay(Circle().stroke(Cumbre.cardBg, lineWidth: 2))
                    .offset(x: 4, y: 2)
            }
        }
        .frame(width: 48, height: 48)
    }

    @ViewBuilder private var trailing: some View {
        if n.type == "NEW_FOLLOWER", let uid = n.actorUid {
            FollowPill(uid: uid, name: n.actorName ?? "", model: follow)
        } else if let t = n.thumbUrl, let u = URL(string: t) {
            CachedImage(url: u) { img in img.resizable().scaledToFill() } placeholder: { Rectangle().fill(Cumbre.paper) }
                .frame(width: 44, height: 44).clipShape(RoundedRectangle(cornerRadius: 10))
        } else if NotificationTarget.companion.of(n: n) != nil { MenuChevron() }
    }
}

/// «hace 2 h», «Ayer», «hace 3 días» o «10 ago»: la fecha cruda no se enseña nunca. La hora del servidor es UTC; «Ayer» va por día
/// natural. Mismas reglas que `notificationAge` (Android).
func notificationDateLabel(_ createdAt: String, now: Date = Date()) -> String {
    let parser = DateFormatter()
    parser.dateFormat = "yyyy-MM-dd'T'HH:mm:ss"
    parser.locale = Locale(identifier: "en_US_POSIX")
    parser.timeZone = TimeZone(identifier: "UTC")
    guard let created = parser.date(from: String(createdAt.prefix(19))) else { return String(createdAt.prefix(10)) }
    let minutes = max(Int(now.timeIntervalSince(created) / 60), 0)
    let cal = Calendar.current
    let days = cal.dateComponents([.day], from: cal.startOfDay(for: created), to: cal.startOfDay(for: now)).day ?? 0
    if minutes < 1 { return L("feed_time_now") }
    if minutes < 60 { return L("feed_time_min", minutes) }
    if days <= 0 { return L("feed_time_hours", minutes / 60) }
    if days == 1 { return L("chat_day_yesterday") }
    if days < 7 { return LP("feed_time_days", days) }
    let out = DateFormatter()
    out.locale = LanguageManager.shared.locale
    out.setLocalizedDateFormatFromTemplate("d MMM")
    return out.string(from: created)
}
