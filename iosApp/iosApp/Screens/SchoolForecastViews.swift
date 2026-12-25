import SwiftUI
import Shared
import CoreLocation
import UIKit
import PhotosUI
import FirebaseAuth

// Block (clase Kotlin) Identifiable por su id — para .sheet(item:).

// CUERPO DEL FORECAST y sus subvistas — espejo de ForecastBody.kt.
// (BestDayBar, muerta desde que el mejor día vive en la cabecera, eliminada.)

// MARK: - Hero (¿PUEDO ESCALAR HOY?)

// MARK: - Banda de roca

// MARK: - Heatmap (tira ancha)

// MARK: - Desglose de factores

// MARK: - Tiempo actual

// MARK: - Próximas 16 h

// MARK: - Condiciones ahora (8 celdas)

// MARK: - Día y mejor día

private func short(_ iso: String) -> String {
    if let t = iso.firstIndex(of: "T") { return String(iso[iso.index(after: t)...].prefix(5)) }
    return iso
}

/// Devuelve las próximas `count` horas A PARTIR DE LA HORA ACTUAL (no desde el
/// inicio del día). Espejo de "PRÓXIMAS 16 HORAS desde ahora" de Android.
private let hourFormatter: DateFormatter = {
    let f = DateFormatter()
    f.locale = Locale(identifier: "en_US_POSIX")
    f.dateFormat = "yyyy-MM-dd'T'HH:mm"
    return f
}()
private let dayInFormatter: DateFormatter = {
    let f = DateFormatter(); f.dateFormat = "yyyy-MM-dd"; return f
}()
private let dayOutFormatter: DateFormatter = {
    let f = DateFormatter(); f.locale = LanguageManager.shared.locale; f.dateFormat = "EEE d MMM"; return f
}()

private func trim(_ d: Double) -> String {
    d == d.rounded() ? "\(Int(d))" : String(format: "%.1f", d)
}

private func dayLabel(_ iso: String) -> String {
    guard let d = dayInFormatter.date(from: String(iso.prefix(10))) else { return iso }
    return dayOutFormatter.string(from: d).capitalized
}

// `Note` (clase Kotlin vía SKIE) ya tiene `id: String`; con esto vale para
// `.sheet(item:)` y `ForEach(id:)` sin envoltorios.
