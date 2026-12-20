import SwiftUI
import Shared

// El viento en pantalla: flecha, rachas, pastilla de la lista, filas por hora y estelas del mapa. Espejo de
// WindViews.kt, SchoolListItem.kt y MapWind.kt de Android; las reglas viven en WindGuide (shared).

/// Entero de una lista de Kotlin que admite huecos.
func kotlinInt<T>(_ list: [T], _ i: Int) -> Int? {
    guard list.indices.contains(i) else { return nil }
    return ((list[i] as Any) as? KotlinInt)?.intValue
}

/// El punto cardinal en el idioma de la app (en inglés, oeste es «W»).
func compassLabel(_ fromDegrees: Int) -> String {
    let point = WindGuide.shared.compassFrom(fromDegrees: Int32(fromDegrees))
    return Bundle.main.preferredLocalizations.first == "en" ? point.replacingOccurrences(of: "O", with: "W") : point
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

/// Racha en km/h; las muy fuertes, en blanco sobre el color principal.
struct GustText: View {
    let kmh: Int
    var size: CGFloat = 9
    var body: some View {
        let strong = WindGuide.shared.isStrongGust(kmh: Int32(kmh))
        Text("\(kmh) km/h")
            .font(Cumbre.mono(size, strong ? .bold : .regular))
            .foregroundStyle(strong ? .white : Cumbre.terra)
            .lineLimit(1).minimumScaleFactor(0.5)
            .padding(.horizontal, strong ? 1 : 0)
            .background(strong ? Cumbre.terraFill : Color.clear, in: RoundedRectangle(cornerRadius: 3))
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

/// Bajo cada barra: lluvia (si la hay), flecha, viento y rachas.
struct HourWindRows: View {
    let score: SchoolScore
    let hours: Int

    var body: some View {
        let rain = score.hourlyRain.prefix(hours).map { $0.doubleValue }
        let anyRain = rain.contains { $0 > 0 }
        HStack(alignment: .top, spacing: 3) {
            ForEach(0..<hours, id: \.self) { i in
                VStack(spacing: 1) {
                    if anyRain {
                        let mm = rain.indices.contains(i) ? rain[i] : 0
                        small(mm > 0 ? String(format: "%.1fmm", mm) : " ", color: Cumbre.rain)
                    }
                    WindArrow(fromDegrees: kotlinInt(score.hourlyWindDirection, i))
                    if let kmh = kotlinInt(score.hourlyWind, i) {
                        small("\(kmh) km/h", color: Cumbre.ink, weight: .bold)
                    }
                    if let gust = kotlinInt(score.hourlyGusts, i) { GustText(kmh: gust, size: 8) }
                }
                .frame(maxWidth: .infinity)
            }
        }
    }

    private func small(_ text: String, color: Color, weight: Font.Weight = .regular) -> some View {
        Text(text).font(Cumbre.mono(8, weight)).foregroundStyle(color).lineLimit(1).minimumScaleFactor(0.5)
    }
}

/// Estelas con punta que corren HACIA donde sopla, girando con el mapa. No capturan toques.
struct WindStreaks: View {
    let fromDegrees: Int
    let speedKmh: Double
    let mapBearing: Double

    var body: some View {
        // Más viento, estelas más rápidas: de 6 s por pasada (flojo) a 1,5 s (vendaval).
        let seconds = 90 / min(60, max(15, speedKmh))
        let angle = Double(WindGuide.shared.headingDegrees(fromDegrees: Int32(fromDegrees))) - 90 - mapBearing
        TimelineView(.animation) { timeline in
            Canvas { context, size in
                let progress = timeline.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: seconds) / seconds
                context.fill(Path(CGRect(origin: .zero, size: size)),
                             with: .color(Color(red: 0.02, green: 0.13, blue: 0.24).opacity(0.22)))
                // Cuadrado que cubre la pantalla en cualquier giro.
                let span = hypot(size.width, size.height)
                context.translateBy(x: size.width / 2, y: size.height / 2)
                context.rotate(by: .degrees(angle))
                let lane: CGFloat = 58, length: CGFloat = 46, head: CGFloat = 6
                let stroke = StrokeStyle(lineWidth: 2.5, lineCap: .round)
                var row = 0
                while CGFloat(row) * lane < span {
                    for k in 0..<4 {
                        let phase = (progress + Double(k) / 4 + Double(row) * 0.37).truncatingRemainder(dividingBy: 1)
                        let x = -span / 2 - length + CGFloat(phase) * (span + length)
                        let y = -span / 2 + CGFloat(row) * lane + CGFloat(k * 17 % 3) * 6
                        let tip = CGPoint(x: x + length, y: y)
                        var tail = Path()
                        tail.move(to: CGPoint(x: x, y: y)); tail.addLine(to: tip)
                        context.stroke(tail, with: .linearGradient(Gradient(colors: [.clear, .white]),
                                                                   startPoint: CGPoint(x: x, y: y), endPoint: tip),
                                       style: stroke)
                        var arrow = Path()
                        arrow.move(to: CGPoint(x: tip.x - head, y: y - head)); arrow.addLine(to: tip)
                        arrow.addLine(to: CGPoint(x: tip.x - head, y: y + head))
                        context.stroke(arrow, with: .color(.white), style: stroke)
                    }
                    row += 1
                }
            }
        }
        .allowsHitTesting(false)
    }
}

/// El botón de viento del mapa: redondo, a la izquierda bajo la brújula; encendido, en el color principal.
struct WindMapButton: View {
    @Binding var on: Bool
    var body: some View {
        Button { on.toggle() } label: {
            Image(systemName: "wind")
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(on ? .white : Cumbre.ink)
                .frame(width: 34, height: 34)
                .background(on ? Cumbre.terraFill : Cumbre.bg, in: Circle())
                .overlay(Circle().stroke(Cumbre.rule, lineWidth: 1))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(L("Viento"))
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}
