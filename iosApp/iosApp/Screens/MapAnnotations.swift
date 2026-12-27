import MapLibre
import Shared
import UIKit

/// Annotation con el marcador adjunto (evita resolver por título, que colisiona
/// cuando dos elementos comparten nombre).
final class CumbreAnnotation: MLNPointAnnotation {
    var marker: CumbreMarker!
}

/// El nombre de un sector: va aparte de su pin, por encima de las piedras, que lo tapaban (Álvaro, 2026-12-26).
final class SectorNameAnnotation: MLNPointAnnotation {
    var text = ""
}

/// El nombre de una zona, con cuántas piedras tiene.
final class AreaNameAnnotation: MLNPointAnnotation {
    var text = ""
    var count = 0
}

/// El velo claro de una zona y su contorno.
final class AreaVeil: MLNPolygon {
    static let color = UIColor(rgb: 0xF4F2EC)
    static let alpha: CGFloat = 0.34
}
final class AreaOutline: MLNPolyline {}

extension SectorArea {
    var signature: String {
        let ring = outline.map { String(format: "%.5f,%.5f", $0.lat, $0.lon) }.joined(separator: "_")
        return "\(id)|\(name ?? "")|\(count)|\(String(format: "%.5f,%.5f", label.lat, label.lon))|\(ring)"
    }

    /// Lo que hay que poner en el mapa, de abajo arriba.
    var annotations: [MLNAnnotation] {
        var list: [MLNAnnotation] = []
        if let first = outline.first {
            var ring = (outline + [first]).map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }
            list = [AreaVeil(coordinates: &ring, count: UInt(ring.count)), AreaOutline(coordinates: &ring, count: UInt(ring.count))]
        }
        if let name {
            let a = AreaNameAnnotation()
            a.coordinate = CLLocationCoordinate2D(latitude: label.lat, longitude: label.lon)
            a.text = name
            a.count = Int(count)
            list.append(a)
        }
        return list
    }
}

extension MLNAnnotationView {
    /// Una imagen que va siempre por encima de los marcadores y no recoge toques: son de lo que tenga debajo.
    static func still(_ annotation: MLNAnnotation, _ image: UIImage) -> MLNAnnotationView {
        let view = MLNAnnotationView(annotation: annotation, reuseIdentifier: nil)
        view.frame = CGRect(origin: .zero, size: image.size)
        view.addSubview(UIImageView(image: image))
        view.isUserInteractionEnabled = false
        return view
    }
}
