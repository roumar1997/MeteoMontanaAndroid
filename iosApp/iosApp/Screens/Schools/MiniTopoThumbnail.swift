import SwiftUI
import Shared

// School (clase Kotlin) Identifiable por su id — para navigationDestination(item:).
extension School: Identifiable {}

/// P8: quita puntos consecutivos casi identicos (trazos antiguos fusionaban
/// los guiones y la linea salia continua en el buscador).
func dedupPoints(_ raw: [CGPoint]) -> [CGPoint] {
    var pts: [CGPoint] = []
    for pt in raw {
        if let last = pts.last, abs(pt.x - last.x) + abs(pt.y - last.y) < 0.004 { continue }
        pts.append(pt)
    }
    return pts
}

/// Miniatura de resultado: foto + trazo fino, SIN el badge de número/tipo de
/// inicio que usa TopoPhotoView (pensado para el visor grande) — a 44pt ese
/// badge tapaba la foto entera. Solo "se intuye" el trazo, como pidió Álvaro.
struct MiniTopoThumbnail: View {
    let photoUrl: String
    let points: [CGPoint]
    let grade: String?
    @State private var image: UIImage?

    var body: some View {
        ZStack {
            Cumbre.rule.opacity(0.15)
            if let image { Image(uiImage: image).resizable().scaledToFill().allowsHitTesting(false) }
            if points.count >= 2 {
                GeometryReader { geo in
                    Path { path in
                        let pts = points.map { CGPoint(x: $0.x * geo.size.width, y: $0.y * geo.size.height) }
                        path.move(to: pts[0])
                        for p in pts.dropFirst() { path.addLine(to: p) }
                    }
                    .stroke(GradeColor.color(grade), style: StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
                }
            }
        }
        .task(id: photoUrl) { image = await ImageCache.image(photoUrl, maxPixel: ImageCache.displayMaxPixel) }
    }
}
