import MapLibre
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
