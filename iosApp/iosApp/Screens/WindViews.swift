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
/// La gráfica se pinta UNA vez y la mueve Core Animation: redibujarla en cada fotograma frenaba el mapa al abrir
/// una piedra (Álvaro, 2026-12-20).
struct WindStreaks: UIViewRepresentable {
    let fromDegrees: Int
    let speedKmh: Double
    let mapBearing: Double

    func makeUIView(context: Context) -> WindStreaksView { WindStreaksView() }

    func updateUIView(_ view: WindStreaksView, context: Context) {
        let heading = Double(WindGuide.shared.headingDegrees(fromDegrees: Int32(fromDegrees)))
        view.apply(angle: CGFloat((heading - 90 - mapBearing) * .pi / 180), speedKmh: speedKmh)
    }
}

final class WindStreaksView: UIView {
    private static let period: CGFloat = 240
    private let rotator = CALayer()
    private let strip = CALayer()
    private var span: CGFloat = 0
    private var angle: CGFloat = 0
    private var seconds: Double = 4

    override init(frame: CGRect) {
        super.init(frame: frame)
        isUserInteractionEnabled = false
        clipsToBounds = true
        backgroundColor = UIColor(red: 0.02, green: 0.13, blue: 0.24, alpha: 0.22)
        layer.addSublayer(rotator)
        rotator.addSublayer(strip)
    }

    required init?(coder: NSCoder) { nil }

    func apply(angle: CGFloat, speedKmh: Double) {
        // Más viento, estelas más rápidas: de 6 s por pasada (flojo) a 1,5 s (vendaval).
        let pass = 90 / min(60, max(15, speedKmh))
        let newSeconds = pass * Double(Self.period) / Double(max(span, 400) + 46)
        let changed = abs(newSeconds - seconds) > 0.01
        self.angle = angle
        seconds = newSeconds
        rotate()
        if changed { animate() }
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        // Cuadrado que cubre la vista en cualquier giro.
        let needed = ceil(hypot(bounds.width, bounds.height))
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        rotator.bounds = CGRect(x: 0, y: 0, width: needed, height: needed)
        rotator.position = CGPoint(x: bounds.midX, y: bounds.midY)
        if needed != span, needed > 0 {
            span = needed
            let image = Self.streaks(width: needed + Self.period, height: needed)
            strip.contents = image.cgImage
            strip.contentsScale = image.scale
            strip.frame = CGRect(x: -Self.period, y: 0, width: needed + Self.period, height: needed)
            animate()
        }
        CATransaction.commit()
        rotate()
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        if window != nil { animate() }
    }

    private func rotate() {
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        rotator.setAffineTransform(CGAffineTransform(rotationAngle: angle))
        CATransaction.commit()
    }

    private func animate() {
        guard span > 0 else { return }
        let move = CABasicAnimation(keyPath: "transform.translation.x")
        move.fromValue = 0
        move.toValue = Self.period
        move.duration = seconds
        move.repeatCount = .infinity
        move.isRemovedOnCompletion = false
        strip.add(move, forKey: "wind")
    }

    /// El dibujo se repite cada `period` puntos, así que al desplazarlo esa distancia el bucle no se nota.
    private static func streaks(width: CGFloat, height: CGFloat) -> UIImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 2
        return UIGraphicsImageRenderer(size: CGSize(width: width, height: height), format: format).image { renderer in
            let context = renderer.cgContext
            context.setLineWidth(2.5)
            context.setLineCap(.round)
            let lane: CGFloat = 58, length: CGFloat = 46, head: CGFloat = 6
            let colors = [UIColor.white.withAlphaComponent(0).cgColor, UIColor.white.cgColor] as CFArray
            guard let fade = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors, locations: nil)
            else { return }
            var row = 0
            while CGFloat(row) * lane < height {
                let y = CGFloat(row) * lane + CGFloat(row * 7 % 3) * 6 + head
                var x = (CGFloat(row) * 0.37).truncatingRemainder(dividingBy: 1) * period - period
                while x < width {
                    context.saveGState()
                    context.clip(to: CGRect(x: x, y: y - 1.25, width: length, height: 2.5))
                    context.drawLinearGradient(fade, start: CGPoint(x: x, y: y),
                                               end: CGPoint(x: x + length, y: y), options: [])
                    context.restoreGState()
                    context.setStrokeColor(UIColor.white.cgColor)
                    context.move(to: CGPoint(x: x + length - head, y: y - head))
                    context.addLine(to: CGPoint(x: x + length, y: y))
                    context.addLine(to: CGPoint(x: x + length - head, y: y + head))
                    context.strokePath()
                    x += period
                }
                row += 1
            }
        }
    }
}

/// El botón «VIENTO» de arriba del mapa, junto a ORIENT.; encendido, en el color principal.
struct WindMapButton: View {
    @Binding var on: Bool
    var body: some View {
        Button { on.toggle() } label: {
            Text(L("Viento").uppercased())
                .font(Cumbre.mono(12, .bold)).tracking(0.6)
                .lineLimit(1).fixedSize()
                .foregroundStyle(on ? .white : Cumbre.terra)
                .padding(.horizontal, 11).padding(.vertical, 9)
                .background(on ? Cumbre.terraFill : Cumbre.bg, in: Capsule())
                .overlay(Capsule().stroke(Cumbre.terra, lineWidth: 1))
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}
