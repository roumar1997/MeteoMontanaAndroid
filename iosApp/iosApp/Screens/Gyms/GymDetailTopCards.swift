import SwiftUI
import SafariServices
import Shared

/// Qué sitio es, dónde está y cómo llegar o llamar. Solo salen los botones que tienen dato.
struct GymPlaceCard: View {
    let gym: Gym
    let distanceKm: Double?
    let onWeb: (URL) -> Void

    private struct Place { let icon: String; let label: String; let action: () -> Void }

    var body: some View {
        PageCard {
            GymTags(gym: gym, status: gym.openStatusNow())
            let line = [address, GymPresentation.distanceText(distanceKm)].compactMap { $0 }.joined(separator: " · ")
            if !line.isEmpty { Text(line).font(.system(size: 14)).foregroundStyle(Cumbre.ink2).fixedSize(horizontal: false, vertical: true) }
            if gym.closed { SheetNote(L("gp_closed")) }
            let places = self.places
            ForEach(Array(stride(from: 0, to: places.count, by: 2)), id: \.self) { i in
                WeightedRow(spacing: 8) {
                    ForEach(i..<min(i + 2, places.count), id: \.self) { n in
                        WideButton(places[n].label, look: .soft, icon: places[n].icon, action: places[n].action).rowWeight(1)
                    }
                }
            }
        }
    }

    private var address: String? {
        if let a = gym.address?.nilIfBlank { return a }
        let names = [gym.city, gym.province].filter { $0.nilIfBlank != nil }
        return (names.first == names.last ? Array(names.prefix(1)) : names).joined(separator: ", ").nilIfBlank
    }

    private var places: [Place] {
        var all = [
            Place(icon: "arrow.triangle.turn.up.right.diamond", label: L("gym_directions")) { openDirections(lat: gym.lat, lon: gym.lon) },
            Place(icon: "map", label: L("gym_map_open")) { GymLinksIOS.openOnMap(gym) }
        ]
        if let phone = gym.phone?.nilIfBlank { all.append(Place(icon: "phone", label: L("gym_call")) { GymLinksIOS.dial(phone) }) }
        if let raw = gym.website?.nilIfBlank, let url = GymPresentation.webUrl(raw) { all.append(Place(icon: "globe", label: L("gym_web")) { onWeb(url) }) }
        if let raw = gym.instagram?.nilIfBlank, let url = GymPresentation.instagramUrl(raw) {
            all.append(Place(icon: "camera", label: L("gym_instagram")) { onWeb(url) })
        }
        return all
    }
}

/// Quién está aquí ahora, el botón «Aquí» (siempre lo pulsa la persona) y el chat, que se abre sin haberlo marcado.
struct GymPeopleCard: View {
    @ObservedObject var presence: PlacePresenceModel
    let onPeople: () -> Void
    let onChat: () -> Void

    var body: some View {
        let people = presence.people
        MenuCard {
            HStack(spacing: 10) {
                Button(action: onPeople) {
                    HStack(spacing: 10) {
                        if !people.isEmpty {
                            HStack(spacing: -12) { ForEach(people.prefix(3), id: \.uid) { p in AvatarCircle(url: p.photoUrl, size: 30, uid: p.uid, name: p.username ?? p.displayName) } }
                        }
                        TwoLines(people.isEmpty ? L("gp_people") : L("gym_here_now", people.count),
                                 L(presence.here ? "gym_here_you" : (people.isEmpty ? "gym_here_none" : "gym_section_who")))
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain).disabled(people.isEmpty)
                HereButton(model: presence)
            }
            .padding(.vertical, 8).frame(minHeight: 60)
            RowRule()
            MenuRow(icon: "bubble.left.and.bubble.right", label: L("gym_chat_open"), action: onChat)
        }
    }
}

/// Enlaces del rocódromo en iOS: llamar (abre el marcador), compartir y abrir el punto en Mapas.
enum GymLinksIOS {
    static func dial(_ phone: String) {
        let number = phone.filter { $0.isNumber || $0 == "+" }
        if let url = URL(string: "tel:\(number)") { UIApplication.shared.open(url) }
    }

    static func shareText(_ gym: Gym) -> String {
        let place = [gym.address, gym.city].compactMap { $0 }.filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty }
            .joined(separator: ", ")
        return [gym.name, place.isEmpty ? nil : place, "https://www.google.com/maps/search/?api=1&query=\(gym.lat),\(gym.lon)"]
            .compactMap { $0 }.joined(separator: "\n")
    }

    static func openOnMap(_ gym: Gym) {
        let q = gym.name.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        if let url = URL(string: "maps://?ll=\(gym.lat),\(gym.lon)&q=\(q)") { UIApplication.shared.open(url) }
    }
}

/// Web e Instagram de la ficha dentro de la app (SFSafariViewController), como las Custom Tabs de Android.
struct SafariSheet: UIViewControllerRepresentable {
    let url: URL
    func makeUIViewController(context: Context) -> SFSafariViewController { SFSafariViewController(url: url) }
    func updateUIViewController(_ vc: SFSafariViewController, context: Context) {}
}

/// Enlace que se abre en la hoja de Safari.
struct WebLink: Identifiable {
    let url: URL
    var id: String { url.absoluteString }
}
