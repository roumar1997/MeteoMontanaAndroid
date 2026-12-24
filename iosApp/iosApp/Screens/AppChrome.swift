import SwiftUI

/// Lo que una pantalla puede pedir a la interfaz que la envuelve.
final class AppChrome: ObservableObject {
    static let shared = AppChrome()
    /// true = esconder el círculo del asistente (p. ej. en un formulario con botones abajo).
    @Published var hideAssistant = false
    /// true = esconder la cápsula de pestañas (un chat lleva su campo de escribir ahí).
    @Published var hideTabBar = false
    /// Cuánto sube la burbuja para no tapar lo que haya justo encima de la cápsula.
    @Published var bubbleLift: CGFloat = 0
}
