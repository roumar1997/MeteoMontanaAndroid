import Shared
import SwiftUI

/// Las próximas horas de la tarjeta de una escuela: hora, nota, lluvia, viento con su flecha y rachas; se desliza. Gemelo de `HourStrip.kt`.
/// Todo en UN dibujo: con una vista por dato eran unas cincuenta por tarjeta, y la lista iba a tirones.
struct HourStripCanvas: View {
    let scores: [Int]
    let hours: [Int]
    let wind: SchoolScore?
    let best: Int?

    private static let column: CGFloat = 58
    private static let gap: CGFloat = 4
    private static let score: CGFloat = 22
    private static let line: CGFloat = 14
    private static let rowGap: CGFloat = 2
    private static let arrow: CGFloat = 10
    private static let arrowGap: CGFloat = 2

    private var shown: SchoolScore? { wind.flatMap { $0.hourlyWind.isEmpty ? nil : $0 } }
    private func rain(_ w: SchoolScore) -> [Double] { w.hourlyRain.prefix(scores.count).map { $0.doubleValue } }

    private var width: CGFloat { CGFloat(scores.count) * (Self.column + Self.gap) - Self.gap }
    private var height: CGFloat {
        var h = Self.line + Self.rowGap + Self.score
        if let w = shown {
            h += (Self.line + Self.rowGap) * 2
            if rain(w).contains(where: { $0 > 0 }) { h += Self.line + Self.rowGap }
        }
        return h
    }

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            Canvas { context, _ in draw(context) }.frame(width: max(0, width), height: height).padding(.horizontal, 12)
        }
        .frame(height: height)
    }

    private func draw(_ context: GraphicsContext) {
        let x = { (i: Int) -> CGFloat in CGFloat(i) * (Self.column + Self.gap) }
        var y: CGFloat = 0
        for i in scores.indices where hours.indices.contains(i) {
            write(context, L("rt_hour_label", String(format: "%02d", hours[i])), Cumbre.mono(11, i == 0 || i == best ? .bold : .regular),
                  i == best ? Cumbre.terra : (i == 0 ? Cumbre.ink : Cumbre.ink2), x: x(i), y: y)
        }
        y += Self.line + Self.rowGap
        for (i, v) in scores.enumerated() {
            let chip = CGRect(x: x(i), y: y, width: Self.column, height: Self.score)
            context.fill(Path(roundedRect: chip, cornerRadius: 7), with: .color(Cumbre.score(v)))
            if i == best {
                context.stroke(Path(roundedRect: chip.insetBy(dx: 1, dy: 1), cornerRadius: 6), with: .color(Cumbre.terra), lineWidth: 2)
            }
            write(context, "\(v)", Cumbre.mono(12.5, .bold), .white, x: x(i), y: y, line: Self.score)
        }
        y += Self.score + Self.rowGap
        guard let w = shown else { return }
        let mm = rain(w)
        if mm.contains(where: { $0 > 0 }) {
            for (i, v) in mm.enumerated() where v > 0 {
                write(context, "\(ForecastHours.decimal(v)) mm", Cumbre.mono(10, .bold), Cumbre.rain, x: x(i), y: y)
            }
            y += Self.line + Self.rowGap
        }
        for i in scores.indices {
            // La flecha va delante de su número, y los dos centrados en la columna.
            if let kmh = kotlinInt(w.hourlyWind, i) {
                let text = L("fl_kmh", kmh), font = Cumbre.mono(10)
                if let from = kotlinInt(w.hourlyWindDirection, i) {
                    let lead = Self.arrow + Self.arrowGap
                    let number = min(Self.column - lead, context.resolve(Text(text).font(font)).measure(in: CGSize(width: 200, height: 40)).width)
                    let turn = Double(WindGuide.shared.headingDegrees(fromDegrees: Int32(from))) - 90
                    arrow(context, at: CGPoint(x: x(i) + (Self.column - lead - number) / 2 + Self.arrow / 2, y: y + Self.line / 2), degrees: turn)
                    write(context, text, font, Cumbre.ink, x: x(i) + lead, y: y, width: Self.column - lead)
                } else {
                    write(context, text, font, Cumbre.ink, x: x(i), y: y)
                }
            }
            if let gust = kotlinInt(w.hourlyGusts, i) {
                let strong = WindGuide.shared.isStrongGust(kmh: Int32(gust))
                write(context, L("fl_kmh", gust), Cumbre.mono(10, strong ? .bold : .regular), strong ? Cumbre.terra : Cumbre.ink2,
                      x: x(i), y: y + Self.line + Self.rowGap)
            }
        }
    }

    /// Centrado en su columna; un viento de tres cifras se encoge lo justo para caber.
    private func write(_ base: GraphicsContext, _ text: String, _ font: Font, _ color: Color, x: CGFloat, y: CGFloat, line: CGFloat = HourStripCanvas.line,
                       width: CGFloat = HourStripCanvas.column) {
        var context = base
        let resolved = context.resolve(Text(text).font(font).foregroundColor(color))
        let size = resolved.measure(in: CGSize(width: 200, height: 40))
        guard size.width > 0 else { return }
        let fit = min(1, width / size.width)
        context.translateBy(x: x + width / 2, y: y + line / 2)
        context.scaleBy(x: fit, y: fit)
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
