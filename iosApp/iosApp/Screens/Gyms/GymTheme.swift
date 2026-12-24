import SwiftUI
import UIKit
import Shared

// Colores y piezas visuales de rocódromos. Espejo de `GymTone.kt` y `GymComponents.kt` de Android: los mismos
// tokens (tabla de docs/rocodromos/PARIDAD.md §3), nunca hex sueltos en las pantallas.

enum GymTone {
    /// Relleno (con blanco encima), texto/borde y fondo suave de un tipo de rocódromo.
    struct Colors {
        let fill: Color
        let text: Color
        var soft: Color { text.opacity(0.14) }
    }

    /// Azul municipal: el relleno cambia poco en oscuro; el texto se aclara para leerse.
    private static let municipalFill = Cumbre.dyn(0x2563C7, 0x2B64C4)
    private static let municipalText = Cumbre.dyn(0x2563C7, 0x7BA3EE)
    private static let freeFill = Cumbre.dyn(0x3F6B4A, 0x3F6B4A)

    static func colors(_ kind: GymKind) -> Colors {
        switch kind {
        case .municipal: return Colors(fill: municipalFill, text: municipalText)
        case .free: return Colors(fill: freeFill, text: Cumbre.ok)
        default: return Colors(fill: Cumbre.terraFill, text: Cumbre.terra)
        }
    }

    /// El azul de las etiquetas de modalidad (el mismo de «municipal»).
    static let discipline = municipalText

    /// El mismo relleno como UIColor para los marcadores del mapa (bitmaps).
    static func fillUIColor(_ kind: GymKind, dark: Bool) -> UIColor {
        switch kind {
        case .municipal: return UIColor(rgb: dark ? 0x2B64C4 : 0x2563C7)
        case .free: return UIColor(rgb: 0x3F6B4A)
        default: return UIColor(rgb: dark ? 0xC85018 : 0xC2410C)
        }
    }

    /// Nombre del icono del tipo en el catálogo de assets (importados de docs/rocodromos/icons).
    static func glyph(_ kind: GymKind) -> String {
        switch kind {
        case .municipal: return "gym_ic_municipal"
        case .free: return "gym_ic_free_wall"
        default: return "gym_ic_gym"
        }
    }
}

/// Cuadrado redondeado del color del tipo con su icono en blanco (fila de la lista y tarjeta del mapa).
struct GymKindBadge: View {
    let kind: GymKind
    var size: CGFloat = 52

    var body: some View {
        RoundedRectangle(cornerRadius: size / 4.3, style: .continuous)
            .fill(GymTone.colors(kind).fill)
            .frame(width: size, height: size)
            .overlay(
                Image(GymTone.glyph(kind)).renderingMode(.template).resizable().scaledToFit()
                    .foregroundStyle(.white).frame(width: size * 0.5, height: size * 0.5)
            )
    }
}

/// Estrella de favorito (rellena y terracota si lo es) con zona de toque de 40 pt; la lista y la tarjeta del mapa la comparten.
struct GymFavoriteStar: View {
    let isFavorite: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: isFavorite ? "star.fill" : "star").font(.system(size: 20))
                .foregroundStyle(isFavorite ? Cumbre.terra : Cumbre.ink2)
                .frame(width: 40, height: 40).contentShape(Circle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(L(isFavorite ? "gym_favorite_remove" : "gym_favorite_add"))
    }
}

/// Etiqueta pequeña: píldora de fondo suave y texto del mismo color.
struct GymTag: View {
    let text: String
    let color: Color

    var body: some View {
        Text(text).font(.system(size: 12, weight: .semibold)).foregroundStyle(color).lineLimit(1)
            .padding(.horizontal, 9).padding(.vertical, 3)
            .background(color.opacity(0.14), in: Capsule())
    }
}

/// Etiquetas de una ficha: tipo, cadena, modalidad, precio y estado de apertura. Pasan a otra línea si no caben.
struct GymTags: View {
    let gym: Gym
    let status: GymOpenStatus
    var showKind = true

    var body: some View {
        FlowLayoutView(spacing: 6) {
            if showKind { GymTag(text: GymPresentation.kindLabel(gym.kind), color: GymTone.colors(gym.kind).text) }
            if showKind, let chain = gym.chain, !chain.trimmingCharacters(in: .whitespaces).isEmpty {
                GymTag(text: chain, color: Cumbre.ink2)
            }
            ForEach(GymPresentation.disciplineChips(gym), id: \.self) { GymTag(text: $0, color: GymTone.discipline) }
            if let tag = GymPresentation.priceTag(gym) {
                GymTag(text: tag, color: gym.isFree ? Cumbre.ok : GymTone.colors(.commercial).text)
            }
            // Un cerrado definitivamente dice solo «Cerrado»: su horario ya no vale.
            if gym.closed {
                GymTag(text: L("gym_closed_tag"), color: Cumbre.bad)
            } else if let open = GymPresentation.openStatusText(status) {
                GymTag(text: open, color: (status is GymOpenStatus.Open || status is GymOpenStatus.AlwaysOpen) ? Cumbre.ok : Cumbre.ink2)
            }
        }
    }
}
