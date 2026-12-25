import SwiftUI
import Shared
import CoreLocation
import UIKit
import PhotosUI
import FirebaseAuth

// Block (clase Kotlin) Identifiable por su id — para .sheet(item:).

// HELPERS COMPARTIDOS del detalle: formatos, CÓMO LLEGAR, títulos de sección.
// (ShareConditionsButton, muerta —el toolbar usa ShareLink directo—, eliminada.)

extension Block: Identifiable {}
extension Approach: Identifiable {}

/// Resumen de condiciones para compartir como texto.
func conditionsShareSummary(_ forecast: Forecast) -> String {
    // Formato WhatsApp (los *asteriscos* son negrita allí) + nuestro enlace
    // inteligente: abre la app si la tienes, o la página con las stores si no.
    // Espejo exacto de shareSchool() en Android.
    let c = forecast.current
    var text = "🧗 *\(forecast.schoolName)*\n"
    text += L("📊 Índice *%@/100* (%@)\n", Int(c.score), c.scoreLabel)
    if let w = forecast.bestWindow {
        text += L("🕐 Óptimo *%@–%@*\n", w.start, w.end)
    }
    text += c.dryRock ? L("🪨 Roca seca") : L("💧 Roca mojada")
    text += L(" · %@° · viento %@ km/h\n", Int(c.temperature), Int(c.windSpeed))
    let base = AppConfig.apiBaseUrl.replacingOccurrences(of: "api/", with: "")
    text += L("\n👉 Ábrela en Cumbre:\n%@s/e/%@", base, forecast.schoolId)
    return text
}

// MARK: - Helpers

/// Abre el mapa del móvil con el camino hasta ese punto.
func openDirections(lat: Double, lon: Double) {
    if let url = URL(string: "https://www.google.com/maps/dir/?api=1&destination=\(lat),\(lon)") { UIApplication.shared.open(url) }
}

/// La hoja de compartir del sistema, encima de lo que haya abierto.
@MainActor
func shareItems(_ items: [Any]) {
    let scene = UIApplication.shared.connectedScenes.first { $0.activationState == .foregroundActive } as? UIWindowScene
    guard var top = scene?.windows.first(where: \.isKeyWindow)?.rootViewController else { return }
    while let presented = top.presentedViewController { top = presented }
    let vc = UIActivityViewController(activityItems: items, applicationActivities: nil)
    if let pop = vc.popoverPresentationController {
        pop.sourceView = top.view
        pop.sourceRect = CGRect(x: top.view.bounds.midX, y: top.view.bounds.midY, width: 0, height: 0)
    }
    top.present(vc, animated: true)
}
