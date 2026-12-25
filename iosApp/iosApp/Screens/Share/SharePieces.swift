import Shared
import SwiftUI

/// Foto aérea con el punto en `center`. Gemela de `ShareMap` de Android.
struct ShareMap: View {
    let lat: Double
    let lon: Double
    let width: CGFloat
    let height: CGFloat
    let center: CGPoint
    var zoom = 17
    var side: CGFloat = 128

    private struct Tile: Identifiable { let id: String; let at: CGPoint }

    private var tiles: [Tile] {
        let reach = max(center.x, width - center.x, center.y, height - center.y)
        let span = Double(reach * 2 / side)
        return MapTiles.shared.around(lat: lat, lon: lon, zoom: Int32(zoom), width: span, height: span).compactMap { t in
            let at = CGPoint(x: center.x + side * CGFloat(t.dx), y: center.y + side * CGFloat(t.dy))
            guard at.x < width, at.y < height, at.x + side > 0, at.y + side > 0 else { return nil }
            return Tile(id: MapTiles.shared.satelliteUrl(x: t.x, y: t.y, zoom: Int32(zoom)), at: at)
        }
    }

    var body: some View {
        ZStack(alignment: .topLeading) {
            Color(hex: 0x3B3A2C)
            ForEach(tiles) { t in ShareImage(url: t.id, side: 256).frame(width: side, height: side).offset(x: t.at.x, y: t.at.y) }
        }
        .frame(width: width, height: height, alignment: .topLeading).clipped()
    }
}

/// Punto naranja con halo: aquí está.
struct SharePin: View {
    var small = false
    private var orange: Color { Color(hex: 0xF0531C) }
    var body: some View {
        let dot: CGFloat = small ? 14 : 22
        Circle().fill(.white).frame(width: dot, height: dot).overlay(Circle().fill(orange).padding(3))
            .frame(width: small ? dot : 40, height: small ? dot : 40)
            .background(Circle().fill(small ? Color.clear : orange.opacity(0.35)))
    }
}

/// Foto con sus líneas llenando el hueco, corrida para que se vean. Si alguna se saldría, la foto va entera sobre ella misma
/// desenfocada. Con `focus`, esa línea va gruesa y el resto fino. `clear` = lo que tapa el texto por abajo.
struct ShareTopo: View {
    let url: String
    let lines: [StoneLine]
    let focus: String?
    var clear: CGFloat = 0
    var whole = false
    @EnvironmentObject private var loads: ShareLoads

    var body: some View {
        GeometryReader { geo in
            let spot = loads.image(url).map { place($0.size, in: geo.size) }
            ZStack(alignment: .topLeading) {
                if spot?.whole == true && !whole { BlurredPhoto(url: url).frame(width: geo.size.width, height: geo.size.height) }
                if let spot {
                    ZStack {
                        ShareImage(url: url)
                        Canvas { ctx, size in ShareTopoPainter.paint(ctx, lines: lines, focus: focus, size: size) }
                    }
                    .frame(width: spot.width, height: spot.height).offset(x: spot.left, y: spot.top)
                } else { ShareImage(url: url) }
            }
            .frame(width: geo.size.width, height: geo.size.height, alignment: .topLeading).clipped()
        }
    }

    private func place(_ photo: CGSize, in box: CGSize) -> PhotoSpot {
        let points = lines.filter { focus == nil || $0.line.id == focus }.flatMap { TopoParse.points($0.line.linePath) }
        let xs: [KotlinDouble] = points.map { KotlinDouble(double: Double($0.x)) }
        let ys: [KotlinDouble] = points.map { KotlinDouble(double: Double($0.y)) }
        let width = Double(max(photo.width, 1)), height = Double(max(photo.height, 1))
        return Shared.PhotoFill.shared.place(photoWidth: width, photoHeight: height, boxWidth: Double(box.width), boxHeight: Double(box.height), clear: Double(clear), xs: xs, ys: ys, whole: whole)
    }
}

/// La misma foto en pequeñito y estirada: queda desenfocada.
struct BlurredPhoto: View {
    let url: String
    @EnvironmentObject private var loads: ShareLoads
    var body: some View {
        GeometryReader { geo in
            let ratio = loads.image(url, side: 14).map { $0.size.width / max($0.size.height, 1) } ?? 1
            let w = max(geo.size.width, geo.size.height * ratio)
            ShareImage(url: url, side: 14).frame(width: w, height: w / ratio)
                .position(x: geo.size.width / 2, y: geo.size.height / 2)
        }
        .overlay(Color(hex: 0x141412).opacity(0.4)).clipped()
    }
}

enum ShareTopoPainter {
    /// Siempre con su número arriba y su salida abajo (PIE, SIT…): sin ellos no se sabe por dónde empieza ni dónde acaba.
    static func paint(_ ctx: GraphicsContext, lines: [StoneLine], focus: String?, size: CGSize) {
        guard let target = lines.first(where: { $0.line.id == focus }) else { return draw(ctx, lines, size, width: 3) }
        for other in lines where other.line.id != target.line.id { draw(ctx, [other], size, width: 2.2) }
        // La que se comparte: continua, gruesa y con borde blanco, para que se vea en una miniatura.
        let points = TopoParse.points(target.line.linePath).map { CGPoint(x: $0.x * size.width, y: $0.y * size.height) }
        if points.count > 1 {
            let path = Path { $0.addLines(points) }
            ctx.stroke(path, with: .color(.white), style: StrokeStyle(lineWidth: 8.4, lineCap: .round, lineJoin: .round))
            ctx.stroke(path, with: .color(shareLineColor(target.line.grade)), style: StrokeStyle(lineWidth: 5.4, lineCap: .round, lineJoin: .round))
        }
        draw(ctx, [target], size, width: 0, big: 1.25)
    }

    private static func draw(_ ctx: GraphicsContext, _ lines: [StoneLine], _ size: CGSize, width: CGFloat, big: CGFloat = 1) {
        let vias = lines.map { TopoVia(number: $0.number, grade: $0.line.grade, startType: $0.line.startType, points: TopoParse.points($0.line.linePath)) }
        TopoPainter.paint(GraphicsContextTarget(ctx: ctx), vias: vias, size: size, style: TopoStyle(
            lineWidth: width, darkOutlineWidth: width > 0 ? width + 3 : 0, dash: [12, 9], badgeOuter: 9 * big, badgeInner: 7.4 * big, badgeText: 10 * big,
            startOuter: 10.5 * big, startInner: 8.8 * big, startText: 7 * big, fanStartSpacing: 22, fanEndSpacing: 25))
    }
}

/// Color del grado; los fáciles van en arena, que el blanco se pierde sobre blanco.
func shareLineColor(_ grade: String?) -> Color {
    let style = GradeColor.style(grade)
    return style.dark ? GradePill.easy : style.stroke
}

/// El grado en grande, como título de la imagen.
struct ShareGrade: View {
    let grade: String?
    let size: CGFloat
    var body: some View {
        if let grade = grade?.nilIfBlank {
            Text(grade.uppercased()).font(.system(size: size, weight: .bold)).lineLimit(1).fixedSize()
                .foregroundStyle(GradeColor.style(grade).dark ? Color(hex: 0x1C1C1A) : .white)
                .padding(.horizontal, size * 0.62).padding(.vertical, size * 0.24)
                .background(shareLineColor(grade), in: RoundedRectangle(cornerRadius: size * 0.42, style: .continuous))
        }
    }
}

/// Pie: el logo, dónde es y la nota de hoy (si se sabe).
struct ShareFooter: View {
    let title: String
    let detail: String
    var score: Int?
    var body: some View {
        HStack(spacing: 10) {
            Image("logo_cumbre").resizable().scaledToFill().frame(width: 40, height: 40).clipShape(Circle())
            VStack(alignment: .leading, spacing: 1) {
                Text(title).font(Cumbre.serif(19, .bold)).lineLimit(1)
                Text(detail).font(.system(size: 12.5)).lineLimit(1)
            }
            .foregroundStyle(.white).frame(maxWidth: .infinity, alignment: .leading)
            if let score {
                VStack(spacing: 0) {
                    Text("\(score)").font(Cumbre.serif(21, .bold))
                    Text(L("fl_share_today")).font(.system(size: 11))
                }
                .foregroundStyle(.white).padding(.horizontal, 12).padding(.vertical, 5)
                .background(Cumbre.score(score), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            }
        }
    }
}

/// De quién es el satélite: hay que decirlo siempre que se use.
struct ShareMapCredit: View {
    var body: some View { Text(verbatim: "Esri").font(.system(size: 7.5)).foregroundStyle(.white.opacity(0.7)).padding(6) }
}

/// Texto blanco con sombra sobre la imagen; con `color`, liso.
struct ShareWords: View {
    let text: String
    let size: CGFloat
    var serif = false
    var bold = false
    var opacity: Double = 1
    var color: Color?

    init(_ text: String, _ size: CGFloat, serif: Bool = false, bold: Bool = false, opacity: Double = 1, color: Color? = nil) {
        self.text = text; self.size = size; self.serif = serif; self.bold = bold; self.opacity = opacity; self.color = color
    }

    var body: some View {
        Text(text).font(serif ? Cumbre.serif(size, .bold) : .system(size: size, weight: bold ? .bold : .medium)).lineLimit(1)
            .foregroundStyle(color ?? .white.opacity(opacity)).shadow(color: .black.opacity(color == nil ? 0.6 : 0), radius: 2)
    }
}

/// Oscurece arriba, en medio y abajo para que el texto blanco se lea siempre.
struct ShareShade: View {
    let top: Double
    let middle: Double
    let bottom: Double
    var body: some View {
        let dark = Color(hex: 0x141412)
        LinearGradient(stops: [.init(color: dark.opacity(top), location: 0), .init(color: dark.opacity(middle), location: 0.4),
                               .init(color: dark.opacity(middle), location: 0.6), .init(color: dark.opacity(bottom), location: 1)],
                       startPoint: .top, endPoint: .bottom)
    }
}

extension View {
    /// Pegado a una esquina de la imagen entera.
    func shareCorner(_ alignment: Alignment, _ format: ShareFormat) -> some View {
        frame(width: ShareFormat.width, height: format.height, alignment: alignment)
    }
}
