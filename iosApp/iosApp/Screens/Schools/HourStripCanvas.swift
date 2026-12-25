import Shared
import SwiftUI

/// Las próximas horas de la tarjeta de una escuela: barras, hora, lluvia, flecha, viento y rachas. Gemelo de `HourStrip.kt`.
/// Todo en UN dibujo: con una vista por dato eran unas cincuenta por tarjeta, y la lista iba a tirones.
struct HourStripCanvas: View {
    let scores: [Int]
    let hours: [Int]
    let best: Int?
    let wind: SchoolScore?

    private static let room: CGFloat = 30
    private static let gap: CGFloat = 3
    private static let hourLine: CGFloat = 13
    private static let line: CGFloat = 11
    private static let arrow: CGFloat = 11

    private var shown: SchoolScore? { wind.flatMap { $0.hourlyWind.isEmpty ? nil : $0 } }
    private func rain(_ w: SchoolScore) -> [Double] { w.hourlyRain.prefix(scores.count).map { $0.doubleValue } }

    private var height: CGFloat {
        var h = Self.room + 4 + Self.hourLine
        if let w = shown {
            h += Self.arrow + Self.line * 2
            if rain(w).contains(where: { $0 > 0 }) { h += Self.line }
        }
        return h
    }

    var body: some View {
        Canvas { context, size in
            guard !scores.isEmpty else { return }
            let column = (size.width - Self.gap * CGFloat(scores.count - 1)) / CGFloat(scores.count)
            let x = { (i: Int) -> CGFloat in CGFloat(i) * (column + Self.gap) }
            for (i, v) in scores.enumerated() {
                context.fill(bar(x(i), column, v, inset: i == best ? 2 : 0), with: .color(Cumbre.score(v)))
                if i == best { context.stroke(bar(x(i), column, v, inset: 0.75), with: .color(Cumbre.ink), lineWidth: 1.5) }
            }
            var y = Self.room + 4
            for i in scores.indices where hours.indices.contains(i) {
                write(context, String(format: "%02d", hours[i]), Cumbre.mono(9.5, i == 0 ? .bold : .regular), i == 0 ? Cumbre.ink : Cumbre.ink2,
                      x: x(i), column: column, y: y, line: Self.hourLine)
            }
            y += Self.hourLine
            guard let w = shown else { return }
            let mm = rain(w)
            if mm.contains(where: { $0 > 0 }) {
                for (i, v) in mm.enumerated() where v > 0 {
                    write(context, String(format: "%.1fmm", v), Cumbre.mono(8), Cumbre.rain, x: x(i), column: column, y: y, line: Self.line)
                }
                y += Self.line
            }
            for i in scores.indices {
                if let from = kotlinInt(w.hourlyWindDirection, i) {
                    let turn = Double(WindGuide.shared.headingDegrees(fromDegrees: Int32(from))) - 90
                    arrow(context, at: CGPoint(x: x(i) + column / 2, y: y + Self.arrow / 2), degrees: turn)
                }
                let below = y + Self.arrow
                if let kmh = kotlinInt(w.hourlyWind, i) {
                    write(context, "\(kmh) km/h", Cumbre.mono(8, .bold), Cumbre.ink, x: x(i), column: column, y: below, line: Self.line)
                }
                if let gust = kotlinInt(w.hourlyGusts, i) {
                    let strong = WindGuide.shared.isStrongGust(kmh: Int32(gust))
                    write(context, "\(gust) km/h", Cumbre.mono(8, strong ? .bold : .regular), strong ? .white : Cumbre.terra,
                          x: x(i), column: column, y: below + Self.line, line: Self.line, fill: strong ? Cumbre.terraFill : nil)
                }
            }
        }
        .frame(height: height).frame(maxWidth: .infinity)
    }

    private func bar(_ x: CGFloat, _ width: CGFloat, _ score: Int, inset: CGFloat) -> Path {
        let tall = Self.room * CGFloat(max(12, score)) / 100
        let rect = CGRect(x: x + inset, y: Self.room - tall + inset, width: max(0, width - inset * 2), height: max(0, tall - inset * 2))
        return Path(roundedRect: rect, cornerRadii: RectangleCornerRadii(topLeading: 3, bottomLeading: 2, bottomTrailing: 2, topTrailing: 3))
    }

    /// Centrado en su columna; si no cabe (móvil estrecho), más pequeño.
    private func write(_ base: GraphicsContext, _ text: String, _ font: Font, _ color: Color, x: CGFloat, column: CGFloat, y: CGFloat, line: CGFloat,
                       fill: Color? = nil) {
        var context = base
        let resolved = context.resolve(Text(text).font(font).foregroundColor(color))
        let size = resolved.measure(in: CGSize(width: 200, height: 40))
        guard size.width > 0 else { return }
        let fit = min(1, column / size.width)
        context.translateBy(x: x + column / 2, y: y + line / 2)
        context.scaleBy(x: fit, y: fit)
        if let fill {
            let box = CGRect(x: -size.width / 2 - 1, y: -size.height / 2, width: size.width + 2, height: size.height)
            context.fill(Path(roundedRect: box, cornerRadius: 3), with: .color(fill))
        }
        context.draw(resolved, at: .zero, anchor: .center)
    }

    /// La misma flecha que `WindArrow`, mirando al este antes de girar.
    private func arrow(_ base: GraphicsContext, at center: CGPoint, degrees: Double) {
        var context = base
        context.translateBy(x: center.x, y: center.y)
        context.rotate(by: .degrees(degrees))
        let w = Self.arrow
        var path = Path()
        path.move(to: CGPoint(x: -w * 0.42, y: 0)); path.addLine(to: CGPoint(x: w * 0.42, y: 0))
        path.move(to: CGPoint(x: w * 0.08, y: -w * 0.3)); path.addLine(to: CGPoint(x: w * 0.42, y: 0)); path.addLine(to: CGPoint(x: w * 0.08, y: w * 0.3))
        context.stroke(path, with: .color(Cumbre.ink2), style: StrokeStyle(lineWidth: w * 0.13, lineCap: .round, lineJoin: .round))
    }
}
