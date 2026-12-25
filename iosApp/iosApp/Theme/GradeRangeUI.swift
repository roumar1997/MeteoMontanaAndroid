import Foundation
import Shared

/// Grados DOBLES ("7a/7a+") — espejo Swift de `GradeRange.kt` del shared.
/// Si se toca el Kotlin, tocar este (mismo patrón que GradeColor/TopoParse).
///
/// Se llama `GradeRangeUI` y no `GradeRange` para no chocar con el objeto
/// Kotlin del mismo nombre que SKIE exporta en el módulo `Shared`.
enum GradeRangeUI {
    static let sep = "/"

    /// Grado con el que se colorea/ordena: el primero del rango.
    static func base(_ grade: String?) -> String? {
        let first = (grade ?? "").components(separatedBy: sep).first ?? ""
        let t = first.trimmingCharacters(in: .whitespaces).uppercased()
        return t.isEmpty ? nil : t
    }

    /// Los grados que componen la selección actual (1 o 2, en orden).
    static func parts(_ grade: String?) -> [String] {
        (grade ?? "").components(separatedBy: sep)
            .map { $0.trimmingCharacters(in: .whitespaces).uppercased() }
            .filter { !$0.isEmpty }
    }

    static func contains(_ current: String?, _ candidate: String) -> Bool {
        parts(current).contains(candidate.trimmingCharacters(in: .whitespaces).uppercased())
    }

    /// Qué queda elegido al tocar un grado: dos solo si van seguidos (6A+/6B). La regla es la de `GradeRange.kt`.
    static func toggle(_ current: String?, _ tapped: String) -> String? { GradeRange.shared.toggle(current: current, tapped: tapped) }
}
