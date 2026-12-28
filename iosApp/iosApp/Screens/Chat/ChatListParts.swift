import SwiftUI
import Shared

/// «Con gente ahora»: una tarjeta por sitio, con su foto aérea o el terracota de los rocódromos.
struct PeopleNow: View {
    let places: [PlaceNow]
    let onOpen: (PlaceNow) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 5) {
                Image(systemName: "location").font(.system(size: 13)).accessibilityHidden(true)
                Text(L("chat_people_now")).font(.system(size: 12.5))
            }
            .foregroundStyle(Cumbre.ink2).padding(.horizontal, 4)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(places, id: \.place.chatId) { p in
                        // Dos llenan el ancho; con más, se deslizan.
                        Button { onOpen(p) } label: { card(p) }.buttonStyle(.plain).containerRelativeFrame(.horizontal) { w, _ in max(165, (w - 10) / 2) }
                    }
                }
            }
        }
        .padding(.vertical, 4)
    }

    private func card(_ p: PlaceNow) -> some View {
        let count = p.people > 0 ? L("here_count", Int(p.people)) : L("here_nobody")
        return VStack(alignment: .leading, spacing: 2) {
            Text(p.name).font(Cumbre.serif(17, .bold)).lineLimit(1)
            HStack(spacing: 5) {
                if p.people > 0 { Circle().fill(Color(hex: 0x59D07A)).frame(width: 8, height: 8) }
                Text([count, p.km.map { "\(Int($0.doubleValue.rounded())) km" }].compactMap { $0 }.joined(separator: " · ")).font(.system(size: 13)).lineLimit(1).minimumScaleFactor(0.8)
            }
        }
        .foregroundStyle(.white).padding(.horizontal, 12).padding(.vertical, 10).frame(maxWidth: .infinity, minHeight: 92, alignment: .bottomLeading)
        .background {
            if p.place is PresencePlaceGym {
                ChatArt.gym.overlay(alignment: .topTrailing) { Image(systemName: "mountain.2").font(.system(size: 40)).foregroundStyle(.white.opacity(0.35)).padding(8) }
            } else { AerialPhoto(lat: p.lat, lon: p.lon, zoom: 15).overlay(ChatArt.shade) }
        }
        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous)).contentShape(Rectangle())
    }
}

/// Una conversación de la lista.
struct ChatRowView: View {
    let row: ChatRow
    let first: Bool

    var body: some View {
        HStack(spacing: 12) {
            avatar
            VStack(alignment: .leading, spacing: 2) {
                Text(row.title).font(.system(size: 15.5, weight: .bold)).foregroundStyle(Cumbre.ink)
                Text(last).font(.system(size: 13, weight: row.pending ? .semibold : .regular)).foregroundStyle(row.pending ? Cumbre.ink : Cumbre.ink2)
            }
            .lineLimit(1).frame(maxWidth: .infinity, alignment: .leading)
            VStack(alignment: .trailing, spacing: 4) {
                Text(ChatDates.inList(row.atMillis?.int64Value)).font(.system(size: 11.5)).foregroundStyle(Cumbre.ink2).lineLimit(1)
                if row.unread > 0 { CountBadge(text: row.unread > 9 ? "9+" : "\(row.unread)", fill: row.muted ? Cumbre.ink2 : Cumbre.terraFill, ink: .white) }
            }
        }
        .padding(.horizontal, 14).padding(.vertical, 11)
        .overlay(alignment: .top) { if !first { Rectangle().fill(Cumbre.rule).frame(height: 1) } }
        .padding(.horizontal, Floating.side).contentShape(Rectangle())
        .accessibilityElement(children: .combine)
    }

    private var last: String {
        guard row.last.nilIfBlank != nil else { return L("chat_no_messages") }
        return row.from.isEmpty ? row.last : "\(row.from): \(row.last)"
    }

    private var place: Bool { row.kind == .school || row.kind == .gym }

    @ViewBuilder private var avatar: some View {
        let icon = place ? "mountain.2" : "person.2"
        if row.kind == .person { AvatarCircle(url: row.photoUrl, size: 50, uid: (row.target as? ChatTargetPerson)?.uid, name: row.title) } else if row.kind == .school || row.kind == .meetup, let lat = row.lat, let lon = row.lon {
            AerialPhoto(lat: lat.doubleValue, lon: lon.doubleValue, zoom: 15).frame(width: 50, height: 50)
                .overlay(alignment: .bottomTrailing) {
                    Image(systemName: icon).font(.system(size: 10, weight: .semibold)).foregroundStyle(.white).frame(width: 20, height: 20)
                        .background(Cumbre.terraFill, in: UnevenRoundedRectangle(topLeadingRadius: 8))
                }
                .clipShape(RoundedRectangle(cornerRadius: 12))
        } else {
            Circle().fill(row.kind == .group ? Color(hex: 0x4C6A57) : Cumbre.terraFill).frame(width: 50, height: 50).overlay(Image(systemName: icon).font(.system(size: 20)).foregroundStyle(.white))
        }
    }
}
