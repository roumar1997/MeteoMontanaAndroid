import SwiftUI

/// Lo que una pantalla puede pedir a la interfaz que la envuelve.
final class AppChrome: ObservableObject {
    static let shared = AppChrome()
    /// true = esconder el círculo del asistente (p. ej. con el panel de filtros abierto).
    @Published var hideAssistant = false
}
