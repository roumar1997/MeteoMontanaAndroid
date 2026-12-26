import SwiftUI
import Shared

// El viento en pantalla: flecha, rachas, pastilla de la lista y filas por hora. Espejo de
// WindViews.kt y SchoolListItem.kt de Android; las reglas viven en WindGuide (shared).

/// Entero de una lista de Kotlin que admite huecos.
func kotlinInt<T>(_ list: [T], _ i: Int) -> Int? {
    guard list.indices.contains(i) else { return nil }
    return ((list[i] as Any) as? KotlinInt)?.intValue
}

/// Flecha que apunta HACIA donde va el viento. Sin dato, hueco del mismo tamaño.
struct WindArrow: View {
    let fromDegrees: Int?
    var size: CGFloat = 11
    var body: some View {
        if let from = fromDegrees {
            Image(systemName: "arrow.right")
                .font(.system(size: size * 0.9, weight: .bold))
                .foregroundStyle(Cumbre.ink2)
                .frame(width: size, height: size)
                .rotationEffect(.degrees(Double(WindGuide.shared.headingDegrees(fromDegrees: Int32(from))) - 90))
        } else {
            Color.clear.frame(width: size, height: size)
        }
    }
}

/// Racha en km/h: en gris, y solo las muy fuertes en el color principal (Álvaro, 2026-12-26).
struct GustText: View {
    let kmh: Int
    var size: CGFloat = 9
    var body: some View {
        let strong = WindGuide.shared.isStrongGust(kmh: Int32(kmh))
        Text("\(kmh) km/h")
            .font(Cumbre.mono(size, strong ? .bold : .regular))
            .foregroundStyle(strong ? Cumbre.terra : Cumbre.ink2)
            .lineLimit(1).minimumScaleFactor(0.5)
    }
}

/// «Mucho viento · 28 km/h» en el color principal, o el viento de ahora en gris.
struct WindPill: View {
    let score: SchoolScore
    var body: some View {
        if let speed = WindGuide.shared.cardSpeed(hourlyWind: Array(score.hourlyWind.prefix(10))) {
            let kmh = speed.intValue
            let strong = WindGuide.shared.isStrongSpeed(kmh: Int32(kmh))
            Text(strong ? L("Mucho viento · %@ km/h", kmh) : L("Viento %@ km/h", kmh))
                .font(.system(size: 11, weight: .semibold))
                .foregroundStyle(strong ? .white : Cumbre.ink2)
                .lineLimit(1)
                .padding(.horizontal, 8).padding(.vertical, 3)
                .background(strong ? Cumbre.terraFill : Cumbre.paper, in: Capsule())
        }
    }
}
