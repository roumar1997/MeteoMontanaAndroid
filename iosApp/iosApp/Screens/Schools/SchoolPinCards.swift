import SwiftUI
import Shared

// Las tarjetas del punto tocado en el mapa de Escuelas, Vías y bloques y Rocódromos. Gemelo de `SchoolPinCards.kt`.

/// Qué hace la tarjeta del punto tocado.
struct PinActions {
    let close: () -> Void
    let fix: () -> Void
}

/// La escuela tocada: su nota, la roca, a cuánto está y si está seca. `lines` = cuántas líneas ha encontrado la búsqueda.
struct SchoolPinCard: View {
    let school: School
    let score: Int?
    let dry: Bool?
    let distanceKm: Int?
    var lines: String?
    let onOpen: (String) -> Void
    let pin: PinActions

    var body: some View {
        let rock = school.rockType.flatMap { $0.trimmingCharacters(in: .whitespaces).isEmpty ? nil : rockLabel($0) }
        PinCard(title: school.name, detail: [rock, distanceKm.map { "\($0) km" }, lines].compactMap { $0 }.joined(separator: " · "),
                tag: dry.map { (text: L($0 ? "schools_card_dry_rock" : "schools_card_wet_rock"), color: $0 ? Cumbre.ok : rainBlue) },
                lat: school.lat, lon: school.lon, open: PinCardAction(label: L("tc_open_school")) { onOpen(school.id) },
                extra: PinCardAction(label: L("tc_fix"), run: pin.fix), onClose: pin.close) {
            ScoreRing(score: score, wet: dry == false, size: 48)
        }
    }
}

/// El rocódromo tocado: dónde está, a cuánto y si está abierto.
struct GymPinCard: View {
    let item: GymListItem
    let onOpen: (Int64) -> Void
    let pin: PinActions

    var body: some View {
        let gym = item.gym
        let status = gym.openStatusNow()
        let open = status is GymOpenStatus.Open || status is GymOpenStatus.AlwaysOpen
        let place = [gym.city, GymPresentation.distanceText(item.distanceKm?.doubleValue) ?? ""].filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty }
        PinCard(title: gym.name, detail: place.joined(separator: " · "),
                tag: GymPresentation.openStatusText(status).map { (text: $0, color: open ? Cumbre.ok : Cumbre.ink2) },
                lat: gym.lat, lon: gym.lon, open: PinCardAction(label: L("tc_open_gym")) { onOpen(gym.id) },
                extra: PinCardAction(label: L("tc_fix"), run: pin.fix), onClose: pin.close) {
            PinCardIcon(image: Image(GymTone.glyph(gym.kind)), tint: GymTone.colors(gym.kind).text)
        }
    }
}
