import SwiftUI
import Shared

/// Miniatura de una vía: la foto recortada sobre SU línea, con el trazo del color del grado y borde blanco. Gemelo de `LineThumb.kt`.
struct LineThumb: View {
    let photoUrl: String?
    let linePath: String?
    let grade: String?
    var side: CGFloat = 54
    @State private var image: UIImage?

    var body: some View {
        ZStack(alignment: .topLeading) {
            Cumbre.paper
            if let photoUrl, !photoUrl.isEmpty {
                if let image { picture(image) }
            } else {
                Image(systemName: "mountain.2").font(.system(size: side * 0.36)).foregroundStyle(Cumbre.ink2).frame(width: side, height: side)
            }
        }
        .frame(width: side, height: side).clipShape(RoundedRectangle(cornerRadius: 12))
        .task(id: photoUrl) {
            guard let photoUrl, !photoUrl.isEmpty else { return }
            image = await ImageCache.image(photoUrl, maxPixel: Int(side * 9))
        }
        .accessibilityHidden(true)
    }

    private func picture(_ image: UIImage) -> some View {
        let points = TopoParse.points(linePath)
        let place = LineThumbCrop.shared.place(
            aspect: image.size.width / max(image.size.height, 1),
            points: points.map { KotlinPair(first: KotlinDouble(value: $0.x), second: KotlinDouble(value: $0.y)) })
        let w = place.width * side, h = place.height * side
        return ZStack(alignment: .topLeading) {
            Image(uiImage: image).resizable().frame(width: w, height: h)
            if points.count > 1 {
                let path = Path { p in
                    p.addLines(points.map { CGPoint(x: $0.x * w, y: $0.y * h) })
                }
                path.stroke(.white, style: StrokeStyle(lineWidth: 4.5, lineCap: .round, lineJoin: .round))
                path.stroke(GradeColor.color(grade), style: StrokeStyle(lineWidth: 2.6, lineCap: .round, lineJoin: .round))
            }
        }
        .frame(width: w, height: h, alignment: .topLeading)
        .offset(x: place.left * side, y: place.top * side)
    }
}

/// Trozo de satélite centrado en un punto. Gemelo de `AerialPhoto.kt`.
struct AerialPhoto: View {
    let lat: Double
    let lon: Double
    var zoom = 16

    var body: some View {
        GeometryReader { geo in
            let tiles = MapTiles.shared.around(lat: lat, lon: lon, zoom: Int32(zoom), width: Double(geo.size.width) / Self.tile, height: Double(geo.size.height) / Self.tile)
            ZStack(alignment: .topLeading) {
                Color(uiColor: UIColor(rgb: 0x5B5140))
                ForEach(Array(tiles.enumerated()), id: \.offset) { _, t in
                    if let url = URL(string: MapTiles.shared.satelliteUrl(x: t.x, y: t.y, zoom: Int32(zoom))) {
                        CachedImage(url: url) { $0.resizable() } placeholder: { Color.clear }
                            .frame(width: Self.tile, height: Self.tile)
                            .offset(x: geo.size.width / 2 + t.dx * Self.tile, y: geo.size.height / 2 + t.dy * Self.tile)
                    }
                }
            }
        }
        .clipped()
    }

    private static let tile = 128.0
}

/// Miniatura de satélite con un punto en el centro: dónde cae un sector.
struct MiniSatellite: View {
    let lat: Double
    let lon: Double
    var side: CGFloat = 48
    var body: some View {
        AerialPhoto(lat: lat, lon: lon).frame(width: side, height: side)
            .overlay { Circle().fill(.white).frame(width: 12, height: 12).overlay(Circle().fill(Cumbre.terra).frame(width: 8, height: 8)) }
            .clipShape(RoundedRectangle(cornerRadius: 12)).accessibilityHidden(true)
    }
}
