import SwiftUI
import UIKit

/// Avisos cortos de toda la app: una acción del usuario nunca falla en silencio (regla P2.1, ARCHITECTURE.md §2). En vez
/// de `try?`, las vistas envuelven la llamada con `reporting { ... }` y, si falla, sale arriba una píldora con un mensaje
/// entendible que se va sola. Va en la VENTANA: se ve también por encima de las hojas.
@MainActor
final class ErrorPresenter {
    static let shared = ErrorPresenter()
    private weak var shown: UIView?

    /// `error: false` = un aviso normal («Los demás ven que estás aquí»), sin el triángulo.
    func show(_ text: String, error: Bool = true) {
        guard let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene })
                .first(where: { $0.activationState == .foregroundActive }), let window = scene.keyWindow else { return }
        shown?.removeFromSuperview()
        let host = UIHostingController(rootView: NoticePill(text: text, error: error))
        host.view.backgroundColor = .clear
        host.safeAreaRegions = []
        let width = window.bounds.width - 2 * Floating.side
        let size = host.sizeThatFits(in: CGSize(width: width, height: 400))
        host.view.frame = CGRect(x: (window.bounds.width - size.width) / 2, y: window.safeAreaInsets.top + 6,
                                 width: size.width, height: size.height)
        host.view.overrideUserInterfaceStyle = window.traitCollection.userInterfaceStyle
        host.view.alpha = 0
        host.view.isUserInteractionEnabled = false
        window.addSubview(host.view)
        shown = host.view
        UIAccessibility.post(notification: .announcement, argument: text)
        let view = host.view!
        UIView.animate(withDuration: 0.2) { view.alpha = 1 }
        DispatchQueue.main.asyncAfter(deadline: .now() + 4) {
            UIView.animate(withDuration: 0.25, animations: { view.alpha = 0 }) { _ in
                view.removeFromSuperview()
                withExtendedLifetime(host) {}
            }
        }
    }

    /// Mensaje entendible a partir de la excepción: sin red → mensaje de
    /// conexión; cualquier otra cosa → el mensaje de contexto que pasa la
    /// vista ("No se pudo enviar el comentario", etc.).
    nonisolated static func friendly(_ error: Error, fallback: String = L("error_unknown")) -> String {
        // 503 FEATURE_DISABLED: el servidor tiene esa función en pausa → su aviso (o el de siempre), no el error genérico.
        if let off = FeatureOff.notice(from: error) { return FeatureOff.text(off.message) }
        let ns = error as NSError
        if ns.domain == NSURLErrorDomain { return L("Sin conexión. Inténtalo de nuevo.") }
        let text = String(describing: error).lowercased()
        if text.contains("internet") || text.contains("connect") || text.contains("network")
            || text.contains("timeout") || text.contains("hostname") {
            return L("Sin conexión. Inténtalo de nuevo.")
        }
        // Código HTTP si se puede sacar del texto de la excepción de Ktor
        // (ClientRequestException/ServerResponseException lo incluyen) — sin
        // esto, cualquier fallo real caía siempre en el mismo mensaje
        // genérico y no había forma de diagnosticarlo a distancia
        // (Rodrigo, 2026-08-22: "no se pudo cambiar estilo", sin más pista).
        if let match = text.range(of: #"\b[45]\d\d\b"#, options: .regularExpression) {
            return L("%@ (código %@)", fallback, text[match])
        }
        return fallback
    }
}

extension Error {
    /// La tarea se ha cortado porque ya no hace falta (se sale de la pantalla, se vuelve a tirar para refrescar): no es un fallo.
    var isCancellation: Bool { self is CancellationError || (self as? URLError)?.code == .cancelled }
}

/// Ejecuta una acción async que puede fallar; si falla, muestra el aviso con
/// un mensaje amable y devuelve nil. Una cancelación también devuelve nil, pero sin
/// aviso: SwiftUI corta la carga al salir de la pantalla y salía «Algo ha fallado»
/// sin que hubiera fallado nada (Álvaro, 2026-12-25). Uso:
///     if let created = await reporting("No se pudo enviar el comentario", {
///         try await container.addLineComment.invoke(...)
///     }) { comments.append(created) }
@MainActor
@discardableResult
func reporting<T>(_ fallback: String, _ op: () async throws -> T) async -> T? {
    do {
        return try await op()
    } catch {
        if !error.isCancellation && !Task.isCancelled { ErrorPresenter.shared.show(ErrorPresenter.friendly(error, fallback: fallback)) }
        return nil
    }
}

private struct NoticePill: View {
    let text: String
    let error: Bool
    var body: some View {
        HStack(spacing: 8) {
            if error { Image(systemName: "exclamationmark.triangle").font(.system(size: 14, weight: .semibold)).foregroundStyle(Cumbre.bad) }
            Text(text).font(.system(size: 13.5, weight: .medium)).foregroundStyle(Cumbre.ink).fixedSize(horizontal: false, vertical: true)
        }
        .padding(.horizontal, 16).padding(.vertical, 11)
        .floatingCard()
        .padding(6)
    }
}
